package com.emerald.weather;

import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CE QUI DONNE ENVIE DE SE BATTRE PENDANT LA BATTUE : la Proie et la Serie.
 *
 * LA PROIE. Une seule par Battue, tiree au sort entre le cerf et le sanglier
 * du Twilight Forest -- deux betes terrestres, ni nageuses ni volantes. Elle
 * n'attaque pas : ELLE FUIT, a la vitesse de sprint du joueur ou un peu plus,
 * si bien qu'en ligne droite on ne la rattrape pas. Il faut l'acculer, ou
 * sortir ses outils -- une fleche, la Ruee, les ailes. Le cerf est le plus
 * rapide ; le sanglier, accule, CHARGE une fois puis refuit. Elle brame toutes
 * les vingt secondes, sa position est sur la boussole, et une laisse de cent
 * vingt blocs la garde autour de son point d'apparition : elle tourne, elle ne
 * fuit pas dans l'infini. L'abattre sonne l'hallali et rend une rune au plafond
 * de la phase, des plumes et une grosse part d'experience. La rater ne coute
 * rien : « La Proie s'est echappee », c'est tout.
 *
 * DEPUIS LE 22 SEPT. (cahier §83) : « la cible ne fuit pas du tout, personne ne la
 * defend, c'est vraiment beaucoup trop facile », et « pendant la battue on voit tous les
 * monstres, un peu comme un wall hack ». Desormais :
 *   - SEULE LA PROIE BRILLE, en or, et seulement quand un joueur est a moins de
 *     {@link #PREY_SIGHT} blocs ; plus de losange a l'ecran, plus de nom a travers les
 *     murs : de loin, le seul repere est la ligne « Proie » du panneau de gauche ;
 *   - elle FUIT de plus loin et plus vite, et PANIQUE quand on la touche (une poussee
 *     de vitesse a chaque coup) ;
 *   - une ESCORTE de {@link #ESCORT} monstres de la phase la garde et la suit ;
 *   - elle a plus de vie.
 *
 * LA SERIE. Deux kills a moins de huit secondes d'ecart ouvrent une serie :
 * x1,5 de butin, x2 a cinq kills, x3 a dix. Elle s'applique a tout ce que la
 * Battue rend deja -- plumes, pierres, cristaux, runes, experience -- et elle
 * TOMBE si l'on s'arrete. C'est ce qui fait enchainer au lieu de piocher un
 * monstre et rentrer. Le client la dessine (StreakHudClient) depuis le tic du
 * dernier kill : on ne lui parle qu'aux kills.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class BattueHunt {

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private static final String DEER = "twilightforest:deer";
    private static final String BOAR = "twilightforest:boar";
    private static final String[] DEER_NAMES = {"Cerf Noir", "Seize-Cors", "Cerf de Prisme", "Grand Brocard"};
    private static final String[] BOAR_NAMES = {"Solitaire", "Vieille Bête", "Écorché", "Ragot"};

    /** Ou elle apparait : assez loin pour etre une traque, assez pres pour etre vue. */
    private static final double SPAWN_MIN = 70.0;
    private static final double SPAWN_SPAN = 20.0;
    /** La laisse : au-dela, elle revient vers son point d'apparition. */
    private static final double LEASH = 120.0;
    /**
     * SA VIE SUIT LES JOUEURS (cahier §115) : huit coups pour la premiere, quatorze pour la seconde,
     * a la force du joueur (MobScaling), et moitie plus par compagnon. Quatre-vingts points fixes
     * fondaient en deux coups des la mi-partie. Jamais moins que ce plancher.
     */
    private static final double PREY_HITS = 8.0;
    private static final double GREAT_HITS = 14.0;
    private static final double PREY_FLOOR = 80.0;
    /** La seconde Proie vient huit secondes apres l'hallali, s'il reste une minute et demie pour la chasser. */
    private static final int GREAT_DELAY = 160;
    private static final int GREAT_NEEDS = 20 * 90;
    private static final int GREAT_ESCORT = 6;
    private static final double GREAT_SCALE = 2.2;
    /** Leur charge : une part de la vie du joueur, comme les coups des tempetes. */
    private static final float CHARGE_SHARE = 0.15F;
    private static final float GREAT_CHARGE_SHARE = 0.22F;
    /** On ne la voit briller qu'a moins de cela : de loin, seul le panneau guide. */
    public static final double PREY_SIGHT = 24.0;
    /** Sa garde : autant de monstres de la phase, autour d'elle. */
    public static final int ESCORT = 4;
    /** Alertee, la garde poursuit jusqu'a tant de blocs de la Proie ; de pres, elle s'engage seule. */
    public static final int ESCORT_CHASE = 24;
    public static final double ESCORT_ENGAGE = 12.0;
    /** La duree de l'alerte, et la distance de la fuite. */
    private static final int ALARM_TICKS = 20 * 15;
    private static final double FLEE_DISTANCE = 20.0;
    private static long alarmUntil;
    /** La garde ne s'eloigne pas de la Proie au-dela de cela. */
    private static final int ESCORT_LEASH = 10;
    public static final String TAG_ESCORT = "emeraldweapons_battue_escort";
    private static final double PREY_SCALE = 1.6;
    /** Le brame : toutes les vingt secondes. */
    private static final int BUGLE_EVERY = 400;
    /** La charge du sanglier : portee et repit. */
    private static final double CHARGE_REACH = 2.8;
    private static final int CHARGE_REST = 80;

    /** La serie : huit secondes entre deux kills, et les paliers. */
    public static final int STREAK_WINDOW = 160;

    private record Streak(int count, long lastKill) {
    }

    private static final Map<UUID, Streak> streaks = new HashMap<>();

    @Nullable
    private static UUID prey;
    private static final List<UUID> escort = new java.util.ArrayList<>();
    private static BlockPos preyHome = BlockPos.ZERO;
    private static boolean preyIsBoar;
    private static String preyName = "";
    private static long lastCharge;
    /** Vrai pour la seconde Proie, la Grande ; et la tique ou elle doit paraitre (-1 : aucune). */
    private static boolean great;
    private static long greatAt = -1;

    private BattueHunt() {
    }

    // ------------------------------------------------------------- cycle

    static void begin(ServerLevel level) {
        streaks.clear();
        prey = null;
        greatAt = -1;
        great = false;
        escort.clear();
        alarmUntil = 0;
        if (level.players().isEmpty()) {
            return;
        }
        spawnPrey(level, pickHunter(level), false);
    }

    /** Un chasseur au hasard : la Proie naissait toujours pres du premier connecte. */
    private static ServerPlayer pickHunter(ServerLevel level) {
        List<ServerPlayer> hunters = level.players().stream()
                .filter(p -> !p.isSpectator() && p.isAlive()).toList();
        List<ServerPlayer> from = hunters.isEmpty() ? level.players() : hunters;
        return from.get(level.random.nextInt(from.size()));
    }

    /** La vie d'une Proie pour cette force de joueur. */
    public static double preyHealth(double strike, int players, boolean great) {
        double hits = great ? GREAT_HITS : PREY_HITS;
        return Math.max(great ? PREY_FLOOR * 1.75 : PREY_FLOOR,
                hits * strike * (1.0 + 0.5 * Math.max(0, players - 1)));
    }

    static void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (greatAt >= 0 && now >= greatAt) {
            greatAt = -1;
            if (!level.players().isEmpty()) {
                dismissEscort(level);
                spawnPrey(level, pickHunter(level), true);
            }
        }
        tickPrey(level, now);
        expireStreaks(level, now);
    }

    static void end(ServerLevel level) {
        LivingEntity beast = preyEntity(level);
        if (beast != null && beast.isAlive()) {
            for (ServerPlayer player : level.players()) {
                player.sendSystemMessage(Component.translatable("game.emeraldweapons.battue.prey.escaped")
                        .withStyle(ChatFormatting.GRAY));
            }
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                    beast.getX(), beast.getY() + 0.8, beast.getZ(), 24, 0.6, 0.5, 0.6, 0.02);
            beast.discard();
        }
        prey = null;
        greatAt = -1;
        dismissEscort(level);
        clearCompass(level);
        for (UUID id : streaks.keySet()) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null) {
                PacketDistributor.sendToPlayer(player,
                        new com.emerald.network.StreakPayload(0, 10, 0L));
            }
        }
        streaks.clear();
    }

    // ------------------------------------------------------------ la Proie

    private static void spawnPrey(ServerLevel level, ServerPlayer near, boolean second) {
        great = second;
        preyIsBoar = level.random.nextBoolean();
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(
                ResourceLocation.parse(preyIsBoar ? BOAR : DEER)).orElse(null);
        if (type == null) {
            LOGGER.info("Battue : pas de gibier dans ce pack ({}), pas de Proie", preyIsBoar ? BOAR : DEER);
            return;
        }
        double angle = level.random.nextDouble() * Math.PI * 2;
        double distance = SPAWN_MIN + level.random.nextDouble() * SPAWN_SPAN;
        int x = (int) Math.round(near.getX() + Math.cos(angle) * distance);
        int z = (int) Math.round(near.getZ() + Math.sin(angle) * distance);
        BlockPos spot = com.emerald.game.WorldSetup.findOpenGround(level,
                new BlockPos(x, com.emerald.game.WorldSetup.surfaceY(level, x, z), z), 8);
        Entity created = type.create(level);
        if (!(created instanceof PathfinderMob beast)) {
            return;
        }
        String[] names = preyIsBoar ? BOAR_NAMES : DEER_NAMES;
        preyName = names[level.random.nextInt(names.length)];
        beast.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5,
                level.random.nextFloat() * 360.0F, 0.0F);
        beast.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null);
        beast.setCustomName(Component.literal(preyName));
        // son nom ne se lit que de pres, en la visant : visible en permanence, il
        // traversait les murs comme la lueur
        beast.setCustomNameVisible(false);
        beast.setPersistenceRequired();
        beast.addTag(BattueScene.TAG_PREY);
        // PLUS GROSSE, PLUS SOLIDE : l'attribut d'echelle du jeu, sans retexture
        com.emerald.game.MobScaling.Reference ref = com.emerald.game.MobScaling.current(level.getServer());
        setBase(beast, Attributes.SCALE, great ? GREAT_SCALE : PREY_SCALE);
        setBase(beast, Attributes.MAX_HEALTH, preyHealth(ref.damage(), ref.players(), great));
        beast.setHealth(beast.getMaxHealth());
        // SA VITESSE EST CELLE DU SPRINT DU JOUEUR, OU UN PEU PLUS.
        //
        // L'attribut vaut ~0,10 pour un pas ; le sprint du joueur vaut ~0,13.
        // Le cerf fuit a 0,145 (on ne le rattrape pas en ligne droite), le
        // sanglier a 0,13 (a egalite : on le rattrape en coupant).
        setBase(beast, Attributes.MOVEMENT_SPEED, 0.10);
        beast.goalSelector.removeAllGoals(goal -> true);
        beast.targetSelector.removeAllGoals(goal -> true);
        beast.goalSelector.addGoal(0, new FloatGoal(beast));
        // TOUCHEE, ELLE DETALE A L'OPPOSE DE L'AGRESSEUR (la panique du jeu ne courait qu'a
        // cinq blocs au hasard, et ecrasait la fuite) ; de loin, elle s'eloigne de qui approche
        beast.goalSelector.addGoal(1, new FleeAttackerGoal(beast));
        beast.goalSelector.addGoal(2, new AvoidEntityGoal<>(beast, Player.class, 32.0F,
                preyIsBoar ? 1.25 : 1.35, preyIsBoar ? 1.5 : 1.65));
        beast.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(beast, 1.0));
        beast.goalSelector.addGoal(6, new LookAtPlayerGoal(beast, Player.class, 12.0F));
        // LA PROIE EST RETENUE AVANT D'ENTRER DANS LE MONDE. onJoin, plus bas, annule toute
        // bete marquee Proie qui n'est pas la Proie en cours (les restes d'une Battue passee) ;
        // retenue APRES addFreshEntity, la vraie Proie y etait annulee elle aussi, a chaque
        // Battue depuis le 22 septembre. Le joueur cherchait une bete qui n'existait pas, et la
        // boussole n'avait rien a montrer (cahier §113, mesure a la sonde).
        prey = beast.getUUID();
        level.addFreshEntity(beast);
        preyHome = spot;
        lastCharge = level.getGameTime();
        raiseEscort(level, beast);
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.translatable(great ? "game.emeraldweapons.battue.great.spawned"
                                    : "game.emeraldweapons.battue.prey.spawned",
                            Component.literal(preyName).withStyle(ChatFormatting.GOLD))
                    .withStyle(ChatFormatting.YELLOW));
        }
        LOGGER.info("Battue : la {}Proie « {} » ({}, {} PV) en {}", great ? "Grande " : "", preyName,
                preyIsBoar ? "sanglier" : "cerf", Math.round(beast.getMaxHealth()), spot);
    }

    private static void setBase(LivingEntity entity, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, double value) {
        var instance = entity.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    @Nullable
    private static LivingEntity preyEntity(ServerLevel level) {
        if (prey == null) {
            return null;
        }
        Entity entity = level.getEntity(prey);
        return entity instanceof LivingEntity living ? living : null;
    }

    private static void tickPrey(ServerLevel level, long now) {
        LivingEntity beast = preyEntity(level);
        if (beast == null || !beast.isAlive()) {
            return;
        }
        if (now % 10 == 0) {
            // LA LUEUR, DE PRES SEULEMENT : de loin, rien ne la trahit
            boolean near = false;
            List<ServerPlayer> watchers = new java.util.ArrayList<>(level.players());
            watchers.addAll(SUBJECTS);
            for (ServerPlayer player : watchers) {
                if (!player.isSpectator() && player.distanceToSqr(beast) <= PREY_SIGHT * PREY_SIGHT) {
                    near = true;
                    break;
                }
            }
            if (beast.hasGlowingTag() != near) {
                beast.setGlowingTag(near);
            }
        }
        if (now % 20 == 0) {
            guard(level, beast);
        }
        // SES EMPREINTES : elles luisent dix secondes dans l'herbe. On la piste, on ne la voit pas a
        // travers le decor
        if (now % 4 == 0 && beast.onGround() && beast.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4) {
            double side = (now / 4) % 2 == 0 ? 0.25 : -0.25;
            double yaw = Math.toRadians(beast.getYRot());
            for (ServerPlayer player : level.players()) {
                level.sendParticles(player, com.emerald.particles.ModParticles.HOOFPRINT.get(), true,
                        beast.getX() + Math.cos(yaw) * side, beast.getY() + 0.03, beast.getZ() + Math.sin(yaw) * side,
                        1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        // la laisse : trop loin de chez elle, elle y revient
        if (beast instanceof PathfinderMob mob && beast.distanceToSqr(preyHome.getX(), preyHome.getY(),
                preyHome.getZ()) > LEASH * LEASH && now % 20 == 0) {
            mob.getNavigation().moveTo(preyHome.getX(), preyHome.getY(), preyHome.getZ(), 1.2);
        }
        // le brame : on l'entend, on sait ou chercher
        if (now % BUGLE_EVERY == 0 && beast instanceof net.minecraft.world.entity.Mob mob) {
            mob.playAmbientSound();
        }
        // la position sur la boussole, toutes les deux secondes
        if (now % 40 == 0) {
            for (ServerPlayer player : level.players()) {
                PacketDistributor.sendToPlayer(player, new com.emerald.network.VeinSyncPayload(
                        List.of(beast.blockPosition().asLong()), (long) com.emerald.network.VeinSyncPayload.KIND_PREY));
            }
        }
        // LA CHARGE DU SANGLIER : accule, il rend un coup, puis il refuit
        if ((preyIsBoar || great) && now - lastCharge >= CHARGE_REST) {
            for (ServerPlayer player : level.players()) {
                if (player.distanceTo(beast) <= CHARGE_REACH && !player.isCreative() && !player.isSpectator()) {
                    StormRules.hurt(player, level.damageSources().mobAttack(beast),
                            great ? GREAT_CHARGE_SHARE : CHARGE_SHARE, 6.0F);
                    player.knockback(1.2, beast.getX() - player.getX(), beast.getZ() - player.getZ());
                    level.playSound(null, beast.blockPosition(), SoundEvents.HOGLIN_ATTACK,
                            SoundSource.HOSTILE, 1.0F, 0.8F);
                    beast.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 50, 2, true, false, false));
                    lastCharge = now;
                    break;
                }
            }
        }
    }

    // ------------------------------------------------------------ la garde

    /** La garde de la Proie : des monstres de la phase, autour d'elle, qui la suivent. */
    private static void raiseEscort(ServerLevel level, LivingEntity beast) {
        com.emerald.game.GameState state = com.emerald.game.GameState.get(level);
        com.emerald.game.GamePhase phase = state.phase(level);
        int tier = switch (phase) {
            case EXPLORATION -> 1;
            case MONTEE -> 2;
            default -> 3;
        };
        // les creatures du vivier presentes dans ce pack ; a defaut, celles du jeu
        List<EntityType<?>> types = new java.util.ArrayList<>();
        for (String id : com.emerald.game.SiegeRoster.forTier(tier)) {
            EntityType.byString(id).ifPresent(types::add);
        }
        if (types.isEmpty()) {
            types.addAll(List.of(com.emerald.game.SiegeRoster.vanillaFallback(tier)));
        }
        int wanted = great ? GREAT_ESCORT : ESCORT;
        int raised = 0;
        for (int i = 0; i < wanted * 8 && raised < wanted; i++) {
            // autour de la Proie, a trois a sept blocs ; a court d'essais, a ses pieds
            BlockPos spot;
            if (i < wanted * 6) {
                double angle = level.random.nextDouble() * Math.PI * 2;
                double dist = 3.0 + level.random.nextDouble() * 4.0;
                int x = (int) Math.round(beast.getX() + Math.cos(angle) * dist);
                int z = (int) Math.round(beast.getZ() + Math.sin(angle) * dist);
                spot = new BlockPos(x, com.emerald.game.WorldSetup.surfaceY(level, x, z), z);
                if (!level.isLoaded(spot) || !free(level, spot) || !free(level, spot.above())
                        || level.getBlockState(spot.below()).getCollisionShape(level, spot.below()).isEmpty()) {
                    continue;                           // herbe et fleurs laissent passer ; eau, feuilles non
                }
            } else {
                spot = beast.blockPosition();
            }
            EntityType<?> type = types.get(level.random.nextInt(types.size()));
            Entity created = type.spawn(level, spot, MobSpawnType.EVENT);
            if (!(created instanceof net.minecraft.world.entity.Mob guard)) {
                continue;
            }
            guard.addTag(TAG_ESCORT);
            guard.setPersistenceRequired();
            if (guard.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
                // la Battue tient le jour : sans casque, les morts-vivants de la garde brulent
                guard.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                        new ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
                guard.setDropChance(net.minecraft.world.entity.EquipmentSlot.HEAD, 0.0F);
            }
            com.emerald.game.MobGear.equip(guard, com.emerald.game.MobGear.stage(level, tier), level.random);
            guard.restrictTo(beast.blockPosition(), ESCORT_LEASH);
            escort.add(guard.getUUID());
            raised++;
        }
        LOGGER.info("Battue : {} garde(s) autour de la Proie", raised);
    }

    /** Un bloc ou l'on tient debout : rien de solide, pas d'eau. */
    private static boolean free(ServerLevel level, BlockPos pos) {
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    /** Chaque seconde : la garde reste autour de la Proie, et la rejoint si elle s'eloigne. */
    private static void guard(ServerLevel level, LivingEntity beast) {
        escort.removeIf(id -> {
            Entity entity = level.getEntity(id);
            if (!(entity instanceof net.minecraft.world.entity.PathfinderMob guard) || !guard.isAlive()) {
                return true;
            }
            // ALERTEE, la garde chasse loin ; au calme, elle reste dans les pattes de la Proie
            boolean alarmed = level.getGameTime() < alarmUntil;
            guard.restrictTo(beast.blockPosition(), alarmed ? ESCORT_CHASE : ESCORT_LEASH);
            // ELLE S'ENGAGE DE PRES : un joueur a moins de douze blocs de la Proie est pris pour cible
            if (guard.getTarget() == null) {
                ServerPlayer intruder = nearestHunter(level, beast, ESCORT_ENGAGE);
                if (intruder != null) {
                    guard.setTarget(intruder);
                }
            }
            if (guard.getTarget() == null && guard.distanceToSqr(beast) > ESCORT_LEASH * ESCORT_LEASH) {
                guard.getNavigation().moveTo(beast, 1.25);
            }
            return false;
        });
    }

    /** Le joueur le plus proche de la Proie a moins de « range » blocs, ni spectateur ni createur. */
    @Nullable
    private static ServerPlayer nearestHunter(ServerLevel level, LivingEntity beast, double range) {
        ServerPlayer best = null;
        double bestSq = range * range;
        List<ServerPlayer> hunters = new java.util.ArrayList<>(level.players());
        hunters.addAll(SUBJECTS);
        for (ServerPlayer player : hunters) {
            if (player.isSpectator() || player.isCreative()) {
                continue;
            }
            double d = player.distanceToSqr(beast);
            if (d <= bestSq) {
                bestSq = d;
                best = player;
            }
        }
        return best;
    }

    /** La fin de la Battue : la garde se disperse. */
    private static void dismissEscort(ServerLevel level) {
        for (UUID id : escort) {
            Entity entity = level.getEntity(id);
            if (entity != null && entity.isAlive()) {
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                        entity.getX(), entity.getY() + 0.8, entity.getZ(), 12, 0.4, 0.5, 0.4, 0.02);
                entity.discard();
            }
        }
        escort.clear();
    }

    /** Le panneau de gauche oublie la Proie (morte ou echappee). */
    private static void clearCompass(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, new com.emerald.network.VeinSyncPayload(
                    List.of(), (long) com.emerald.network.VeinSyncPayload.KIND_PREY));
        }
    }

    /** Touchee, la Proie prend une poussee de vitesse : on ne l'acheve pas en la collant. */
    @SubscribeEvent
    public static void onPreyHurt(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !victim.getTags().contains(BattueScene.TAG_PREY) || !victim.isAlive()) {
            return;
        }
        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 2, true, false, false));
        // « QUAND ON TAPAIT LA CIBLE DOREE, ELLE NE FUYAIT PAS, ELLE N'ETAIT PAS DEFENDUE »
        // (21 oct., cahier §113). La panique de la bete ne donnait pas de direction : elle
        // detale maintenant A L'OPPOSE de qui l'a frappee, vingt blocs plus loin ; et sa garde,
        // alertee, prend l'agresseur pour cible et peut le poursuivre jusqu'a vingt-quatre blocs.
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)
                || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        flee(level, victim, attacker);
        alarm(level, victim, attacker);
    }

    /** La Proie fuit a l'oppose de l'agresseur. Rend vrai si un chemin a ete trouve. */
    public static boolean flee(ServerLevel level, LivingEntity beast, LivingEntity from) {
        if (!(beast instanceof PathfinderMob mob)) {
            return false;
        }
        // le chemin ne se cherche qu'a portee de « suivi » (16 pour un cochon) : vingt blocs
        // de fuite n'aboutissaient pas
        if (mob.getAttributeBaseValue(Attributes.FOLLOW_RANGE) < FLEE_DISTANCE + 12) {
            setBase(mob, Attributes.FOLLOW_RANGE, FLEE_DISTANCE + 12);
        }
        double dx = beast.getX() - from.getX();
        double dz = beast.getZ() - from.getZ();
        double len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
        for (int attempt = 0; attempt < 4; attempt++) {
            // tout droit d'abord, puis un peu de biais si le chemin manque
            double turn = attempt == 0 ? 0.0 : (attempt % 2 == 0 ? 1 : -1) * 0.5 * ((attempt + 1) / 2);
            double cos = Math.cos(turn);
            double sin = Math.sin(turn);
            double ux = (dx * cos - dz * sin) / len;
            double uz = (dx * sin + dz * cos) / len;
            int x = (int) Math.round(beast.getX() + ux * FLEE_DISTANCE);
            int z = (int) Math.round(beast.getZ() + uz * FLEE_DISTANCE);
            if (!level.isLoaded(new BlockPos(x, beast.getBlockY(), z))) {
                continue;
            }
            int y = com.emerald.game.WorldSetup.surfaceY(level, x, z);
            if (mob.getNavigation().moveTo(x + 0.5, y, z + 0.5, preyIsBoar ? 1.7 : 1.9)) {
                return true;
            }
        }
        return false;
    }

    /** Touchee, la Proie fuit l'agresseur ; elle relance sa course tant qu'il est a moins de seize blocs. */
    private static final class FleeAttackerGoal extends net.minecraft.world.entity.ai.goal.Goal {
        private final PathfinderMob beast;
        private LivingEntity from;
        private int until;

        FleeAttackerGoal(PathfinderMob beast) {
            this.beast = beast;
            setFlags(java.util.EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            LivingEntity attacker = beast.getLastHurtByMob();
            if (attacker == null || beast.tickCount - beast.getLastHurtByMobTimestamp() > 100) {
                return false;
            }
            from = attacker;
            return true;
        }

        @Override
        public void start() {
            until = beast.tickCount + 100;
            if (beast.level() instanceof ServerLevel level) {
                flee(level, beast, from);
            }
        }

        @Override
        public boolean canContinueToUse() {
            return beast.tickCount < until && from != null && from.isAlive();
        }

        @Override
        public void tick() {
            // soulevee par le recul du coup, elle n'a pas de chemin : elle repart des qu'elle retombe
            if (beast.getNavigation().isDone() && beast.distanceToSqr(from) < 16 * 16
                    && beast.level() instanceof ServerLevel level) {
                flee(level, beast, from);
            }
        }

        @Override
        public void stop() {
            from = null;
        }
    }

    /** La garde se leve : chaque garde vivant prend l'agresseur pour cible, et peut le poursuivre. */
    static int alarm(ServerLevel level, LivingEntity beast, LivingEntity attacker) {
        if (attacker instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return 0;
        }
        boolean first = level.getGameTime() >= alarmUntil;
        alarmUntil = level.getGameTime() + ALARM_TICKS;
        int raised = 0;
        for (UUID id : escort) {
            if (level.getEntity(id) instanceof net.minecraft.world.entity.Mob guard && guard.isAlive()) {
                guard.restrictTo(beast.blockPosition(), ESCORT_CHASE);
                guard.setTarget(attacker);
                guard.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 0, true, false, false));
                raised++;
            }
        }
        if (first && raised > 0) {
            level.playSound(null, beast.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE,
                    1.2F, 1.3F);
        }
        return raised;
    }

    /**
     * Ce qui reste d'une Battue passee, recharge avec son troncon : la Proie ou la garde
     * d'une Battue finie s'en vont, et une lueur laissee sur un monstre par l'ancienne
     * Battue (qui faisait briller tout ce qui vivait) s'eteint. Les yeux des Echos gardent
     * la leur.
     */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof net.minecraft.world.entity.Mob mob)) {
            return;
        }
        boolean current = WeatherManager.current() == Weather.BATTUE
                && (mob.getUUID().equals(prey) || escort.contains(mob.getUUID()));
        if (!current && (mob.getTags().contains(BattueScene.TAG_PREY) || mob.getTags().contains(TAG_ESCORT))) {
            event.setCanceled(true);
            return;
        }
        if (mob.hasGlowingTag() && !mob.getTags().contains(com.emerald.mine.Echoes.TAG_EYE)
                && !mob.getTags().contains(BattueScene.TAG_PREY)) {
            mob.setGlowingTag(false);
        }
    }

    // ------------------------------------------------------------ banc d'essai

    /** Les cobayes du banc (ArcenciumAutotest) : vus par la Proie comme de vrais joueurs. */
    private static final List<ServerPlayer> SUBJECTS = new java.util.ArrayList<>();

    /** Pour le banc : cette bete devient la Proie, avec sa garde ; ce cobaye la voit. */
    public static void adoptForTest(ServerLevel level, LivingEntity beast, ServerPlayer subject) {
        SUBJECTS.clear();
        SUBJECTS.add(subject);
        escort.clear();
        alarmUntil = 0;
        great = false;
        greatAt = -1;
        beast.addTag(BattueScene.TAG_PREY);
        prey = beast.getUUID();
        preyHome = beast.blockPosition();
        raiseEscort(level, beast);
    }

    /** Pour le banc : une tique de la Proie (lueur de pres, garde). */
    public static void tickForTest(ServerLevel level, long now) {
        tickPrey(level, now);
    }

    public static List<UUID> escortForTest() {
        return List.copyOf(escort);
    }

    /** Pour le banc : la fin de la Battue (Proie et garde s'en vont). */
    public static void endForTest(ServerLevel level) {
        end(level);
        SUBJECTS.clear();
    }

    // ------------------------------------------------------------ la Serie

    /** Le multiplicateur de butin du joueur, 1 hors serie. */
    public static double multiplier(Player player) {
        Streak streak = streaks.get(player.getUUID());
        if (streak == null) {
            return 1.0;
        }
        return multiplier(streak.count());
    }

    private static double multiplier(int count) {
        return count >= 10 ? 3.0 : count >= 5 ? 2.0 : count >= 2 ? 1.5 : 1.0;
    }

    private static void expireStreaks(ServerLevel level, long now) {
        var it = streaks.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (now - entry.getValue().lastKill() <= STREAK_WINDOW) {
                continue;
            }
            it.remove();
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                PacketDistributor.sendToPlayer(player, new com.emerald.network.StreakPayload(0, 10, 0L));
            }
        }
    }

    /**
     * Au kill : la serie AVANT le butin.
     *
     * Priorite haute pour passer avant HeroEvents (l'experience) -- et les
     * drops (LivingDropsEvent) viennent de toute facon apres la mort. Le kill
     * qui ouvre un palier en profite donc lui-meme.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)
                || WeatherManager.current() != Weather.BATTUE
                || !(event.getSource().getEntity() instanceof ServerPlayer killer)) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (victim instanceof Player || victim.getTags().contains(BattueScene.TAG_RAVEN)) {
            return;
        }
        long now = level.getGameTime();
        Streak before = streaks.get(killer.getUUID());
        int count = before != null && now - before.lastKill() <= STREAK_WINDOW ? before.count() + 1 : 1;
        streaks.put(killer.getUUID(), new Streak(count, now));
        PacketDistributor.sendToPlayer(killer, new com.emerald.network.StreakPayload(
                count, (int) Math.round(multiplier(count) * 10.0), now));

        if (victim.getTags().contains(BattueScene.TAG_PREY)) {
            hallali(level, killer, victim);
        }
    }

    /** L'hallali : le cor a la mort, et la paie de la Proie. */
    private static void hallali(ServerLevel level, ServerPlayer killer, LivingEntity beast) {
        prey = null;
        clearCompass(level);
        boolean wasGreat = great;
        if (!wasGreat && WeatherManager.remainingTicks() >= GREAT_NEEDS) {
            greatAt = level.getGameTime() + GREAT_DELAY;      // un brame plus grave repond
        }
        var horns = SoundEvents.GOAT_HORN_SOUND_VARIANTS;
        for (ServerPlayer player : level.players()) {
            player.playNotifySound(horns.get(5).value(), SoundSource.WEATHER, 1.0F, 1.0F);
            player.sendSystemMessage(Component.translatable("game.emeraldweapons.battue.prey.killed",
                            Component.literal(preyName).withStyle(ChatFormatting.GOLD))
                    .withStyle(ChatFormatting.YELLOW));
        }
        double x = beast.getX();
        double y = beast.getY() + 0.5;
        double z = beast.getZ();
        level.addFreshEntity(new ItemEntity(level, x, y, z,
                com.emerald.rune.RuneDrops.preyRune(level, level.random)));
        if (wasGreat) {
            // LA GRANDE PROIE PAIE DAVANTAGE : une seconde rune, et de l'Arcencium
            level.addFreshEntity(new ItemEntity(level, x, y, z,
                    com.emerald.rune.RuneDrops.preyRune(level, level.random)));
            level.addFreshEntity(new ItemEntity(level, x, y, z,
                    new ItemStack(com.emerald.item.ModItems.RAW_ARCENCIUM.get(), 8 + level.random.nextInt(5))));
        }
        level.addFreshEntity(new ItemEntity(level, x, y, z,
                new ItemStack(com.emerald.item.ModItems.ARCENCIUM_FEATHER.get(),
                        3 + level.random.nextInt(3))));
        // LA CACHE DE METAL. La Proie est la chasse la plus longue du mode, et
        // elle payait une rune et des plumes -- rien de ce qui manque a la
        // Forge. Le fer et l'or ne tombent nulle part de special ; ils tombent
        // ici : de quoi tenter deux crans sur une piece, a chaque hallali.
        level.addFreshEntity(new ItemEntity(level, x, y, z,
                new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 12 + level.random.nextInt(5))));
        level.addFreshEntity(new ItemEntity(level, x, y, z,
                new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 6 + level.random.nextInt(3))));
        // ET HUIT ECLATS DU DESTIN. « C'est tres difficile de monter le niveau
        // de rarete » : monter cinq pieces au rang 4 demande deux cents Eclats,
        // une partie en donnait cent. On double l'approvisionnement sans
        // toucher aux des (voir §65) : la Proie en laisse huit.
        level.addFreshEntity(new ItemEntity(level, x, y, z,
                new ItemStack(com.emerald.item.ModItems.FATE_SHARD.get(), wasGreat ? 14 : 8)));
        com.emerald.hero.HeroEvents.award(killer, wasGreat ? 120 : 60);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                x, y + 0.5, z, 30, 0.8, 0.6, 0.8, 0.05);
    }
}
