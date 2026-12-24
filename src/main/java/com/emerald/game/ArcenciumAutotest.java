package com.emerald.game;

import com.emerald.haven.HavenAutotest;
import com.emerald.item.ArcenciumShieldItem;
import com.emerald.item.GearWear;
import com.emerald.item.ModItems;
import com.emerald.item.SkinFeatherItem;
import com.emerald.item.Upgrade;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.specialization.Specialization;
import com.emerald.specialization.WingSkin;
import com.emerald.specialization.WingsFlight;
import com.emerald.weather.AuroreCold;
import com.emerald.weather.BattueHunt;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Le banc d'essai de la partie (cahier §83, retours du 22 sept.), INERTE sans
 * EMERALDWEAPONS_AUTOTEST=partie.
 *
 * Sur le serveur d'essai, SANS LES MODS DU PACK (run-server) : des creatures du jeu et des
 * joueurs factices, pres du point d'apparition.
 *   1. la forge : les chances des trois derniers crans, l'Heure Doree a +5, le metal perdu ;
 *   2. les coffres des sanctuaires : le butin suit l'avancee, et les anciennes tables y renvoient ;
 *   3. les ailes +20 : le vol d'elytre s'ouvre, tient apres la coupure du jeu, se pose au sol,
 *      et reste ferme sous +20 ;
 *   4. le bouclier d'Arcencium : pare des qu'il est leve (le bouclier du jeu non), riposte
 *      une fois par seconde ;
 *   5. le Grand Froid : on gele dehors, pas sous terre ni pres d'un feu de camp ;
 *   6. la Battue : la Proie ne brille que de pres, sa garde ne brille pas, tout s'en va a
 *      la fin, et les lueurs d'avant s'eteignent au rechargement ;
 *   7. les arches (cahier §84) : le voile seul emporte (pas les piliers, ni derriere) ; la
 *      porte doree du village loin des etablis ; une paire de brumes posee puis retiree ;
 *   8. le cycle d'ouverture des meteos (24 sept.) : Aurore, Battue, Heure Doree, Nuit
 *      d'Arcencium, dans cet ordre, sauvegarde avec la partie, puis le tirage au sort ;
 *   9. l'Eclipse (cahier §88) : le verrou des horreurs, trois portails, leur vague, la
 *      fermeture contre des Eclats, l'implosion et la dissolution a la fin. Demande
 *      The Graveyard et Alex's Mobs au serveur des bancs (tools/dev_mods.py --server) ;
 *  10. les bestiaires des meteos (cahier §89) : chaque monstre cite est-il la, hostile, et
 *      jamais une horreur de l'Eclipse ? (avec les mods des bestiaires au serveur des bancs) ;
 *  11. les trois sanctuaires (cahier §90) : trois garnisons sans monstre commun, presentes et
 *      hostiles, quatre especes au moins a chaque palier ; trois matieres qui gardent la forme
 *      des blocs ; les themes tires au sort, un par ancre, sauvegardes avec les paliers de
 *      garnison ; des gardes du bon theme, et coiffes s'ils brulent au soleil (memes mods que le
 *      banc 10) ;
 *  12. l'arene du boss (cahier §91) : le volume de Spargus et ses reperes vont ensemble, le boss
 *      nait sur le sol loin de la lave, les gardes jamais dans une rigole, toute la lave est
 *      tenue (ni air a cote ni dessous), l'on marche de la porte sud au boss sans lave, et les
 *      quatre boss sont des geants (leur combat contre le vrai joueur : l'automate de photos) ;
 *  13. les monstres alignes sur les joueurs (cahier §104) : la reference d'un groupe, les
 *      bornes de l'habillage, le boss final, les boss des autres mods, la Breche, et les
 *      COUPS POUR TUER avant et apres, contre un joueur en +7.
 *  14. les tempetes (cahier §115) : un coup vaut un quart de la vie, nu ou en armure, sans jamais
 *      tuer ; le cratere epargne coffres, planches et village ; l'Embellie renvoie ce que la tempete a
 *      apporte ; le tirage montre tout ; le choc de gravite plaque qui est en l'air ; la seconde Proie ;
 *  15. les failles de la Dechirure (cahier §134) : combien, de quelles sortes, a quelle distance ; ou mene chacune, le
 *      coffre, les gardes, le retour ; la salle qu'on n'a pas visitee se rebouche ; le ciel, et ce qu'il en reste a la fin.
 * Rapport dans partie_autotest.txt, puis arret.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class ArcenciumAutotest {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmeraldWeaponsMod.MODID);

    private static final boolean ENABLED = "partie".equalsIgnoreCase(
            Objects.requireNonNullElse(System.getenv(HavenAutotest.VARIABLE), "").trim());

    private static final int START_DELAY = 60;

    private static int waited;
    private static boolean done;
    private static final StringBuilder OUT = new StringBuilder();
    private static int passed;
    private static int failed;
    private static final List<Entity> SPAWNED = new ArrayList<>();

    private ArcenciumAutotest() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!ENABLED || done || ++waited < START_DELAY) {
            return;
        }
        MinecraftServer server = event.getServer();
        // les creatures du point d'apparition arrivent du disque apres le terrain : on les attend, puis on balaie
        if (waited < 1200 && !server.overworld().areEntitiesLoaded(
                net.minecraft.world.level.ChunkPos.asLong(server.overworld().getSharedSpawnPos()))) {
            return;
        }
        done = true;
        sweep(server.overworld());
        line("autotest de la partie (cahier §83), " + LocalDateTime.now().withNano(0));
        try {
            ServerLevel level = server.overworld();
            BlockPos spawn = level.getSharedSpawnPos();
            forge();
            loot(server, level, spawn);
            wings(level, spawn);
            shield(level, spawn);
            skins(level, spawn);
            wear(level, spawn);
            cold(level, spawn);
            battue(level, spawn);
            arches(level, spawn);
        passages(level, spawn);
        weaponEffects(level, spawn);
            opening(level);
            eclipse(level, spawn);
            bestiary(level);
            sanctuaries(level, spawn);
            arena(server);
            arenaDangers(server, level, spawn);
            scaling(level, spawn);
            storms(level, spawn);
            rifts(level, spawn);
        keepAndWager(level, spawn);
        contracts(level, spawn);
        } catch (RuntimeException e) {
            LOGGER.error("autotest partie : exception", e);
            check("deroulement sans exception", false, e.toString());
        } finally {
            for (Entity entity : SPAWNED) {
                if (!entity.isRemoved()) {
                    entity.discard();
                }
            }
            SanctuariesTakenCondition.forcedProgress = null;
            sweep(server.overworld());
            end(server);
        }
    }

    /** Ce que les essais laissent au point d'apparition : butin, experience, esprits d'EvilCraft. Le monde des bancs sert d'une fois sur l'autre. */
    private static void sweep(ServerLevel level) {
        BlockPos spawn = level.getSharedSpawnPos();
        List<Entity> left = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof net.minecraft.world.entity.player.Player) && entity.blockPosition().distManhattan(spawn) < 160) {
                left.add(entity);
            }
        }
        left.forEach(Entity::discard);
        line("balaye autour du point d'apparition : " + left.size());
    }

    // ================================================================ 1. la forge

    private static void forge() {
        line("--- la forge");
        check("vers +8, +9, +10 : 18, 9 et 4 % (26, 18 et 10 avant) ; les crans d'avant ne bougent pas",
                Upgrade.odds(7, false) == 18 && Upgrade.odds(8, false) == 9 && Upgrade.odds(9, false) == 4
                        && Upgrade.odds(6, false) == 36 && Upgrade.odds(0, false) == 90,
                Upgrade.odds(6, false) + " / " + Upgrade.odds(7, false) + " / " + Upgrade.odds(8, false)
                        + " / " + Upgrade.odds(9, false));
        check("l'Heure Doree : +15 jusqu'a +7, +5 seulement vers +8, +9 et +10",
                Upgrade.odds(6, true) == 51 && Upgrade.odds(7, true) == 23 && Upgrade.odds(8, true) == 14
                        && Upgrade.odds(9, true) == 9,
                Upgrade.odds(6, true) + " / " + Upgrade.odds(7, true) + " / " + Upgrade.odds(8, true)
                        + " / " + Upgrade.odds(9, true));
        check("un echec rend le metal jusqu'a +7, plus vers +8, +9 et +10",
                Upgrade.refunds(0) && Upgrade.refunds(6) && !Upgrade.refunds(7) && !Upgrade.refunds(9),
                "depuis +6 : " + Upgrade.refunds(6) + ", depuis +7 : " + Upgrade.refunds(7));
    }

    // ================================================================ 8. le cycle d'ouverture

    /**
     * « Quand on debute une partie, on commence par l'Aurore, apres la Battue,
     * apres l'Heure Doree, et apres une meteo plus agressive, la Nuit
     * d'Arcencium. » On tire comme la tique le ferait, sans attendre trente
     * minutes de jeu ; puis on lit ce que la partie sauvegarde.
     */
    private static void opening(ServerLevel level) {
        line("--- le cycle d'ouverture des meteos");
        GameState state = GameState.get(level);
        state.restartOpening();
        List<String> drawn = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            com.emerald.weather.Weather w = com.emerald.weather.WeatherManager.drawForAutotest(level);
            drawn.add(w == null ? "rien" : w.id());
        }
        check("les quatre premieres : Aurore, Battue, Heure Doree, Nuit d'Arcencium, dans cet ordre",
                drawn.equals(List.of("aurore", "battue", "heure_doree", "nuit")), String.join(", ", drawn));
        net.minecraft.nbt.CompoundTag saved = state.save(new net.minecraft.nbt.CompoundTag(),
                level.registryAccess());
        check("le pas du cycle est sauvegarde avec la partie : une partie reprise ne rejoue pas l'ouverture",
                state.opening() == 4 && saved.getInt("Opening") == 4,
                "en memoire " + state.opening() + ", sauvegarde " + saved.getInt("Opening"));
        List<com.emerald.weather.Weather> pool = com.emerald.weather.Weather.poolFor(state.phase(level));
        java.util.Set<String> after = new java.util.TreeSet<>();
        boolean inPool = true;
        for (int i = 0; i < 40; i++) {
            com.emerald.weather.Weather w = com.emerald.weather.WeatherManager.drawForAutotest(level);
            after.add(w == null ? "rien" : w.id());
            inPool &= w == null ? pool.isEmpty() : pool.contains(w);
        }
        check("ensuite le tirage reprend dans le vivier de la phase, et le cycle ne se rejoue pas",
                state.opening() == 4 && inPool,
                "phase " + state.phase(level) + " ; tires : " + String.join(", ", after));
        state.restartOpening();                       // le monde d'essai repart propre
    }

    // ================================================================ 9. l'Eclipse

    private static void eclipse(ServerLevel level, BlockPos spawn) {
        line("--- l'Eclipse : verrou, portails, vagues, fermeture, fin");
        com.emerald.weather.Eclipse.clearAll();
        java.util.Optional<net.minecraft.world.entity.EntityType<?>> ghoul =
                net.minecraft.world.entity.EntityType.byString("graveyard:ghoul");
        check("The Graveyard est charge (sinon : python tools/dev_mods.py --server graveyard alexsmobs)",
                ghoul.isPresent(), ghoul.map(Object::toString).orElse("absent"));
        if (ghoul.isEmpty()) {
            return;
        }
        check("la goule porte le tag des horreurs", ghoul.get().is(com.emerald.weather.Eclipse.HORRORS), "-");
        BlockPos probe = spawn.above(2);
        net.minecraft.world.entity.Entity natural = ghoul.get().spawn(level, probe,
                net.minecraft.world.entity.MobSpawnType.NATURAL);
        boolean naturalIn = natural != null && level.getEntity(natural.getUUID()) != null;
        if (natural != null) {
            natural.discard();
        }
        net.minecraft.world.entity.Entity command = ghoul.get().spawn(level, probe,
                net.minecraft.world.entity.MobSpawnType.COMMAND);
        boolean commandIn = command != null && level.getEntity(command.getUUID()) != null;
        if (command != null) {
            command.discard();
        }
        check("hors Eclipse : une goule naturelle est refusee, une goule de commande passe (essais)",
                !naturalIn && commandIn, "naturelle " + naturalIn + ", commande " + commandIn);

        // LE BESTIAIRE DE L'ECLIPSE (§108) : chaque creature installee se cree en monstre
        List<String> absentRoster = new ArrayList<>();
        List<String> notMonster = new ArrayList<>();
        List<String> unkillable = new ArrayList<>();
        List<String> unlocked = new ArrayList<>();
        FakePlayer striker = fake(level, "frappe", probe);
        int presentRoster = 0;
        for (String id : com.emerald.weather.Eclipse.rosterIds()) {
            java.util.Optional<net.minecraft.world.entity.EntityType<?>> type =
                    net.minecraft.world.entity.EntityType.byString(id);
            if (type.isEmpty()) {
                absentRoster.add(id);
                continue;
            }
            presentRoster++;
            // LE VERROU : chacune porte le tag des horreurs, et n'apparait nulle part hors de l'Eclipse
            if (!type.get().is(com.emerald.weather.Eclipse.HORRORS)) {
                unlocked.add(id);
            }
            net.minecraft.world.entity.Entity made = type.get().spawn(level, probe,
                    net.minecraft.world.entity.MobSpawnType.COMMAND);
            // une creature du jeu : l'Eclipse lui donne sa proie (l'esprit vengeur d'EvilCraft n'est
            // declare ni ennemi ni neutre, et chasse pourtant)
            boolean monster = made instanceof net.minecraft.world.entity.Mob;
            if (!monster) {
                notMonster.add(id + (made == null ? " (ne se cree pas)" : " (" + made.getClass().getSimpleName() + ")"));
            }
            // ELLE MEURT sous les coups d'un joueur : sinon sa vague ne mourrait jamais, ni son portail
            if (made != null) {
                // cinq tiques de vie entre deux coups : certaines (Born in Chaos) ont une entree en scene
                // pendant laquelle rien ne les touche
                for (int hit = 0; hit < 40 && made.isAlive(); hit++) {
                    made.invulnerableTime = 0;
                    made.hurt(level.damageSources().playerAttack(striker), 100000.0F);
                    if (made instanceof net.minecraft.world.entity.LivingEntity living && living.isDeadOrDying()) {
                        break;
                    }
                    for (int t = 0; t < 5 && made.isAlive(); t++) {
                        made.tick();
                    }
                }
                boolean dead = !made.isAlive() || (made instanceof net.minecraft.world.entity.LivingEntity l && l.isDeadOrDying());
                if (!dead) {
                    String why = made instanceof net.minecraft.world.entity.LivingEntity l
                            ? " (PV " + Math.round(l.getHealth()) + "/" + Math.round(l.getMaxHealth()) + ", invulnerable "
                            + made.isInvulnerable() + ", effets " + l.getActiveEffects().stream()
                            .map(e -> e.getEffect().getRegisteredName() + " " + e.getAmplifier()).toList() + ")"
                            : "";
                    unkillable.add(id + why);
                }
                made.discard();
            }
        }
        line("bestiaire de l'Eclipse : " + presentRoster + " installes ; absents : "
                + (absentRoster.isEmpty() ? "aucun" : String.join(", ", absentRoster)));
        check("bestiaire de l'Eclipse : au moins douze creatures installees, chacune une creature qui chasse, que les coups tuent, sous le verrou",
                presentRoster >= 12 && notMonster.isEmpty() && unkillable.isEmpty() && unlocked.isEmpty(),
                presentRoster + " installees" + (notMonster.isEmpty() ? "" : ", pas des monstres : " + String.join(", ", notMonster))
                        + (unkillable.isEmpty() ? "" : ", immortelles : " + String.join(", ", unkillable))
                        + (unlocked.isEmpty() ? "" : ", hors du verrou : " + String.join(", ", unlocked)));

        // le terrain autour du point d'apparition, charge : les portails s'y cherchent une place
        for (int cx = -4; cx <= 4; cx++) {
            for (int cz = -4; cz <= 4; cz++) {
                level.getChunk((spawn.getX() >> 4) + cx, (spawn.getZ() >> 4) + cz);
            }
        }
        com.emerald.weather.Eclipse.start();
        BlockPos village = spawn.offset(300, 0, 300);   // loin : il ne gene pas la pose
        int opened = com.emerald.weather.Eclipse.openAround(level, spawn, village, 3);
        List<BlockPos> rifts = com.emerald.weather.Eclipse.rifts();
        boolean blocks = rifts.stream().allMatch(p -> level.getBlockState(p).is(
                com.emerald.block.ModBlocks.ECLIPSE_PORTAL.get()));
        double nearest = rifts.stream().mapToDouble(p -> Math.sqrt(p.distSqr(spawn))).min().orElse(0);
        double farthest = rifts.stream().mapToDouble(p -> Math.sqrt(p.distSqr(spawn))).max().orElse(0);
        // DEUX AU MOINS : le terrain d'essai s'est rempli (l'arene, les autres chantiers), et un
        // relief tres accidente peut aussi, en partie, n'en laisser que deux
        check("deux ou trois portails s'ouvrent, a 26-74 blocs (l'anneau s'elargit si la place manque), leurs blocs poses",
                opened >= 2 && blocks && nearest >= 25 && farthest <= 75,
                opened + " ouverts, de " + Math.round(nearest) + " a " + Math.round(farthest) + " blocs, " + rifts);

        net.minecraft.world.entity.Entity naturalDuring = ghoul.get().spawn(level, probe,
                net.minecraft.world.entity.MobSpawnType.NATURAL);
        boolean naturalDuringIn = naturalDuring != null && level.getEntity(naturalDuring.getUUID()) != null;
        if (naturalDuring != null) {
            naturalDuring.discard();
        }
        check("pendant l'Eclipse aussi, pas d'apparition naturelle : les horreurs ne sortent que des portails",
                !naturalDuringIn, "naturelle " + naturalDuringIn);

        for (int t = 0; t < 60 + 30 * 4 + 5; t++) {
            com.emerald.weather.Eclipse.tickForAutotest(level);
        }
        int emerged = 0;
        boolean allRoster = true;
        boolean allTagged = true;
        java.util.Set<String> kinds = new java.util.TreeSet<>();
        for (BlockPos p : rifts) {
            for (net.minecraft.world.entity.Entity e : com.emerald.weather.Eclipse.aliveAt(level, p)) {
                emerged++;
                kinds.add(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString());
                allRoster &= com.emerald.weather.Eclipse.inRoster(e.getType());
                allTagged &= e.getTags().contains(com.emerald.weather.Eclipse.TAG)
                        && e.getTags().contains(com.emerald.weather.WeatherEffects.TAG_STORM);
            }
        }
        check("la vague : quatre horreurs par portail, toutes du bestiaire de l'Eclipse, marquees Eclipse et tempete",
                emerged == 4 * rifts.size() && allRoster && allTagged,
                emerged + " sorties : " + String.join(", ", kinds));

        BlockPos first = rifts.get(0);
        List<String> killed = new ArrayList<>();
        FakePlayer hunter = fake(level, "chasseur", first.above());
        // JUSQU'A CE QUE LA VAGUE SOIT VRAIMENT MORTE : un revenant de The Graveyard se releve parfois
        for (int round = 0; round < 40 && !com.emerald.weather.Eclipse.aliveAt(level, first).isEmpty(); round++) {
            for (net.minecraft.world.entity.Entity e : com.emerald.weather.Eclipse.aliveAt(level, first)) {
                // UN VRAI COUP DE JOUEUR : le spectre de The Graveyard est immunise contre tout ce qui
                // ignore l'armure -- /kill, et meme les degats generiques -- et contre les fleches.
                // A l'epee, il meurt comme un autre.
                e.invulnerableTime = 0;
                e.hurt(level.damageSources().playerAttack(hunter), 100000.0F);
                killed.add(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath()
                        + (e.isAlive() ? " (vivant)" : ""));
            }
            for (int t = 0; t < 5; t++) {
                com.emerald.weather.Eclipse.tickForAutotest(level);
            }
        }
        com.emerald.weather.Eclipse.tickForAutotest(level);
        line("premier portail : tues " + killed + ", encore vivants " + com.emerald.weather.Eclipse.aliveAt(level, first).size());
        boolean closed = !com.emerald.weather.Eclipse.rifts().contains(first)
                && level.getBlockState(first).isAir();
        int shards = 0;
        for (net.minecraft.world.entity.item.ItemEntity item : level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(first).inflate(4))) {
            if (item.getItem().is(com.emerald.item.ModItems.FATE_SHARD.get())) {
                shards += item.getItem().getCount();
                item.discard();
            }
        }
        // AU MOINS les Eclats du portail : tuees par un joueur, les horreurs lachent aussi le
        // butin des monstres de tempete (un Eclat une fois sur deux)
        check("sa vague morte, le portail se referme et laisse ses Eclats du Destin",
                closed && shards >= com.emerald.weather.Eclipse.SHARDS,
                "referme " + closed + ", Eclats " + shards);

        // LES GUETTEURS (§108) : une silhouette immobile, invulnerable ; regardee en face, elle s'en va
        // il ne se pose que la ou on le verrait : au point d'apparition, sinon a 24 blocs de la
        FakePlayer watched = fake(level, "guette", spawn.above());
        net.minecraft.world.entity.Entity watcher = null;
        StringBuilder misses = new StringBuilder();
        int[][] stands = {{0, 0}, {24, 0}, {-24, 0}, {0, 24}, {0, -24}};
        for (int[] stand : stands) {
            if (watcher != null) {
                break;
            }
            int sx = spawn.getX() + stand[0];
            int sz = spawn.getZ() + stand[1];
            watched.moveTo(sx + 0.5, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    sx, sz), sz + 0.5, 0.0F, 0.0F);
            for (int attempt = 0; attempt < 12 && watcher == null; attempt++) {
                watched.setYRot(attempt * 30.0F);
                watcher = com.emerald.weather.EclipseWatchers.appearForTest(level, watched);
            }
            if (watcher == null) {
                misses.append(" / (").append(stand[0]).append(", ").append(stand[1]).append(") ")
                        .append(com.emerald.weather.EclipseWatchers.lastMiss());
            }
        }
        line("guetteur : " + (misses.length() == 0 ? "pose depuis le point d'apparition" : "places refusees" + misses));
        boolean still = watcher instanceof net.minecraft.world.entity.Mob mob && mob.isNoAi() && mob.isInvulnerable()
                && mob.isSilent() && mob.getTags().contains(com.emerald.weather.EclipseWatchers.TAG)
                && mob.getTags().contains(com.emerald.weather.Eclipse.TAG);
        double watchDistance = watcher == null ? 0 : Math.sqrt(watcher.distanceToSqr(watched));
        // on le voit : rien entre les yeux du cobaye et sa tete
        boolean inSight = watcher != null && level.clip(new net.minecraft.world.level.ClipContext(watched.getEyePosition(),
                watcher.position().add(0.0, watcher.getBbHeight() * 0.85, 0.0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                watched)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
        boolean vanished = false;
        if (watcher != null) {
            // le cobaye le regarde en face
            net.minecraft.world.phys.Vec3 to = watcher.position().add(0.0, watcher.getBbHeight() * 0.7, 0.0)
                    .subtract(watched.getEyePosition());
            watched.setYRot((float) (Math.toDegrees(Math.atan2(-to.x, to.z))));
            watched.setXRot((float) (-Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)))));
            List<net.minecraft.server.level.ServerPlayer> one = List.of(watched);
            com.emerald.weather.EclipseWatchers.tickForTest(level, one);
            boolean stillThere = watcher.isAlive();
            com.emerald.weather.EclipseWatchers.tickForTest(level, one);
            vanished = stillThere && !watcher.isAlive();
        }
        check("un guetteur se pose au bord du noir (15-24 blocs), en vue, immobile, muet, invulnerable ; regarde en face, il s'en va",
                still && inSight && watchDistance >= 14 && watchDistance <= 27 && vanished,
                (watcher == null ? "aucun" : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(watcher.getType())
                        + " a " + Math.round(watchDistance) + " blocs") + ", en vue " + inSight + ", immobile " + still
                        + ", parti " + vanished);

        int left = com.emerald.weather.Eclipse.rifts().size();
        com.emerald.weather.Eclipse.endForAutotest(level);
        long horrorsLeft = 0;
        for (net.minecraft.world.entity.Entity e : level.getAllEntities()) {
            if (e.getTags().contains(com.emerald.weather.Eclipse.TAG)) {
                horrorsLeft++;
            }
        }
        boolean gone = rifts.stream().allMatch(p -> level.getBlockState(p).isAir());
        int loose = 0;
        for (BlockPos p : rifts) {
            loose += level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(p).inflate(4),
                    i -> i.getItem().is(com.emerald.item.ModItems.FATE_SHARD.get())).size();
        }
        check("fin de l'Eclipse : les " + left + " portails restants implosent sans rien laisser, les horreurs se dissolvent",
                gone && horrorsLeft == 0 && loose == 0 && !com.emerald.weather.Eclipse.active(),
                "blocs retires " + gone + ", horreurs restantes " + horrorsLeft + ", Eclats au sol " + loose);
    }

    // ============================================================ 10. les bestiaires

    private static void bestiary(ServerLevel level) {
        line("--- les bestiaires des meteos : presents, hostiles, jamais d'horreur");
        List<String> absent = new ArrayList<>();
        List<String> passive = new ArrayList<>();
        List<String> horror = new ArrayList<>();
        int present = 0;
        List<String> ids = Bestiary.allIds();
        for (String id : ids) {
            java.util.Optional<net.minecraft.world.entity.EntityType<?>> type =
                    net.minecraft.world.entity.EntityType.byString(id);
            if (type.isEmpty()) {
                absent.add(id);
                continue;
            }
            present++;
            if (type.get().is(com.emerald.weather.Eclipse.HORRORS)) {
                horror.add(id);
            }
            net.minecraft.world.entity.Entity made = type.get().create(level);
            if (!(made instanceof net.minecraft.world.entity.monster.Enemy)) {
                passive.add(id + (made == null ? " (ne se cree pas)" : " (" + made.getClass().getSimpleName() + ")"));
            }
            if (made != null) {
                made.discard();
            }
        }
        line("presents " + present + " / " + ids.size() + " ; absents : " + (absent.isEmpty() ? "aucun" : String.join(", ", absent)));
        check("aucune horreur de l'Eclipse dans les bestiaires", horror.isEmpty(), String.join(", ", horror));
        check("chaque monstre present est un ennemi (Enemy), aucun marchand ni animal neutre",
                passive.isEmpty(), passive.isEmpty() ? present + " ennemis" : String.join(", ", passive));
        for (com.emerald.weather.Weather w : new com.emerald.weather.Weather[]{com.emerald.weather.Weather.NUIT,
                com.emerald.weather.Weather.METEORES, com.emerald.weather.Weather.DECHIRURE,
                com.emerald.weather.Weather.ORAGE, com.emerald.weather.Weather.BATTUE}) {
            StringBuilder sizes = new StringBuilder();
            for (int tier = 1; tier <= 3; tier++) {
                sizes.append(tier == 1 ? "" : " / ").append(Bestiary.resolve(Bestiary.forWeather(w, tier)).size());
            }
            line(w.id() + " : " + sizes + " monstres par palier");
        }
    }

    // ============================================================ 11. les sanctuaires

    /**
     * « Chaque sanctuaire devrait etre different, au moins au niveau des monstres et au mieux
     * aussi au niveau du visuel. » On lit les trois garnisons, on traduit des blocs dans les
     * trois matieres, et l'on tire les themes d'une partie A PART (celle du monde d'essai
     * n'est pas touchee).
     */
    private static void sanctuaries(ServerLevel level, BlockPos spawn) {
        line("--- les trois sanctuaires : trois garnisons, trois matieres, tires au sort");
        List<String> absent = new ArrayList<>();
        List<String> passive = new ArrayList<>();
        List<String> horror = new ArrayList<>();
        List<String> thin = new ArrayList<>();
        List<String> shared = new ArrayList<>();
        List<String> flat = new ArrayList<>();
        int cited = 0;
        for (int tier = 1; tier <= 3; tier++) {
            Map<String, String> owner = new HashMap<>();
            for (SanctuaryTheme theme : SanctuaryTheme.values()) {
                int resolved = 0;
                for (String id : theme.monsters(tier)) {
                    cited++;
                    String before = owner.put(id, theme.id);
                    if (before != null && !before.equals(theme.id)) {
                        shared.add(id + " (" + before + " et " + theme.id + ", palier " + tier + ")");
                    }
                    java.util.Optional<EntityType<?>> type = EntityType.byString(id);
                    if (type.isEmpty()) {
                        absent.add(id);
                        continue;
                    }
                    resolved++;
                    if (type.get().is(com.emerald.weather.Eclipse.HORRORS)) {
                        horror.add(id);
                    }
                    Entity made = type.get().create(level);
                    if (!(made instanceof net.minecraft.world.entity.monster.Enemy)) {
                        passive.add(id + (made == null ? " (ne se cree pas)" : " (" + made.getClass().getSimpleName() + ")"));
                    }
                    if (made != null) {
                        made.discard();
                    }
                }
                if (resolved < 4) {
                    thin.add(theme.id + " palier " + tier + " : " + resolved);
                }
            }
        }
        for (SanctuaryTheme theme : SanctuaryTheme.values()) {
            if (new java.util.HashSet<>(theme.monsters(1)).equals(new java.util.HashSet<>(theme.monsters(3)))) {
                flat.add(theme.id);
            }
        }
        line(cited + " monstres cites ; absents : " + (absent.isEmpty() ? "aucun" : String.join(", ", absent)));
        check("chaque monstre des garnisons est charge (sinon : les mods du banc 10 au serveur des bancs)",
                absent.isEmpty(), absent.isEmpty() ? cited + " presents" : String.join(", ", absent));
        check("chaque garde est un ennemi, jamais une horreur de l'Eclipse",
                passive.isEmpty() && horror.isEmpty(), passive.isEmpty() && horror.isEmpty() ? "-"
                        : String.join(", ", passive) + " ; horreurs : " + String.join(", ", horror));
        check("de la variete : quatre especes au moins par theme et par palier", thin.isEmpty(),
                thin.isEmpty() ? "-" : String.join(", ", thin));
        check("aucun monstre commun a deux sanctuaires au meme palier", shared.isEmpty(),
                shared.isEmpty() ? "-" : String.join(", ", shared));
        check("chaque garnison change entre le premier et le troisieme palier", flat.isEmpty(),
                flat.isEmpty() ? "-" : String.join(", ", flat));

        // LES MATIERES : trois briques differentes, la forme gardee, l'ancre intacte
        java.util.Set<net.minecraft.world.level.block.Block> bricks = new java.util.HashSet<>();
        List<String> shape = new ArrayList<>();
        net.minecraft.world.level.block.state.BlockState stair = com.emerald.block.ModBlocks.GANGUE_BRICK_STAIRS.get()
                .defaultBlockState()
                .setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.EAST)
                .setValue(net.minecraft.world.level.block.StairBlock.HALF,
                        net.minecraft.world.level.block.state.properties.Half.TOP);
        net.minecraft.world.level.block.state.BlockState slab = com.emerald.block.ModBlocks.GANGUE_BRICK_SLAB.get()
                .defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                        net.minecraft.world.level.block.state.properties.SlabType.TOP);
        net.minecraft.world.level.block.state.BlockState anchor = com.emerald.block.ModBlocks.PRISMATIC_ANCHOR.get()
                .defaultBlockState();
        for (SanctuaryTheme theme : SanctuaryTheme.values()) {
            bricks.add(theme.apply(com.emerald.block.ModBlocks.GANGUE_BRICKS.get().defaultBlockState()).getBlock());
            net.minecraft.world.level.block.state.BlockState s = theme.apply(stair);
            if (!(s.getBlock() instanceof net.minecraft.world.level.block.StairBlock)
                    || s.getValue(net.minecraft.world.level.block.StairBlock.FACING) != net.minecraft.core.Direction.EAST
                    || s.getValue(net.minecraft.world.level.block.StairBlock.HALF)
                    != net.minecraft.world.level.block.state.properties.Half.TOP
                    || s.getBlock() == stair.getBlock()) {
                shape.add(theme.id + " escalier -> " + s);
            }
            net.minecraft.world.level.block.state.BlockState h = theme.apply(slab);
            if (!(h.getBlock() instanceof net.minecraft.world.level.block.SlabBlock)
                    || h.getValue(net.minecraft.world.level.block.SlabBlock.TYPE)
                    != net.minecraft.world.level.block.state.properties.SlabType.TOP) {
                shape.add(theme.id + " dalle -> " + h);
            }
            if (!(theme.apply(com.emerald.block.ModBlocks.GANGUE_BRICK_WALL.get().defaultBlockState()).getBlock()
                    instanceof net.minecraft.world.level.block.WallBlock)) {
                shape.add(theme.id + " muret");
            }
            if (theme.apply(anchor) != anchor) {
                shape.add(theme.id + " touche a l'ancre");
            }
        }
        bricks.remove(com.emerald.block.ModBlocks.GANGUE_BRICKS.get());
        line("briques de la muraille : " + bricks.stream().map(b -> BuiltInRegistries.BLOCK.getKey(b).getPath())
                .sorted().toList());
        check("trois matieres : la brique de gangue devient trois blocs differents", bricks.size() == 3,
                bricks.size() + " blocs");
        check("la traduction garde la forme (escalier tourne et haut, dalle haute, muret) et laisse l'ancre",
                shape.isEmpty(), shape.isEmpty() ? "-" : String.join(" ; ", shape));
        boolean pyramid = SanctuaryTheme.SABLES.apply(Blocks.SANDSTONE.defaultBlockState()).is(Blocks.SANDSTONE)
                && !SanctuaryTheme.GIVRE.apply(Blocks.SANDSTONE.defaultBlockState()).is(Blocks.SANDSTONE)
                && !SanctuaryTheme.BRAISES.apply(Blocks.SANDSTONE.defaultBlockState()).is(Blocks.SANDSTONE);
        check("la pyramide garde son gres aux Sables, le quitte au Givre et aux Braises", pyramid, "-");

        // LE TIRAGE, sur une partie a part
        GameState trial = new GameState();
        List<BlockPos> ring = List.of(spawn.offset(450, 0, 0), spawn.offset(-225, 0, 390), spawn.offset(-225, 0, -390));
        trial.setAnchors(ring);
        trial.assignThemes(level.random);
        java.util.Set<SanctuaryTheme> drawn = java.util.EnumSet.noneOf(SanctuaryTheme.class);
        for (int i = 0; i < 3; i++) {
            drawn.add(trial.themeAt(i));
        }
        check("trois ancres, trois themes", drawn.size() == 3, drawn.toString());
        SanctuaryTheme second = trial.themeAt(1);
        List<BlockPos> raised = new ArrayList<>(ring);
        raised.set(1, ring.get(1).above(42));
        trial.setAnchors(raised);                     // l'ancre monte coiffer sa pyramide
        trial.setGarrisonRank(2, 3);
        GameState back = GameState.load(trial.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()),
                level.registryAccess());
        check("l'ancre montee au faite garde son theme ; themes et paliers de garnison sauvegardes",
                trial.themeOf(raised.get(1)) == second && back.themeAt(0) == trial.themeAt(0)
                        && back.themeAt(1) == second && back.themeAt(2) == trial.themeAt(2)
                        && back.garrisonRank(2) == 3 && back.garrisonRank(0) == 1,
                "releve : " + back.themeAt(0) + ", " + back.themeAt(1) + ", " + back.themeAt(2)
                        + " ; paliers " + back.garrisonRank(0) + " / " + back.garrisonRank(2));
        int[][] seen = new int[3][3];
        for (int game = 0; game < 90; game++) {
            trial.assignThemes(level.random);
            for (int i = 0; i < 3; i++) {
                seen[i][trial.themeAt(i).ordinal()]++;
            }
        }
        boolean mixed = true;
        StringBuilder grid = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            grid.append(i == 0 ? "" : " | ").append("ancre ").append(i + 1).append(" :");
            for (int t = 0; t < 3; t++) {
                mixed &= seen[i][t] >= 10;
                grid.append(' ').append(seen[i][t]);
            }
        }
        check("tires au sort : sur 90 parties, chaque theme tombe sur chaque ancre", mixed, grid.toString());

        // LES GARDES : du theme demande, et coiffes s'ils brulent au soleil
        BlockPos post = spawn.above(2);
        List<String> strangers = new ArrayList<>();
        List<String> bare = new ArrayList<>();
        int guards = 0;
        for (SanctuaryTheme theme : SanctuaryTheme.values()) {
            for (int i = 0; i < 8; i++) {
                SanctuaryGarrison.postGuard(level, post, 3, theme);
            }
            for (Entity guard : level.getEntities((Entity) null, new net.minecraft.world.phys.AABB(post).inflate(6),
                    e -> e.getTags().contains(SanctuaryGarrison.TAG_GUARD))) {
                guards++;
                String id = BuiltInRegistries.ENTITY_TYPE.getKey(guard.getType()).toString();
                if (!theme.monsters(1).contains(id)) {
                    strangers.add(theme.id + " : " + id);
                }
                if (guard.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD)
                        && guard instanceof net.minecraft.world.entity.Mob mob
                        && mob.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
                    bare.add(id);
                }
                guard.discard();
            }
        }
        check("les gardes postes viennent du premier palier de leur theme", guards >= 18 && strangers.isEmpty(),
                guards + " gardes" + (strangers.isEmpty() ? "" : " ; etrangers : " + String.join(", ", strangers)));
        check("un garde mort-vivant est coiffe : il ne brule pas a midi sur sa tour", bare.isEmpty(),
                bare.isEmpty() ? "-" : String.join(", ", bare));
    }

    // ============================================================ 12. l'arene du boss

    /**
     * « L'arene de Jak 3 avec la lave », a sol praticable (choix du joueur) : on lit le volume
     * que Finale pose, sans le poser -- ou nait le boss, ou vont les gardes, ou coule la lave.
     */
    private static void arena(MinecraftServer server) {
        line("--- l'arene du boss : Spargus, sa lave, ses places");
        com.emerald.jak.JakVolume volume = com.emerald.jak.JakVolume.load(server, Finale.ARENA_VOLUME);
        Finale.ArenaMarks marks = Finale.ArenaMarks.load(server);
        check("le volume de l'arene et ses reperes sont la, du meme sha1",
                volume != null && marks != null && marks.sha1().equals(volume.sha1()),
                (volume == null ? "volume absent" : volume.width() + "x" + volume.height() + "x" + volume.depth())
                        + (marks == null ? ", reperes absents" : ", " + marks.guards().size() + " gardes"));
        if (volume == null || marks == null) {
            return;
        }
        BlockPos c = marks.centre();
        boolean standing = volume.stateAt(c.getX(), c.getY(), c.getZ()).isAir()
                && volume.stateAt(c.getX(), c.getY() + 1, c.getZ()).isAir()
                && volume.stateAt(c.getX(), c.getY() - 1, c.getZ()).is(Blocks.SMOOTH_SANDSTONE);
        int nearest = Integer.MAX_VALUE;
        int lava = 0;
        List<String> leaks = new ArrayList<>();
        for (int y = 0; y < volume.height(); y++) {
            for (int z = 0; z < volume.depth(); z++) {
                for (int x = 0; x < volume.width(); x++) {
                    if (!volume.stateAt(x, y, z).is(Blocks.LAVA)) {
                        continue;
                    }
                    lava++;
                    nearest = Math.min(nearest, Math.max(Math.abs(x - c.getX()), Math.abs(z - c.getZ())));
                    int[][] around = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}};
                    for (int[] d : around) {
                        int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                        boolean inside = nx >= 0 && ny >= 0 && nz >= 0 && nx < volume.width() && nz < volume.depth();
                        // sous le sol, l'air du volume devient la terre cuite du socle (Finale) : il tient
                        boolean held = inside && (ny < marks.floor() || !volume.stateAt(nx, ny, nz).isAir());
                        if (!held && leaks.size() < 5) {
                            leaks.add(x + "," + y + "," + z);
                        }
                    }
                }
            }
        }
        check("le boss nait sur le gres du sol, a l'air libre, a plus de dix blocs de toute lave",
                standing && nearest > 10, "centre " + c.toShortString() + ", lave la plus proche a " + nearest);
        check("la lave coule dans ses rigoles et ses fosses : rien ne fuit, ni de cote ni dessous",
                lava >= 400 && leaks.isEmpty(), lava + " blocs de lave" + (leaks.isEmpty() ? "" : " ; fuites en " + leaks));
        List<String> wet = new ArrayList<>();
        for (BlockPos g : marks.guards()) {
            if (!volume.stateAt(g.getX(), g.getY(), g.getZ()).isAir()
                    || !volume.stateAt(g.getX(), g.getY() - 1, g.getZ()).is(Blocks.SMOOTH_SANDSTONE)) {
                wet.add(g.toShortString());
            }
        }
        check("les gardes se postent sur le sol, jamais dans une rigole", !marks.guards().isEmpty() && wet.isEmpty(),
                marks.guards().size() + " places" + (wet.isEmpty() ? "" : " ; mauvaises : " + wet));
        boolean path = true;
        for (int z = c.getZ(); z < volume.depth(); z++) {
            if (volume.stateAt(c.getX(), c.getY() - 2, z).is(Blocks.LAVA)
                    || volume.stateAt(c.getX(), c.getY() - 3, z).is(Blocks.LAVA)) {
                path = false;
            }
        }
        check("de la porte sud au boss, on marche sans enjamber de lave (le passage de l'anneau)", path, "-");
        // LES BOSS GEANTS (le joueur, 24 sept.) : chacun agrandi comme en partie, puis mesure
        ServerLevel overworld = server.overworld();
        List<String> sizes = new ArrayList<>();
        boolean giants = true;
        for (String id : Finale.bosses()) {
            java.util.Optional<EntityType<?>> type = EntityType.byString(id);
            Entity made = type.isEmpty() ? null : type.get().create(overworld);
            if (!(made instanceof net.minecraft.world.entity.LivingEntity boss)) {
                giants = false;
                sizes.add(id + " absent");
                continue;
            }
            Finale.giant(boss);
            boss.refreshDimensions();
            giants &= boss.getBbHeight() >= 8.0F && boss.getMaxHealth() >= 600.0F;
            sizes.add(String.format(Locale.ROOT, "%s %.1f x %.1f, %.0f PV", id.substring(id.indexOf(':') + 1),
                    boss.getBbWidth(), boss.getBbHeight(), boss.getMaxHealth()));
            boss.discard();
        }
        check("quatre boss geants : huit blocs de haut au moins (un joueur en fait 1,8), six cents PV au moins",
                giants && sizes.size() == 4, String.join(" ; ", sizes));
        // LA COMMANDE D'ESSAI : « finale ignis », sans guillemets ni identifiant
        var trial = server.getCommands().getDispatcher().getRoot().getChild("arcencium").getChild("finale");
        List<String> named = new ArrayList<>();
        for (String id : Finale.bosses()) {
            var node = trial.getChild(id.substring(id.indexOf(':') + 1));
            if (node != null && node.getCommand() != null) {
                named.add(node.getName());
            }
        }
        check("la commande d'essai appelle chacun des quatre boss par son nom court", named.size() == 4, String.join(", ", named));
    }

    // ============================================================ 12 bis. les quatre arenes, leurs dangers (cahier §133)

    /**
     * Les quatre themes ont leurs blocs et leurs textes ; puis, sur une place vide, chaque theme se bat contre un joueur
     * factice, l'heure courant tique par tique : tout s'annonce, un coup prend la part prevue et ne tue jamais, le boss n'en
     * souffre pas, et tout s'arrete avec lui.
     */
    private static void arenaDangers(MinecraftServer server, ServerLevel level, BlockPos spawn) {
        line("--- les quatre arenes : matieres, textes, dangers");
        List<String> odd = new ArrayList<>();
        java.util.Set<String> floors = new java.util.HashSet<>();
        for (ArenaTheme theme : ArenaTheme.values()) {
            var blocks = theme.palette();
            floors.add(blocks[1].getBlock().toString());
            for (int i = 1; i < blocks.length; i++) {
                if (blocks[i] != null && blocks[i].is(Blocks.STONE)) {
                    odd.add(theme.id() + " " + i);
                }
            }
        }
        java.util.Set<ArenaTheme> owned = new java.util.HashSet<>();
        for (String id : Finale.bosses()) {
            owned.add(ArenaTheme.of(id));
        }
        check("un theme par boss, un sol par theme, tous leurs blocs existent", odd.isEmpty() && owned.size() == 4 && floors.size() == 4, String.join(", ", odd));
        List<String> silent = new ArrayList<>();
        for (String lang : new String[]{"fr_fr", "fr_ca", "fr_ch", "en_us"}) {
            try (var in = ArcenciumAutotest.class.getResourceAsStream("/assets/emeraldweapons/lang/" + lang + ".json")) {
                var texts = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (ArenaTheme theme : ArenaTheme.values()) {
                    for (String what : new String[]{"title", "sub", "sign", "boss", "epithet", "danger", "rage1", "rage2"}) {
                        if (!texts.has(theme.key(what))) {
                            silent.add(lang + " " + theme.key(what));
                        }
                    }
                }
                for (String gone : new String[]{"game.emeraldweapons.rainbow", "goal.emeraldweapons.faisceau", "guide.emeraldweapons.faisceau"}) {
                    if (texts.has(gone)) {
                        silent.add(lang + " garde " + gone);
                    }
                }
            } catch (IOException | RuntimeException e) {
                silent.add(lang + " illisible");
            }
        }
        check("les textes des quatre arenes sont la, dans les quatre langues ; le Faisceau n'y est plus", silent.isEmpty(),
                silent.isEmpty() ? "-" : silent.subList(0, Math.min(4, silent.size())).toString());

        // une place de pierre en plein ciel : le sol plat de l'arene
        BlockPos at = new BlockPos(spawn.getX(), 220, spawn.getZ());
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-34, -1, -34), at.offset(34, -1, 34))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        }
        long now = 0L;
        for (ArenaTheme theme : ArenaTheme.values()) {
            ArenaHazards.clear();
            Zombie boss = zombie(level, at.offset(0, 0, -6), 0.0F);
            FakePlayer player = mortal(level, "arene-" + theme.id(), at.offset(4, 0, 10));
            float whole = player.getHealth();
            int blows = 0;
            float worst = 0.0F;
            float least = 1.0F;
            long first = -1L;
            boolean before = false;                       // un coup sans annonce
            now = (now / ArenaTheme.BLOW + 2) * ArenaTheme.BLOW;
            long start = now;
            double[] spot = new double[2];
            for (; now < start + 2400; now++) {
                if (now == start + 1200 && boss != null) {
                    boss.setHealth(boss.getMaxHealth() * 0.2F);
                }
                if (theme == ArenaTheme.DESERT) {
                    ArenaPaths.devil(0, now / 20.0, spot);        // il suit le tourbillon : on doit le sentir
                    player.moveTo(at.getX() + 0.5 + spot[0], at.getY(), at.getZ() + 0.5 + spot[1]);
                } else {
                    player.moveTo(at.getX() + 4.5, at.getY(), at.getZ() + 10.5);
                }
                player.invulnerableTime = 0;
                int warned = ArenaHazards.live();
                ArenaHazards.step(level, at, theme, () -> boss, List.of(player), now);
                float taken = (whole - player.getHealth()) / whole;
                if (taken > 0.001F) {
                    blows++;
                    worst = Math.max(worst, taken);
                    least = Math.min(least, taken);
                    before |= theme != ArenaTheme.DESERT && warned == 0;
                    first = first < 0 ? now - start : first;
                    player.setHealth(whole);
                }
            }
            check(theme.id() + " : des coups annonces, de sept a vingt centiemes de la vie, apres un repit",
                    // un trou noir s'ouvre a cote et TIRE a lui (chez le client) : immobile sans etre tire, on n'en prend que quelques-uns
                    blows >= (theme == ArenaTheme.VIDE ? 1 : 4) && !before && least > 0.06F && worst < 0.21F && first >= 70,
                    String.format(Locale.ROOT, "%d coups en deux minutes, de %.0f a %.0f %%, le premier apres %.1f s", blows, least * 100, worst * 100, first / 20.0));
            // au bord de la mort, le lieu laisse un demi-coeur
            player.setHealth(1.5F);
            for (long end = now + 700; now < end; now++) {
                player.invulnerableTime = 0;
                if (theme == ArenaTheme.DESERT) {
                    ArenaPaths.devil(0, now / 20.0, spot);
                    player.moveTo(at.getX() + 0.5 + spot[0], at.getY(), at.getZ() + 0.5 + spot[1]);
                } else {
                    player.moveTo(at.getX() + 4.5, at.getY(), at.getZ() + 10.5);
                }
                ArenaHazards.step(level, at, theme, () -> boss, List.of(player), now);
            }
            check(theme.id() + " : le lieu ne tue jamais, et n'abime pas le boss", player.isAlive() && player.getHealth() >= 1.0F && boss != null
                    && Math.abs(boss.getHealth() - boss.getMaxHealth() * 0.2F) < 0.1F, "reste " + player.getHealth());
            if (theme == ArenaTheme.FOURNAISE) {
                // le ciel est au boss : un orage en cours cede la place a la tique suivante
                com.emerald.weather.WeatherManager.force(level, com.emerald.weather.Weather.ORAGE, 2400);
                com.emerald.weather.WeatherManager.onLevelTick(new net.neoforged.neoforge.event.tick.LevelTickEvent.Post(() -> true, level));
                check("une meteo en cours cede le ciel au boss qu'on affronte",
                        ArenaHazards.fighting() && !com.emerald.weather.WeatherManager.current().real(), com.emerald.weather.WeatherManager.current().id());
            }
            // le boss tombe : plus rien ne s'ouvre
            for (long end = now + 200; now < end; now++) {
                ArenaHazards.step(level, at, theme, () -> null, List.of(player), now);
            }
            check(theme.id() + " : sans boss, plus rien ne s'ouvre", ArenaHazards.live() == 0 && !ArenaHazards.fighting(), ArenaHazards.live() + " en cours");
            if (boss != null) {
                boss.discard();
            }
        }
        // ce que montre le sol est ce qui touche
        check("une bombe touche dans son cercle, pas a cote",
                ArenaHazards.touches(ArenaPaths.BOMB, 0, 0, 0, 0, 0, ArenaPaths.BOMB_REACH - 0.1, 0, 0)
                        && !ArenaHazards.touches(ArenaPaths.BOMB, 0, 0, 0, 0, 0, ArenaPaths.BOMB_REACH + 0.1, 0, 0)
                        && !ArenaHazards.touches(ArenaPaths.BOMB, 0, 0, 0, 0, 0, 0, 5, 0), "-");
        check("une fissure touche sur sa ligne, pas derriere, ni de cote, ni qui saute haut",
                ArenaHazards.touches(ArenaPaths.LINE, 0, 0, 0, 0, 20, 12, 0, 1.0) && !ArenaHazards.touches(ArenaPaths.LINE, 0, 0, 0, 0, 20, -3, 0, 0)
                        && !ArenaHazards.touches(ArenaPaths.LINE, 0, 0, 0, 0, 20, 12, 0, 1.6) && !ArenaHazards.touches(ArenaPaths.LINE, 0, 0, 0, 0, 20, 12, 4, 0), "-");
        ArenaHazards.clear();
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-34, -1, -34), at.offset(34, -1, 34))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    // ============================================================ 13. l'alignement

    /** Un joueur factice equipe : arme, armure, runes, niveau Heros ; les attributs poses a la main. */
    private static FakePlayer armed(ServerLevel level, String name, BlockPos feet,
                                    net.minecraft.world.item.Item weaponItem, int weaponUp, int weaponRank,
                                    net.minecraft.world.item.Item[] armour, int armourUp, int armourRank,
                                    int runeRank, int heroLevel, int[] paths) {
        FakePlayer fake = fake(level, name, feet);
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(name.hashCode());
        net.minecraft.world.item.ItemStack weapon = new net.minecraft.world.item.ItemStack(weaponItem);
        com.emerald.item.Upgrade.set(weapon, weaponUp);
        com.emerald.item.GearRarity.set(weapon, com.emerald.item.GearRarity.values()[weaponRank]);
        if (runeRank > 0) {
            com.emerald.rune.Runes.engrave(weapon, com.emerald.rune.RuneMark.roll(
                    com.emerald.rune.RuneFamily.WEAPON, runeRank, random));
        }
        fake.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, weapon);
        net.minecraft.world.entity.EquipmentSlot[] slots = {net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET};
        for (int i = 0; i < 4 && armour != null; i++) {
            net.minecraft.world.item.ItemStack piece = new net.minecraft.world.item.ItemStack(armour[i]);
            com.emerald.item.Upgrade.set(piece, armourUp);
            com.emerald.item.GearRarity.set(piece, com.emerald.item.GearRarity.values()[armourRank]);
            if (runeRank > 0 && i > 0) {
                com.emerald.rune.Runes.engrave(piece, com.emerald.rune.RuneMark.roll(
                        com.emerald.rune.RuneFamily.ARMOR, runeRank, random));
            }
            fake.setItemSlot(slots[i], piece);
        }
        net.minecraft.nbt.CompoundTag data = fake.getPersistentData();
        data.putInt("HeroLevel", heroLevel);
        com.emerald.hero.HeroStat[] order = {com.emerald.hero.HeroStat.ATTAQUE, com.emerald.hero.HeroStat.ELEMENT,
                com.emerald.hero.HeroStat.DEFENSE, com.emerald.hero.HeroStat.VITALITE};
        for (int i = 0; i < 4; i++) {
            data.putInt(order[i].tag(), paths[i]);
        }
        equipNow(fake);
        com.emerald.hero.HeroEvents.apply(fake);
        com.emerald.rune.RuneEvents.apply(fake);
        return fake;
    }

    /** Les attributs de l'equipement porte, poses tout de suite (le jeu le fait a la tique suivante). */
    private static void equipNow(net.minecraft.world.entity.LivingEntity entity) {
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            net.minecraft.world.item.ItemStack stack = entity.getItemBySlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            stack.forEachModifier(slot, (attribute, modifier) -> {
                net.minecraft.world.entity.ai.attributes.AttributeInstance instance = entity.getAttribute(attribute);
                if (instance != null) {
                    instance.addOrUpdateTransientModifier(modifier);
                }
            });
        }
    }

    /**
     * Combien de coups du joueur pour tuer ce monstre, en moyenne sur « trials » monstres
     * neufs ; et combien de coups du monstre pour tuer le joueur (armure du joueur comprise).
     */
    private static double[] duel(ServerLevel level, FakePlayer player,
                                 java.util.function.Supplier<net.minecraft.world.entity.Mob> make, int trials) {
        double hits = 0;
        double back = 0;
        double mobHealth = 0;
        double mobArmour = 0;
        float strike = (float) player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        for (int t = 0; t < trials; t++) {
            net.minecraft.world.entity.Mob mob = make.get();
            mob.moveTo(player.position());                     // sans place, son butin tombait a l'origine du monde, et s'y entassait
            equipNow(mob);
            mob.setHealth(mob.getMaxHealth());
            mobHealth += mob.getMaxHealth();
            mobArmour += mob.getArmorValue();
            int n = 0;
            while (mob.getHealth() > 0.0F && n < 200) {
                mob.invulnerableTime = 0;
                mob.hurt(level.damageSources().playerAttack(player), strike);
                n++;
            }
            hits += n;
            float bite = (float) mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
            float taken = net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb(player, bite,
                    level.damageSources().mobAttack(mob), player.getArmorValue(),
                    (float) player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS));
            back += Math.ceil(player.getMaxHealth() / Math.max(0.01F, taken));
            mob.discard();
        }
        return new double[]{hits / trials, back / trials, mobHealth / trials, mobArmour / trials};
    }

    private static void scaling(ServerLevel level, BlockPos spawn) {
        line("--- les monstres alignes sur les joueurs : reference, bornes, boss, Breche, coups pour tuer");
        BlockPos feet = spawn.above(2);
        net.minecraft.world.item.Item[] diamond = {net.minecraft.world.item.Items.DIAMOND_HELMET,
                net.minecraft.world.item.Items.DIAMOND_CHESTPLATE, net.minecraft.world.item.Items.DIAMOND_LEGGINGS,
                net.minecraft.world.item.Items.DIAMOND_BOOTS};
        net.minecraft.world.item.Item[] iron = {net.minecraft.world.item.Items.IRON_HELMET,
                net.minecraft.world.item.Items.IRON_CHESTPLATE, net.minecraft.world.item.Items.IRON_LEGGINGS,
                net.minecraft.world.item.Items.IRON_BOOTS};
        net.minecraft.world.item.Item sword = com.emerald.item.ModItems.EMERALD_SWORD.get();

        // 1. le groupe : le milieu entre le plus faible et le plus fort
        FakePlayer weak = armed(level, "faible", feet, sword, 3, 2, iron, 3, 2, 2, 30, new int[]{8, 4, 8, 8});
        FakePlayer strong = armed(level, "fort", feet, sword, 7, 6, diamond, 7, 6, 6, 70, new int[]{25, 15, 25, 25});
        MobScaling.Reference group = MobScaling.of(List.of(weak, strong));
        check("a deux joueurs, la reference est le milieu : arme +5 rang 4, armure +5 rang 4, runes 4, niveau 50",
                group.weaponUpgrade() == 5 && group.weaponRarity() == 4 && group.armourUpgrade() == 5
                        && group.armourRarity() == 4 && group.runeRank() == 4 && group.heroLevel() == 50,
                String.format(Locale.ROOT, "arme +%.1f rang %.1f, armure +%.1f rang %.1f, runes %.1f, niveau %.1f, armure %.1f pts",
                        group.weaponUpgrade(), group.weaponRarity(), group.armourUpgrade(), group.armourRarity(),
                        group.runeRank(), group.heroLevel(), group.armourPoints()));

        // 2. les bornes : un joueur en +3, rang 2, runes 2, niveau 40
        MobScaling.Reference ref = MobScaling.of(weak);
        ref = ref.with(3, 2, 3, 2, 2, 40);
        int outOfBounds = 0;
        int levelLow = 999;
        int levelHigh = 0;
        int stronger = 0;
        int offensive = 0;
        for (int i = 0; i < 300; i++) {
            net.minecraft.world.entity.monster.Zombie z = EntityType.ZOMBIE.create(level);
            if (z == null) {
                continue;
            }
            MobScaling.scale(z, ref, level.random);
            for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                net.minecraft.world.item.ItemStack stack = z.getItemBySlot(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                boolean bad = com.emerald.item.Upgrade.of(stack) > 3
                        || com.emerald.item.GearRarity.of(stack).rank() > 2;
                for (com.emerald.rune.RuneMark mark : com.emerald.rune.Runes.on(stack)) {
                    bad |= mark.rank() < 1 || mark.rank() > 2;
                }
                if (bad) {
                    outOfBounds++;
                }
            }
            int lv = MobScaling.level(z);
            levelLow = Math.min(levelLow, lv);
            levelHigh = Math.max(levelHigh, lv);
            int atk = MobScaling.path(z, com.emerald.hero.HeroStat.ATTAQUE);
            int vit = MobScaling.path(z, com.emerald.hero.HeroStat.VITALITE);
            if (vit > atk + 3) {
                stronger++;
            } else if (atk > vit + 3) {
                offensive++;
            }
            z.discard();
        }
        check("300 zombies sous un joueur +3, rang 2, runes 2, niveau 40 : rien au-dessus, niveau 34 a 40, des costauds et des offensifs",
                outOfBounds == 0 && levelLow >= 34 && levelHigh <= 40 && stronger > 20 && offensive > 20,
                "hors bornes " + outOfBounds + ", niveaux " + levelLow + "-" + levelHigh + ", costauds " + stronger
                        + ", offensifs " + offensive);

        // 3. le boss final
        net.minecraft.world.entity.monster.Zombie boss = EntityType.ZOMBIE.create(level);
        if (boss != null) {
            boss.addTag(Finale.TAG_BOSS);
            MobScaling.scaleNow(boss, level.random);
            boolean noHelmet = boss.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty();
            boolean gear = true;
            StringBuilder seen = new StringBuilder();
            for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[]{
                    net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.entity.EquipmentSlot.CHEST,
                    net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
                net.minecraft.world.item.ItemStack stack = boss.getItemBySlot(slot);
                int up = com.emerald.item.Upgrade.of(stack);
                int rank = com.emerald.item.GearRarity.of(stack).rank();
                int rune = com.emerald.rune.Runes.on(stack).isEmpty() ? 0 : com.emerald.rune.Runes.on(stack).get(0).rank();
                gear &= up >= 8 && up <= 10 && rank == 8 && rune == 8;
                seen.append(slot.getName()).append(" +").append(up).append(" r").append(rank).append(" rune").append(rune).append(" ; ");
            }
            int[] p = {MobScaling.path(boss, com.emerald.hero.HeroStat.ATTAQUE),
                    MobScaling.path(boss, com.emerald.hero.HeroStat.ELEMENT),
                    MobScaling.path(boss, com.emerald.hero.HeroStat.DEFENSE),
                    MobScaling.path(boss, com.emerald.hero.HeroStat.VITALITE)};
            int spread = java.util.Arrays.stream(p).max().getAsInt() - java.util.Arrays.stream(p).min().getAsInt();
            check("le boss final : sans casque, arme et armure +8 a +10, rarete 8, runes 8, niveau 99 a parts egales",
                    noHelmet && gear && MobScaling.level(boss) == 99 && spread <= 1,
                    seen + "niveau " + MobScaling.level(boss) + ", voies " + java.util.Arrays.toString(p));
            boss.discard();
        }

        // 4. un boss d'un autre mod (le Wither porte le tag commun des boss) : le niveau seul
        net.minecraft.world.entity.Mob wither = EntityType.WITHER.create(level);
        if (wither != null) {
            MobScaling.scale(wither, ref, level.random);   // ce que scaleNow ferait, sans la reference du serveur
            wither.getTags().remove(MobScaling.TAG);
            wither.getPersistentData().remove("EmeraldHero");
            for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                wither.setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
            }
            MobScaling.scaleLevelOnly(wither, ref, level.random);
            boolean bare = true;
            for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                bare &= wither.getItemBySlot(slot).isEmpty();
            }
            check("un boss d'un autre mod (le Wither) est reconnu boss et ne recoit que le niveau",
                    MobScaling.isBoss(wither) && bare && MobScaling.level(wither) >= 34,
                    "boss " + MobScaling.isBoss(wither) + ", nu " + bare + ", niveau " + MobScaling.level(wither));
            wither.discard();
        }

        // 5. la Breche : le sceptre (sans critique) de rang 4, contre un boss et contre un zombie
        FakePlayer mage = armed(level, "breche", feet, com.emerald.item.ModItems.ARCENCIUM_SCEPTER.get(),
                0, 4, null, 0, 0, 0, 1, new int[]{0, 0, 0, 0});
        double expected = com.emerald.item.Breach.chance(mage.getMainHandItem());
        int[] procs = new int[2];
        for (int who = 0; who < 2; who++) {
            net.minecraft.world.entity.monster.Zombie target = EntityType.ZOMBIE.create(level);
            if (target == null) {
                continue;
            }
            if (who == 0) {
                target.addTag(Finale.TAG_BOSS);
                MobGear.dressFinalBoss(target, level.random);
            } else {
                target.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE));
            }
            equipNow(target);
            // des points de vie par MODIFICATEUR : une base d'un million ferait du zombie un boss
            var health = target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            health.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("emeraldweapons", "banc_pv"),
                    1000000.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
            float strike = (float) mage.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) + 6.0F;
            int before = com.emerald.item.Breach.procs;
            for (int i = 0; i < 600; i++) {
                target.setHealth(target.getMaxHealth());
                target.invulnerableTime = 0;
                target.hurt(level.damageSources().playerAttack(mage), strike);
            }
            procs[who] = com.emerald.item.Breach.procs - before;
            target.discard();
        }
        double rate = procs[0] / 6.0;
        check("la Breche : " + String.format(Locale.ROOT, "%.1f", expected) + " % au rang 4 contre le boss, jamais contre un monstre ordinaire",
                Math.abs(rate - expected) < 5.0 && procs[1] == 0,
                String.format(Locale.ROOT, "boss : %.1f %% des coups, zombie : %d coups sur 600", rate, procs[1]));

        // 6. les coups pour tuer, avant et apres, contre un joueur en +7 (epee rang 4, diamant +7 rang 4, runes 2, niveau 40)
        FakePlayer hero = armed(level, "plus7", feet, sword, 7, 4, diamond, 7, 4, 2, 40, new int[]{12, 6, 12, 12});
        MobScaling.Reference mirror = MobScaling.of(hero);
        double stage = 0.4;                             // vers la 35e minute
        double[] zombieBefore = duel(level, hero, () -> {
            net.minecraft.world.entity.monster.Zombie z = EntityType.ZOMBIE.create(level);
            MobGear.equipByStage(z, stage, level.random);
            return z;
        }, 40);
        double[] zombieAfter = duel(level, hero, () -> {
            net.minecraft.world.entity.monster.Zombie z = EntityType.ZOMBIE.create(level);
            MobScaling.scale(z, mirror, level.random);
            return z;
        }, 40);
        double[] vindBefore = duel(level, hero, () -> {
            net.minecraft.world.entity.monster.Vindicator v = EntityType.VINDICATOR.create(level);
            MobGear.equipByStage(v, stage, level.random);
            return v;
        }, 40);
        double[] vindAfter = duel(level, hero, () -> {
            net.minecraft.world.entity.monster.Vindicator v = EntityType.VINDICATOR.create(level);
            MobScaling.scale(v, mirror, level.random);
            return v;
        }, 40);
        line(String.format(Locale.ROOT, "joueur en +7 : %.1f degats par coup, %.1f PV, %.1f d'armure ; reference : arme +%.0f r%.0f, armure +%.1f r%.1f, runes %.0f, niveau %.0f, armure %.1f pts",
                hero.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE), hero.getMaxHealth(),
                (double) hero.getArmorValue(), mirror.weaponUpgrade(), mirror.weaponRarity(), mirror.armourUpgrade(),
                mirror.armourRarity(), mirror.runeRank(), mirror.heroLevel(), mirror.armourPoints()));
        line(String.format(Locale.ROOT, "zombie      avant : %.1f coups pour le tuer (%.0f PV, %.1f armure), %.1f coups pour vous tuer", zombieBefore[0], zombieBefore[2], zombieBefore[3], zombieBefore[1]));
        line(String.format(Locale.ROOT, "zombie      apres : %.1f coups pour le tuer (%.0f PV, %.1f armure), %.1f coups pour vous tuer", zombieAfter[0], zombieAfter[2], zombieAfter[3], zombieAfter[1]));
        line(String.format(Locale.ROOT, "vindicateur avant : %.1f coups pour le tuer (%.0f PV, %.1f armure), %.1f coups pour vous tuer", vindBefore[0], vindBefore[2], vindBefore[3], vindBefore[1]));
        line(String.format(Locale.ROOT, "vindicateur apres : %.1f coups pour le tuer (%.0f PV, %.1f armure), %.1f coups pour vous tuer", vindAfter[0], vindAfter[2], vindAfter[3], vindAfter[1]));
        // 7. le vrai chemin : un zombie qui APPARAIT en pleine partie est habille a la tique suivante,
        //    selon les joueurs presents (ici aucun joueur reel : la reference minimale, niveau 1)
        GameState state = GameState.get(level);
        GameState.Status was = state.status();
        if (was == GameState.Status.LOBBY) {
            state.beginPrologue();
        }
        //    (EVENT et non NATURAL : dans cette plaine de neige, Variants & Ventures met une de ses creatures a la
        //    place de huit zombies naturels sur dix, et l'essai ne passait que par chance)
        net.minecraft.world.entity.Entity walker = EntityType.ZOMBIE.spawn(level, feet,
                net.minecraft.world.entity.MobSpawnType.EVENT);
        boolean tagged = false;
        boolean helmet = false;
        if (walker != null) {
            MobScaling.flushForAutotest(level);
            tagged = walker.getTags().contains(MobScaling.TAG) && MobScaling.level(
                    (net.minecraft.world.entity.LivingEntity) walker) >= 1;
            helmet = !((net.minecraft.world.entity.LivingEntity) walker)
                    .getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty();
            walker.discard();
        }
        if (was == GameState.Status.LOBBY) {
            state.returnToLobby();
        }
        check("un zombie qui apparait en pleine partie est habille a la tique suivante (marque, niveau, casque)",
                tagged && helmet, "marque et niveau " + tagged + ", casque " + helmet + ", apparu " + (walker != null));

        check("apres l'alignement, un zombie ou un vindicateur de votre niveau encaisse 3 a 5 de vos coups, et ils frappent plus fort",
                // un palier du Defi (§127) durcit les monstres : les victoires jouees plus haut l'ont fait monter
                zombieAfter[0] / state.toughness() >= 2.8 && zombieAfter[0] / state.toughness() <= 5.0
                        && vindAfter[0] / state.toughness() >= 2.8 && vindAfter[0] / state.toughness() <= 5.5
                        && zombieAfter[1] <= zombieBefore[1],
                String.format(Locale.ROOT, "zombie %.1f -> %.1f, vindicateur %.1f -> %.1f, palier x%.2f", zombieBefore[0],
                        zombieAfter[0], vindBefore[0], vindAfter[0], state.toughness()));
    }

    // ================================================================ 2. les coffres

    private static void loot(MinecraftServer server, ServerLevel level, BlockPos at) {
        line("--- les coffres des sanctuaires suivent l'avancee");
        LootTable table = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "chests/sanctuary")));
        LootTable old = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,
                ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "chests/sanctuary_tier3")));
        int chests = 400;
        Map<String, Double> first = roll(level, at, table, 0, chests);
        Map<String, Double> second = roll(level, at, table, 1, chests);
        Map<String, Double> third = roll(level, at, table, 2, chests);
        Map<String, Double> oldFirst = roll(level, at, old, 0, chests);
        line("par coffre, en moyenne : 1er " + brief(first) + " ; 2e " + brief(second) + " ; 3e " + brief(third));
        check("le premier sanctuaire visite (aucun pris) : peu de fer, d'or, de diamant et d'Eclats ; ni netherite ni Arcencium",
                get(first, "minecraft:iron_ingot") < 1.5 && get(first, "minecraft:gold_ingot") < 0.6
                        && get(first, "minecraft:diamond") < 0.15 && get(first, "emeraldweapons:fate_shard") < 2.6
                        && get(first, "minecraft:iron_block") == 0.0 && get(first, "minecraft:netherite_ingot") == 0.0
                        && get(first, "emeraldweapons:arcencium_ingot") == 0.0,
                brief(first));
        check("le deuxieme (un pris) : l'ancien palier 2, le diamant pour de bon",
                get(second, "minecraft:diamond") > 2.0 && get(second, "emeraldweapons:fate_shard") > 5.0
                        && get(second, "minecraft:netherite_ingot") == 0.0,
                brief(second));
        check("le troisieme (deux pris) : le plus riche, netherite et Arcencium",
                get(third, "minecraft:netherite_ingot") > 0.5 && get(third, "emeraldweapons:arcencium_ingot") > 1.0
                        && get(third, "minecraft:diamond") > get(first, "minecraft:diamond"),
                brief(third));
        check("un coffre deja pose avec l'ancienne table du palier 3 suit l'avancee lui aussi (le premier : modeste)",
                get(oldFirst, "emeraldweapons:fate_shard") < 2.6 && get(oldFirst, "minecraft:netherite_ingot") == 0.0,
                brief(oldFirst));
    }

    private static Map<String, Double> roll(ServerLevel level, BlockPos at, LootTable table, int progress, int chests) {
        SanctuariesTakenCondition.forcedProgress = progress;
        Map<String, Double> sum = new HashMap<>();
        try {
            for (int i = 0; i < chests; i++) {
                LootParams params = new LootParams.Builder(level)
                        .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(at))
                        .create(LootContextParamSets.CHEST);
                for (ItemStack stack : table.getRandomItems(params)) {
                    sum.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), (double) stack.getCount(), Double::sum);
                }
            }
        } finally {
            SanctuariesTakenCondition.forcedProgress = null;
        }
        sum.replaceAll((k, v) -> v / chests);
        return sum;
    }

    private static double get(Map<String, Double> map, String id) {
        return map.getOrDefault(id, 0.0);
    }

    private static String brief(Map<String, Double> m) {
        return String.format(Locale.ROOT, "fer %.2f, bloc de fer %.2f, or %.2f, diamant %.2f, netherite %.2f,"
                        + " Arcencium %.2f, Eclats %.2f",
                get(m, "minecraft:iron_ingot"), get(m, "minecraft:iron_block"), get(m, "minecraft:gold_ingot"),
                get(m, "minecraft:diamond"), get(m, "minecraft:netherite_ingot"),
                get(m, "emeraldweapons:arcencium_ingot"), get(m, "emeraldweapons:fate_shard"));
    }

    // ================================================================ 3. les ailes +20

    private static void wings(ServerLevel level, BlockPos spawn) {
        line("--- les ailes +20 : le vol d'elytre");
        BlockPos ground = surface(level, spawn.getX() + 6, spawn.getZ() + 6);
        FakePlayer fake = fake(level, "ailes", ground.above(12));
        try {
            fake.setOnGround(false);
            Specialization.set(fake, 19, null);
            WingsFlight.start(fake);
            boolean refused = !fake.isFallFlying() && !WingsFlight.flying(fake);
            Specialization.set(fake, Specialization.MAX, null);
            WingsFlight.start(fake);
            boolean opened = fake.isFallFlying() && WingsFlight.flying(fake);
            fake.stopFallFlying();                      // ce que fait le jeu a chaque tique, sans elytre
            WingsFlight.onPlayerTick(new PlayerTickEvent.Post(fake));
            boolean held = fake.isFallFlying();
            fake.setOnGround(true);
            fake.stopFallFlying();
            WingsFlight.onPlayerTick(new PlayerTickEvent.Post(fake));
            boolean landed = !fake.isFallFlying() && !WingsFlight.flying(fake);
            check("a +19 : refuse ; a +20 : le vol s'ouvre, tient apres la coupure du jeu, et se pose au sol",
                    refused && opened && held && landed,
                    "refuse " + refused + ", ouvert " + opened + ", tenu " + held + ", pose " + landed);
        } finally {
            Specialization.set(fake, 0, null);
        }
    }

    // ================================================================ 4. le bouclier

    private static void shield(ServerLevel level, BlockPos spawn) {
        line("--- le bouclier d'Arcencium");
        BlockPos at = surface(level, spawn.getX() - 6, spawn.getZ() - 6);
        Zombie blocker = zombie(level, at, 0.0F);
        Zombie wooden = zombie(level, at.east(3), 0.0F);
        Zombie attacker = zombie(level, at.south(2), 180.0F);
        if (blocker == null || wooden == null || attacker == null) {
            check("creatures d'essai posees", false, "zombie impossible");
            return;
        }
        blocker.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.ARCENCIUM_SHIELD.get()));
        wooden.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        blocker.startUsingItem(InteractionHand.OFF_HAND);
        wooden.startUsingItem(InteractionHand.OFF_HAND);
        check("leve a l'instant : le bouclier d'Arcencium pare deja, celui du jeu pas encore",
                blocker.isBlocking() && !wooden.isBlocking(),
                "Arcencium " + blocker.isBlocking() + ", bois " + wooden.isBlocking());
        ItemStack shield = blocker.getItemInHand(InteractionHand.OFF_HAND);
        check("deux fois plus solide que le bouclier du jeu, repare a l'Arcencium",
                shield.getMaxDamage() == ArcenciumShieldItem.DURABILITY && shield.getMaxDamage() == 2 * new ItemStack(Items.SHIELD).getMaxDamage()
                        && shield.getItem().isValidRepairItem(shield, new ItemStack(ModItems.ARCENCIUM_INGOT.get())),
                "durabilite " + shield.getMaxDamage());
        float before = attacker.getHealth();
        float blockerBefore = blocker.getHealth();
        blocker.hurt(blocker.damageSources().mobAttack(attacker), 4.0F);
        float afterFirst = attacker.getHealth();
        blocker.hurt(blocker.damageSources().mobAttack(attacker), 4.0F);
        float afterSecond = attacker.getHealth();
        check("un coup pare : l'assaillant perd de la vie (riposte), le porteur rien ; un second coup dans la seconde : pas de riposte",
                afterFirst < before && blocker.getHealth() == blockerBefore && afterSecond == afterFirst,
                String.format(Locale.ROOT, "assaillant %.1f -> %.1f -> %.1f, porteur %.1f -> %.1f",
                        before, afterFirst, afterSecond, blockerBefore, blocker.getHealth()));
    }

    // ============================================================ 13. les plumes d'ailes

    /** Cahier §96 : la plume d'apparence est une recompense, au hasard parmi celles qui manquent. */
    private static void skins(ServerLevel level, BlockPos spawn) {
        line("--- les plumes d'ailes : une recompense, plus un butin (cahier §96)");
        FakePlayer fake = fake(level, "plumes", surface(level, spawn.getX() + 9, spawn.getZ() - 9));
        com.emerald.specialization.SpecializationStore.Entry entry =
                com.emerald.specialization.SpecializationStore.get(fake.getUUID());
        entry.unlocked.clear();
        try {
            java.util.Set<WingSkin> drawn = java.util.EnumSet.noneOf(WingSkin.class);
            for (int i = 0; i < 400; i++) {
                drawn.add(SkinFeatherItem.pickReward(fake, level.random));
            }
            boolean fair = !drawn.contains(WingSkin.PRISMATIQUES) && drawn.size() == WingSkin.values().length - 1;
            // toutes debloquees sauf le Rubis : c'est lui qui vient
            for (WingSkin skin : WingSkin.values()) {
                if (skin != WingSkin.RUBIS) {
                    entry.unlocked.add(skin.id());
                }
            }
            boolean missingFirst = true;
            for (int i = 0; i < 50; i++) {
                missingFirst &= SkinFeatherItem.pickReward(fake, level.random) == WingSkin.RUBIS;
            }
            SkinFeatherItem.reward(fake, WingSkin.RUBIS, "game.emeraldweapons.wingskin.won");
            int feathers = 0;
            for (ItemStack stack : fake.getInventory().items) {
                if (stack.is(ModItems.SKIN_FEATHER.get()) && SkinFeatherItem.skinOf(stack) == WingSkin.RUBIS) {
                    feathers += stack.getCount();
                }
            }
            check("au hasard parmi les dix apparences, jamais le Prismatique ; d'abord celles qu'on n'a pas ;"
                            + " la plume arrive dans le sac",
                    fair && missingFirst && feathers == 1,
                    "tirees " + drawn.size() + ", la manquante d'abord " + missingFirst + ", plumes " + feathers);
            check("a la prise d'un sanctuaire : trois chances sur cent pour chacun",
                    SkinFeatherItem.SANCTUARY_CHANCE == 0.03F, String.valueOf(SkinFeatherItem.SANCTUARY_CHANCE));
        } finally {
            entry.unlocked.clear();
        }
    }

    // ============================================================ 14. l'usure sans casse

    /** Cahier §96 : un equipement ne se casse plus ; use au bout, il n'a plus que le dixieme de sa force. */
    private static void wear(ServerLevel level, BlockPos spawn) {
        line("--- l'usure sans casse (cahier §96)");
        BlockPos at = surface(level, spawn.getX() - 9, spawn.getZ() + 9);
        FakePlayer fake = fake(level, "usure", at);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        ItemStack chest = new ItemStack(ModItems.ARCENCIUM_CHESTPLATE.get());
        ItemStack shield = new ItemStack(Items.SHIELD);
        ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
        for (ItemStack stack : List.of(sword, chest, shield, pick)) {
            stack.hurtAndBreak(100000, level, fake, item -> {
            });
        }
        boolean kept = !sword.isEmpty() && !chest.isEmpty() && !shield.isEmpty()
                && GearWear.worn(sword) && GearWear.worn(chest) && GearWear.worn(shield)
                && sword.getDamageValue() == sword.getMaxDamage() - 1;
        check("une epee du jeu, un plastron d'Arcencium, un bouclier : uses au bout, jamais casses ;"
                        + " une pioche se casse encore",
                kept && pick.isEmpty(),
                "epee " + sword.getDamageValue() + "/" + sword.getMaxDamage() + ", plastron " + chest.getDamageValue()
                        + "/" + chest.getMaxDamage() + ", bouclier " + shield.getDamageValue() + "/"
                        + shield.getMaxDamage() + ", pioche " + (pick.isEmpty() ? "cassee" : "entiere"));
        double fresh = armor(new ItemStack(ModItems.ARCENCIUM_CHESTPLATE.get()));
        double worn = armor(chest);
        check("un plastron use ne compte plus que le dixieme de son armure",
                fresh > 0.0 && Math.abs(worn - fresh * GearWear.WORN) < 1.0e-6,
                String.format(Locale.ROOT, "neuf %.2f, use %.2f", fresh, worn));

        Zombie target = zombie(level, at.north(3), 0.0F);
        Zombie blocker = zombie(level, at.east(3), 0.0F);
        Zombie attacker = zombie(level, at.east(3).south(2), 180.0F);
        if (target == null || blocker == null || attacker == null) {
            check("creatures d'essai posees", false, "zombie impossible");
            return;
        }
        fake.setItemInHand(InteractionHand.MAIN_HAND, sword);
        float before = target.getHealth();
        target.hurt(level.damageSources().playerAttack(fake), 10.0F);
        float wornHit = before - target.getHealth();
        target.invulnerableTime = 0;
        sword.setDamageValue(0);                           // reparee
        before = target.getHealth();
        target.hurt(level.damageSources().playerAttack(fake), 10.0F);
        float freshHit = before - target.getHealth();
        float ratio = freshHit > 0.0F ? wornHit / freshHit : 1.0F;
        check("une epee usee ne fait plus que le dixieme de ses degats ; reparee, tout revient",
                !GearWear.worn(sword) && ratio > 0.08F && ratio < 0.12F && freshHit > 8.0F,
                String.format(Locale.ROOT, "usee %.2f, reparee %.2f (rapport %.3f)", wornHit, freshHit, ratio));

        ItemStack wornShield = new ItemStack(ModItems.ARCENCIUM_SHIELD.get());
        wornShield.setDamageValue(wornShield.getMaxDamage() - 1);
        blocker.setItemInHand(InteractionHand.OFF_HAND, wornShield);
        blocker.startUsingItem(InteractionHand.OFF_HAND);
        float blockerBefore = blocker.getHealth();
        float attackerBefore = attacker.getHealth();
        blocker.hurt(blocker.damageSources().mobAttack(attacker), 4.0F);
        float took = blockerBefore - blocker.getHealth();
        check("un bouclier d'Arcencium use n'arrete plus que le dixieme d'un coup, et ne riposte plus ;"
                        + " il ne se casse pas",
                blocker.isBlocking() && took > 3.0F && attacker.getHealth() == attackerBefore
                        && !blocker.getItemInHand(InteractionHand.OFF_HAND).isEmpty(),
                String.format(Locale.ROOT, "leve %s, recu %.2f sur 4, assaillant %.1f -> %.1f", blocker.isBlocking(),
                        took, attackerBefore, attacker.getHealth()));
    }

    /** L'armure d'une piece de poitrine, telle que le jeu la compte (evenements des modificateurs compris). */
    private static double armor(ItemStack stack) {
        double[] total = {0.0};
        stack.forEachModifier(net.minecraft.world.entity.EquipmentSlot.CHEST, (attribute, modifier) -> {
            if (attribute.value() == net.minecraft.world.entity.ai.attributes.Attributes.ARMOR.value()) {
                total[0] += modifier.amount();
            }
        });
        return total[0];
    }

    // ================================================================ 15. ce qu'on garde, et le pari

    /** Le kit ne s'offre qu'une fois (cahier §127) ; le pari prend, rend et tire juste (cahier §128). */
    private static void keepAndWager(ServerLevel level, BlockPos spawn) {
        line("--- le Defi garde tout ; le pari des ailes");
        BlockPos at = surface(level, spawn.getX() + 30, spawn.getZ() + 30);
        FakePlayer player = fake(level, "garde", at);
        com.emerald.haven.journey.HavenProgress.temporary(player.getUUID(), 0);
        GameManager.equipStarter(player);
        boolean first = player.getInventory().contains(new ItemStack(Items.SHIELD));
        player.getInventory().clearContent();
        player.getInventory().add(new ItemStack(com.emerald.item.ModItems.ARCENCIUM_GLAIVE.get()));
        player.getInventory().add(new ItemStack(Items.DIAMOND, 40));
        GameManager.equipStarter(player);
        check("le kit une fois ; au depart suivant on garde tout, et le pain manquant est donne", first
                        && player.getInventory().countItem(Items.DIAMOND) == 40
                        && player.getInventory().countItem(com.emerald.item.ModItems.ARCENCIUM_GLAIVE.get()) == 1
                        && player.getInventory().countItem(Items.BREAD) == 16
                        && player.getInventory().countItem(Items.IRON_SWORD) == 0,
                "diamants " + player.getInventory().countItem(Items.DIAMOND) + ", pain " + player.getInventory().countItem(Items.BREAD));
        com.emerald.haven.journey.HavenProgress.dropTemporary(player.getUUID());

        var entry = com.emerald.specialization.SpecializationStore.get(player.getUUID());
        entry.level = 14;
        entry.unlocked.clear();
        entry.luck = 0;
        player.getInventory().clearContent();
        com.emerald.menu.WingWagerMenu menu = new com.emerald.menu.WingWagerMenu(77, player.getInventory());
        menu.getSlot(0).set(new ItemStack(com.emerald.item.ModItems.ARCENCIUM_INGOT.get(), 30));
        check("sous +15, le pari est refuse", !menu.clickMenuButton(player, com.emerald.menu.WingWagerMenu.BET)
                && menu.getSlot(0).getItem().getCount() == 30, "mise " + menu.getSlot(0).getItem().getCount());
        entry.level = 15;
        menu.clickMenuButton(player, com.emerald.menu.WingWagerMenu.RANDOM);
        int odds = menu.odds();
        menu.clickMenuButton(player, com.emerald.menu.WingWagerMenu.BET);
        // 75 points a quatre le lingot : dix-neuf lingots, le reste rendu a la fermeture
        menu.removed(player);
        check("la mise s'arrete au plafond, le surplus revient", odds == 75
                        && player.getInventory().countItem(com.emerald.item.ModItems.ARCENCIUM_INGOT.get()) == 11,
                "chances " + odds + ", rendus " + player.getInventory().countItem(com.emerald.item.ModItems.ARCENCIUM_INGOT.get()));
        int won = 0;
        boolean fair = true;
        for (int i = 0; i < 400; i++) {
            entry.unlocked.clear();
            entry.luck = 0;
            menu = new com.emerald.menu.WingWagerMenu(78, player.getInventory());
            menu.getSlot(0).set(new ItemStack(com.emerald.item.ModItems.ARCENCIUM_INGOT.get(), 10));
            menu.clickMenuButton(player, com.emerald.menu.WingWagerMenu.BET);
            boolean win = entry.luck == 0;
            menu.removed(player);
            won += win ? 1 : 0;
            fair &= win ? entry.unlocked.size() == 1 && entry.unlocked.contains(entry.skin) : entry.unlocked.isEmpty() && entry.luck == 10;
        }
        check("quarante points : environ 40 % de reussite, une apparence gagnee et portee, sinon dix de chance en reserve",
                fair && won > 120 && won < 200, won + " gagnes sur 400");
        entry.level = 0;
        entry.unlocked.clear();
        entry.luck = 0;
    }

    // ================================================================ 16. les contrats

    /** Les contrats facultatifs (cahier §131) : chacun avance par le vrai evenement du jeu, paie une fois, et se sauve. */
    private static void contracts(ServerLevel level, BlockPos spawn) {
        line("--- les contrats");
        GameState state = GameState.get(level);
        net.minecraft.nbt.CompoundTag kept = state.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        BlockPos at = surface(level, spawn.getX() + 30, spawn.getZ() + 30);
        FakePlayer player = fake(level, "contrat", at);
        List<net.minecraft.server.level.ServerPlayer> team = List.of(player);
        state.begin(level);
        Contracts.advance(level, state, team);
        Contracts.advance(level, state, team);
        boolean early = Contracts.current(state) == null;
        // SANS CONTRAT EN COURS, le jeu continue : un monstre meurt, un bloc tombe de lui-meme, la forge reussit
        String broken = "";
        try {
            net.minecraft.world.entity.LivingEntity victim = EntityType.ZOMBIE.spawn(level, at.above(), MobSpawnType.COMMAND);
            victim.hurt(level.damageSources().playerAttack(player), 1000.0F);
            level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(at.above(), Blocks.TORCH.defaultBlockState());
            level.destroyBlock(at, true);
            level.destroyBlock(at.above(), true);
            Contracts.forged(level);
        } catch (RuntimeException e) {
            broken = e.toString();
            LOGGER.error("sans contrat en cours", e);
        }
        check("sans contrat en cours, tuer un monstre, casser un bloc et forger ne ferment pas le jeu", broken.isEmpty()
                && Contracts.current(state) == null, broken);
        state.skip(Contracts.FIRST + 20);
        Contracts.advance(level, state, team);
        check("aucun contrat au depart, un au bout de cinq minutes", early && Contracts.current(state) != null, "" + Contracts.current(state));
        state.skip(Contracts.LIFE);
        Contracts.advance(level, state, team);
        check("un contrat ignore s'en va sans rien couter", Contracts.current(state) == null && Contracts.done(state) == 0, "");

        // la chasse, par de vraies morts : huit coups de grace, aucun compte de trop
        Contracts.offer(level, state, Contracts.Kind.CHASSE, team);
        fell(level, player, at, 2.0, Contracts.Kind.CHASSE.goal(0) - 1);
        int almost = Contracts.count(state);
        net.minecraft.nbt.CompoundTag saved = state.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        GameState reread = GameState.load(saved, level.registryAccess());
        fell(level, player, at, 2.0, 1);
        check("la chasse compte chaque monstre et se remplit au dernier", almost == Contracts.Kind.CHASSE.goal(0) - 1
                && Contracts.done(state) == 1 && Contracts.current(state) == null, almost + " puis rempli " + Contracts.done(state));
        check("une partie reprise retrouve son contrat", Contracts.current(reread) == Contracts.Kind.CHASSE && Contracts.count(reread) == almost,
                Contracts.current(reread) + " " + Contracts.count(reread));
        Contracts.offer(level, state, Contracts.Kind.LOIN, team);
        fell(level, player, at, 3.0, 2);
        int near = Contracts.count(state);
        fell(level, player, at, 14.0, 2);
        check("de loin : a trois blocs rien, a quatorze oui", near == 0 && Contracts.count(state) == 2, near + " puis " + Contracts.count(state));
        Contracts.offer(level, state, Contracts.Kind.SERIE, team);
        fell(level, player, at, 2.0, 3);
        int run = Contracts.count(state);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(
                player, level.damageSources().generic()));
        check("la serie repart de zero a une mort, le contrat reste", run == 3 && Contracts.count(state) == 0
                && Contracts.current(state) == Contracts.Kind.SERIE, run + " puis " + Contracts.count(state));

        // le filon : le brut compte ; le bloc pris au Toucher de soie, qu'on reposerait sans fin, non
        Contracts.offer(level, state, Contracts.Kind.FILON, team);
        BlockPos ore = at.above(3);
        int[] seen = new int[2];
        for (int i = 0; i < 2; i++) {
            ItemStack pick = new ItemStack(Items.DIAMOND_PICKAXE);
            if (i == 0) {
                pick.enchant(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                        .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH), 1);
            }
            level.setBlockAndUpdate(ore, com.emerald.block.ModBlocks.ARCENCIUM_ORE.get().defaultBlockState());
            net.minecraft.world.level.block.Block.dropResources(level.getBlockState(ore), level, ore, null, player, pick);
            level.removeBlock(ore, false);
            seen[i] = Contracts.count(state);
        }
        check("le filon veut le brut : Toucher de soie non, pioche oui", seen[0] == 0 && seen[1] == 1, seen[0] + " puis " + seen[1]);
        Contracts.offer(level, state, Contracts.Kind.FORGE, team);
        int before = Contracts.done(state);
        Contracts.forged(level);
        check("une reussite a la Forge remplit le sien", Contracts.done(state) == before + 1, "");
        Contracts.offer(level, state, Contracts.Kind.ECLAIREUR, team);
        BlockPos to = BlockPos.of(state.contract().getLong("Target"));
        double far = Math.hypot(to.getX() - player.getX(), to.getZ() - player.getZ());
        Contracts.advance(level, state, team);
        boolean waits = Contracts.current(state) == Contracts.Kind.ECLAIREUR;
        player.setPos(to.getX() + 5, to.getY(), to.getZ());
        player.getInventory().clearContent();
        Contracts.advance(level, state, team);
        net.minecraft.world.item.Item prize = Contracts.Kind.ECLAIREUR.reward(0).getItem();
        check("l'eclaireur : un point a portee, atteint, paye une fois", waits && far > 200 && far < 310
                        && Contracts.current(state) == null && player.getInventory().countItem(prize) == Contracts.Kind.ECLAIREUR.reward(0).getCount(),
                Math.round(far) + " blocs, recu " + player.getInventory().countItem(prize));
        boolean twice = false;
        for (int i = 0; i < 200; i++) {
            twice |= Contracts.draw(level.random, state, team) == Contracts.Kind.ECLAIREUR;
            twice |= Contracts.draw(level.random, state, team) == Contracts.Kind.FORGE;
        }
        check("jamais deux fois le meme, ni la Forge sans Pierre", !twice, "");
        level.getDataStorage().set(GameState.KEY, GameState.load(kept, level.registryAccess()));
        GameState.get(level).setDirty();
    }

    /** Fait tomber des zombies, de la main du joueur, a cette distance de lui. */
    private static void fell(ServerLevel level, FakePlayer player, BlockPos at, double away, int count) {
        for (int i = 0; i < count; i++) {
            var foe = new net.minecraft.world.entity.monster.Zombie(level);
            foe.moveTo(player.getX() + away, player.getY(), player.getZ());
            level.addFreshEntity(foe);
            foe.setLastHurtByPlayer(player);
            foe.hurt(level.damageSources().playerAttack(player), 10000.0F);
            if (!foe.isRemoved()) {
                foe.discard();
            }
        }
    }

    // ================================================================ 14. les tempetes

    private static void storms(ServerLevel level, BlockPos spawn) {
        line("--- les tempetes : degats, lieux epargnes, Embellie, tirage, gravite");
        BlockPos at = surface(level, spawn.getX() + 30, spawn.getZ() + 30);
        // 1. un quart de la vie, nu, en netherite, et avec quarante points de vie
        StringBuilder taken = new StringBuilder();
        boolean quarter = true;
        for (int kit = 0; kit < 3; kit++) {
            FakePlayer player = mortal(level, "tempete-" + kit, at);
            if (kit > 0) {
                player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
                player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
                player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
                MobScaling.wearNow(player);
            }
            if (kit == 2) {
                player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(40.0);
            }
            player.setHealth(player.getMaxHealth());
            float before = player.getHealth();
            com.emerald.weather.StormRules.hurt(player, level.damageSources().lightningBolt(),
                    com.emerald.weather.StormRules.DIRECT, 10.0F);
            float share = (before - player.getHealth()) / player.getMaxHealth();
            quarter &= Math.abs(share - 0.25F) < 0.01F;
            taken.append(kit == 0 ? "nu " : kit == 1 ? ", netherite " : ", netherite et 40 PV ")
                    .append(Math.round(share * 100)).append(" %");
        }
        check("un coup direct retire un quart de la vie, quelle que soit l'armure", quarter, taken.toString());
        FakePlayer weak = mortal(level, "tempete-faible", at);
        weak.setHealth(2.0F);
        com.emerald.weather.StormRules.hurt(weak, level.damageSources().lightningBolt(),
                com.emerald.weather.StormRules.DIRECT, 10.0F);
        check("a un coeur de la mort, la foudre laisse un demi-coeur", weak.isAlive() && weak.getHealth() == 1.0F,
                "reste " + weak.getHealth());
        // hors tempete, rien ne change : la regle ne vaut que pour nos coups
        FakePlayer plain = mortal(level, "tempete-hors", at);
        plain.hurt(level.damageSources().generic(), 7.0F);
        check("un coup ordinaire garde sa valeur", Math.abs(plain.getHealth() - 13.0F) < 0.01F, "reste " + plain.getHealth());

        // 2. le cratere : il creuse la terre, pas ce qui est bati
        BlockPos hole = surface(level, spawn.getX() - 40, spawn.getZ() + 34);
        for (BlockPos pos : BlockPos.betweenClosed(hole.offset(-8, -7, -8), hole.offset(8, -1, 8))) {
            level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 2);
        }
        for (BlockPos pos : BlockPos.betweenClosed(hole.offset(-8, 0, -8), hole.offset(8, 6, 8))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        BlockPos chest = hole.offset(1, -1, 0);
        BlockPos plank = hole.offset(-1, -1, 1);
        BlockPos glass = hole.offset(0, -1, -2);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
        level.setBlock(plank, Blocks.OAK_PLANKS.defaultBlockState(), 3);
        level.setBlock(glass, Blocks.GLASS.defaultBlockState(), 3);
        int dirt = count(level, hole, Blocks.DIRT);
        com.emerald.weather.WeatherEffects.meteorImpact(level, hole);
        int dug = dirt - count(level, hole, Blocks.DIRT);
        check("un meteore creuse la terre mais laisse coffre, planches et vitre",
                dug >= 60 && level.getBlockState(chest).is(Blocks.CHEST) && level.getBlockState(plank).is(Blocks.OAK_PLANKS)
                        && level.getBlockState(glass).is(Blocks.GLASS), dug + " blocs de terre partis ou brules");
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(hole).inflate(12)).forEach(Entity::discard);
        GameState state = GameState.get(level);
        BlockPos village = state.village();
        if (!village.equals(BlockPos.ZERO)) {
            FakePlayer inside = fake(level, "tempete-village", village);
            int bad = 0;
            for (int i = 0; i < 60; i++) {
                BlockPos spot = com.emerald.weather.StormRules.spot(level, inside, 6.0, 34.0);
                bad += spot != null && Math.hypot(spot.getX() - village.getX(), spot.getZ() - village.getZ()) < 47.0 ? 1 : 0;
            }
            check("depuis le coeur du village, aucune frappe n'y tombe (60 tirages)", bad == 0, bad + " dans le village");
        } else {
            line("pas de village dans ce monde : garde du village non essayee");
        }

        // 3. l'Embellie
        com.emerald.weather.WeatherManager.force(level, com.emerald.weather.Weather.EMBELLIE, 1200);
        Zombie storm = zombie(level, at, 0.0F);
        Zombie guard = zombie(level, at.east(2), 0.0F);
        storm.addTag(com.emerald.weather.WeatherEffects.TAG_STORM);
        long morning = Math.floorMod(level.getDayTime(), 24000L);
        com.emerald.weather.StormRules.calmForAutotest(level);
        check("l'Embellie : le matin se leve, le monstre de la tempete s'en va, un autre reste",
                morning < 2000 && storm.isRemoved() && !guard.isRemoved(),
                "heure " + morning + ", tempete parti " + storm.isRemoved() + ", autre reste " + !guard.isRemoved());
        com.emerald.weather.WeatherManager.stop(level);
        check("l'Embellie rend l'heure", Math.floorMod(level.getDayTime(), 24000L) != morning || level.getDayTime() > 2000,
                "heure " + Math.floorMod(level.getDayTime(), 24000L));

        // 4. le tirage : quatre mille parties
        Map<com.emerald.weather.Weather, Integer> missed = new HashMap<>();
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(115L);
        int games = 4000;
        for (int g = 0; g < games; g++) {
            Map<com.emerald.weather.Weather, Integer> seen = new HashMap<>();
            com.emerald.weather.Weather last = com.emerald.weather.Weather.CLEAR;
            // le deroule moyen d'une partie : l'ouverture, un tirage en Montee, quatre en Pression, deux en Assaut
            for (com.emerald.weather.Weather w : List.of(com.emerald.weather.Weather.AURORE, com.emerald.weather.Weather.BATTUE,
                    com.emerald.weather.Weather.HEURE_DOREE, com.emerald.weather.Weather.NUIT)) {
                seen.merge(w, 1, Integer::sum);
                last = w;
            }
            GamePhase[] draws = {GamePhase.MONTEE, GamePhase.PRESSION, GamePhase.PRESSION, GamePhase.PRESSION,
                    GamePhase.ASSAUT, GamePhase.ASSAUT};
            for (GamePhase phase : draws) {
                last = com.emerald.weather.WeatherManager.pickForAutotest(com.emerald.weather.Weather.poolFor(phase), last,
                        w -> seen.getOrDefault(w, 0), random);
                seen.merge(last, 1, Integer::sum);
            }
            for (com.emerald.weather.Weather w : com.emerald.weather.Weather.values()) {
                if (w.real() && !seen.containsKey(w)) {
                    missed.merge(w, 1, Integer::sum);
                }
            }
        }
        int worst = missed.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        check("en six tirages apres l'ouverture, chaque meteo tombe dans 85 % des parties au moins",
                worst <= games * 15 / 100, "la plus manquee : " + worst * 100 / games + " % des parties ; " + missed);

        // 5. le choc de gravite
        FakePlayer flyer = mortal(level, "gravite-air", at.above(8));
        flyer.setOnGround(false);
        float share = com.emerald.weather.GravityShock.slam(level, flyer);
        FakePlayer walker = mortal(level, "gravite-sol", at);
        walker.setOnGround(true);
        float none = com.emerald.weather.GravityShock.slam(level, walker);
        com.emerald.weather.GravityShock.hit(level, flyer, share);
        check("le choc de gravite : a huit blocs, plaque et blesse ; les pieds au sol, rien",
                share > 0.2F && share <= 0.25F && none == 0.0F && flyer.getDeltaMovement().y < -2.0
                        && Math.abs(flyer.getHealth() - 20.0F * (1.0F - share)) < 0.05F,
                "part " + share + ", au sol " + none + ", vie " + flyer.getHealth() + "/20");

        // 6. la vie des Proies
        double weakPrey = BattueHunt.preyHealth(7.0, 1, false);
        double strongPrey = BattueHunt.preyHealth(60.0, 1, false);
        double great = BattueHunt.preyHealth(60.0, 1, true);
        check("la Proie suit le joueur : 80 au debut, huit coups ensuite, la seconde quatorze",
                weakPrey == 80.0 && strongPrey == 480.0 && great == 840.0 && BattueHunt.preyHealth(60.0, 2, false) == 720.0,
                Math.round(weakPrey) + " / " + Math.round(strongPrey) + " / " + Math.round(great));
    }

    // ================================================================ 15. les failles de la Dechirure

    /** Un cobaye qui se laisse teleporter : le joueur factice du jeu ne bouge pas. */
    private static FakePlayer walker(ServerLevel level, String name, BlockPos feet) {
        FakePlayer player = new FakePlayer(level, new GameProfile(
                UUID.nameUUIDFromBytes(("autotest-partie:" + name).getBytes(StandardCharsets.UTF_8)), "[Partie]")) {
            @Override
            public boolean teleportTo(ServerLevel where, double x, double y, double z,
                                      java.util.Set<net.minecraft.world.entity.RelativeMovement> relative, float yaw, float pitch) {
                moveTo(x, y, z, yaw, pitch);
                return true;
            }
        };
        player.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0.0F, 0.0F);
        return player;
    }

    private static com.emerald.weather.Rifts.Look ripe(ServerLevel level, int id, int ticks) {
        com.emerald.weather.Rifts.Look look = null;
        for (int t = 0; t < ticks; t++) {
            com.emerald.weather.Rifts.tickForAutotest(level);
            look = com.emerald.weather.Rifts.look(id);
            if (look == null || look.open()) {
                break;
            }
        }
        return look;
    }

    private static int stacks(ServerLevel level, BlockPos chest) {
        int n = 0;
        if (level.getBlockEntity(chest) instanceof net.minecraft.world.Container box) {
            for (int i = 0; i < box.getContainerSize(); i++) {
                n += box.getItem(i).isEmpty() ? 0 : 1;
            }
        }
        return n;
    }

    private static void rifts(ServerLevel level, BlockPos spawn) {
        line("--- les failles de la Dechirure : combien, ou elles menent, le retour, le ciel");
        com.emerald.weather.Rifts.clearForAutotest();
        BlockPos here = surface(level, spawn.getX() + 46, spawn.getZ() - 40);
        for (int cx = -7; cx <= 7; cx++) {
            for (int cz = -7; cz <= 7; cz++) {
                level.getChunk((here.getX() >> 4) + cx, (here.getZ() >> 4) + cz);
            }
        }
        // 1. une tempete de cinq minutes autour d'un joueur qui ne bouge pas
        FakePlayer player = walker(level, "failles", here);
        Map<com.emerald.weather.Rifts.Kind, Integer> kinds = new java.util.EnumMap<>(com.emerald.weather.Rifts.Kind.class);
        List<com.emerald.weather.Rifts.Seen> seen = com.emerald.weather.Rifts.sproutForAutotest(level, player, 6000);
        int most = 0;
        double nearest = 1000;
        double farthest = 0;
        for (com.emerald.weather.Rifts.Seen one : seen) {
            kinds.merge(one.kind(), 1, Integer::sum);
            most = Math.max(most, one.together());
            nearest = Math.min(nearest, one.at().distanceTo(player.position()));
            farthest = Math.max(farthest, one.at().distanceTo(player.position()));
        }
        int fifth = seen.size() < 5 ? 9999 : seen.get(4).tick();
        check("les failles : la premiere en trois secondes, cinq en vingt, jamais plus de cinq a la fois",
                !seen.isEmpty() && seen.get(0).tick() <= 60 && fifth <= 400 && most == 5 && seen.size() >= 18,
                seen.size() + " en cinq minutes, la premiere a " + (seen.isEmpty() ? "?" : seen.get(0).tick()) + " tiques, la cinquieme a "
                        + fifth + ", " + most + " ensemble au plus");
        check("elles naissent entre cinq et quarante blocs", nearest >= 5.0 && farthest <= 42.0,
                "de " + Math.round(nearest) + " a " + Math.round(farthest) + " blocs");
        check("la premiere est utile, la deuxieme donne le ciel ; ensuite les trois sortes, les dangereuses les plus rares",
                seen.size() > 1 && seen.get(0).kind() == com.emerald.weather.Rifts.Kind.USEFUL && seen.get(1).kind() == com.emerald.weather.Rifts.Kind.SKY
                        && kinds.getOrDefault(com.emerald.weather.Rifts.Kind.DEN, 0) > 0
                        && kinds.getOrDefault(com.emerald.weather.Rifts.Kind.DEN, 0) <= kinds.getOrDefault(com.emerald.weather.Rifts.Kind.SKY, 0)
                        && kinds.getOrDefault(com.emerald.weather.Rifts.Kind.SKY, 0) <= kinds.getOrDefault(com.emerald.weather.Rifts.Kind.USEFUL, 0),
                kinds.toString());

        // 2. la geode : creusee, photographiee, on y arrive ; le retour ramene
        net.minecraft.world.phys.Vec3 door = net.minecraft.world.phys.Vec3.atBottomCenterOf(surface(level, here.getX() + 8, here.getZ()));
        int green = com.emerald.weather.Rifts.debugOpen(level, com.emerald.weather.Rifts.Kind.USEFUL, door, player, com.emerald.weather.Rifts.Place.GEODE);
        com.emerald.weather.Rifts.Look look = ripe(level, green, 120);
        boolean room = look != null && look.open() && look.seen() && look.room() != null && look.place() == com.emerald.weather.Rifts.Place.GEODE;
        int loot = room ? stacks(level, look.room().chest()) : 0;
        boolean stand = room && level.getBlockState(look.room().arrival()).getCollisionShape(level, look.room().arrival()).isEmpty()
                && level.getBlockState(look.room().arrival().above()).getCollisionShape(level, look.room().arrival().above()).isEmpty()
                && level.getBlockState(look.room().arrival().below()).isSolid();
        check("la verte : une salle sous le pays, son coffre, sa photo, et de quoi s'y tenir debout", room && loot >= 3 && stand,
                look == null ? "elle s'est refermee" : look.place() + " en " + (look.room() == null ? "?" : look.room().arrival().toShortString())
                        + ", " + loot + " piles au coffre, debout " + stand + ", vue " + look.seen());
        if (room) {
            com.emerald.weather.Rifts.enterForAutotest(level, player, green);
            double off = player.position().distanceTo(look.exit());
            int back = com.emerald.weather.Rifts.lastBack();
            com.emerald.weather.Rifts.Look home = ripe(level, back, 60);
            check("on y arrive, et la faille de retour s'ouvre aussitot dans le dos", off < 0.1 && home != null && home.open()
                            && home.at().distanceTo(look.exit()) < 6.0,
                    "a " + String.format(java.util.Locale.ROOT, "%.2f", off) + " bloc du lieu montre ; retour ouvert " + (home != null && home.open()));
            if (home != null) {
                com.emerald.weather.Rifts.enterForAutotest(level, player, back);
            }
            check("elle ramene devant la faille d'origine, les pieds au sol",
                    player.position().distanceTo(door) < 5.0 && level.getBlockState(player.blockPosition().below()).isSolid(),
                    "a " + Math.round(player.position().distanceTo(door)) + " blocs, sol "
                            + level.getBlockState(player.blockPosition().below()).getBlock().getDescriptionId());
        }

        // 3. le repaire : des gardes, un retour verrouille tant qu'ils vivent
        com.emerald.weather.Rifts.clearForAutotest();
        net.minecraft.world.phys.Vec3 gate = net.minecraft.world.phys.Vec3.atBottomCenterOf(surface(level, here.getX() - 9, here.getZ() + 4));
        int red = com.emerald.weather.Rifts.debugOpen(level, com.emerald.weather.Rifts.Kind.DEN, gate, player, com.emerald.weather.Rifts.Place.DEN);
        look = ripe(level, red, 120);
        boolean den = look != null && look.open() && look.room() != null && look.place() == com.emerald.weather.Rifts.Place.DEN;
        loot = den ? stacks(level, look.room().chest()) : 0;
        check("la rouge : un repaire de pierre noire, un meilleur coffre", den && loot >= 6 && com.emerald.mine.RiftRooms.dark(level, look.room().arrival()),
                look == null ? "elle s'est refermee" : look.place() + ", " + loot + " piles");
        if (den) {
            com.emerald.weather.Rifts.enterForAutotest(level, player, red);
            int back = com.emerald.weather.Rifts.lastBack();
            List<UUID> guards = new ArrayList<>(com.emerald.weather.Rifts.guardsOf(back));
            List<String> who = new ArrayList<>();
            for (UUID id : guards) {
                Entity guard = level.getEntity(id);
                who.add(guard == null ? "?" : EntityType.getKey(guard.getType()).toString());
            }
            for (int t = 0; t < 60; t++) {
                com.emerald.weather.Rifts.tickForAutotest(level);
            }
            com.emerald.weather.Rifts.Look shut = com.emerald.weather.Rifts.look(back);
            boolean held = shut != null && !shut.open() && shut.locked() > 0;
            for (UUID id : guards) {
                if (level.getEntity(id) != null) {
                    level.getEntity(id).discard();
                }
            }
            com.emerald.weather.Rifts.Look freed = ripe(level, back, 40);
            check("ses gardes tiennent le retour ferme, et leur mort l'ouvre", guards.size() >= 2 && held && freed != null && freed.open(),
                    guards.size() + " gardes " + who + ", ferme " + held + ", ouvert ensuite " + (freed != null && freed.open()));
        }
        com.emerald.weather.Rifts.clearForAutotest();
        int red2 = com.emerald.weather.Rifts.debugOpen(level, com.emerald.weather.Rifts.Kind.DEN, gate, player, com.emerald.weather.Rifts.Place.DEN);
        look = ripe(level, red2, 120);
        if (look != null && look.open() && look.room() != null) {
            com.emerald.weather.Rifts.enterForAutotest(level, player, red2);
            int back = com.emerald.weather.Rifts.lastBack();
            int ticks = 0;
            while (ticks < 700 && com.emerald.weather.Rifts.look(back) != null && !com.emerald.weather.Rifts.look(back).open()) {
                com.emerald.weather.Rifts.tickForAutotest(level);
                ticks++;
            }
            check("sans les tuer, le retour s'ouvre en vingt-cinq secondes", ticks >= 480 && ticks <= 560, ticks + " tiques");
            for (UUID id : com.emerald.weather.Rifts.guardsOf(back)) {
                if (level.getEntity(id) != null) {
                    level.getEntity(id).discard();
                }
            }
        }

        // 4. personne n'entre : la roche revient, au bloc pres
        com.emerald.weather.Rifts.clearForAutotest();
        player.moveTo(here.getX() + 0.5, here.getY(), here.getZ() + 0.5, 0.0F, 0.0F);
        int idle = com.emerald.weather.Rifts.debugOpen(level, com.emerald.weather.Rifts.Kind.DEN, gate, player, com.emerald.weather.Rifts.Place.DEN);
        look = ripe(level, idle, 120);
        com.emerald.mine.RiftRooms.Room empty = look == null ? null : look.room();
        if (empty != null) {
            boolean dug = level.getBlockState(empty.arrival()).isAir();
            int ticks = 0;
            while (ticks < 3000 && com.emerald.weather.Rifts.look(idle) != null) {
                com.emerald.weather.Rifts.tickForAutotest(level);
                ticks++;
            }
            int changed = 0;
            int i = 0;
            for (BlockPos pos : BlockPos.betweenClosed(empty.before().from(), empty.before().to())) {
                changed += level.getBlockState(pos) == empty.before().states()[i++] ? 0 : 1;
            }
            int dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(empty.arrival()).inflate(20)).size();
            check("personne n'est entre : elle se referme en une minute environ, et la roche reprend sa place",
                    dug && ticks >= 1000 && ticks <= 1500 && changed == 0 && dropped == 0,
                    "creusee " + dug + ", " + ticks + " tiques, " + changed + " blocs changes, " + dropped + " objets par terre");
        } else {
            line("pas assez de roche pleine ici : le rebouchage n'a pas ete essaye");
        }

        // 5. le ciel, sous la vraie tempete : hors d'elle, un eclat suspendu retombe aussitot (WeatherEffects.rescueShard)
        com.emerald.weather.Rifts.clearForAutotest();
        com.emerald.weather.WeatherManager.force(level, com.emerald.weather.Weather.DECHIRURE, 2400);
        int blue = com.emerald.weather.Rifts.debugOpen(level, com.emerald.weather.Rifts.Kind.SKY, door, player, null);
        look = ripe(level, blue, 60);
        com.emerald.weather.Rifts.enterForAutotest(level, player, blue);
        double up = player.getY() - surface(level, player.getBlockX(), player.getBlockZ()).getY();
        List<net.minecraft.world.entity.item.ItemEntity> gifts = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(player.blockPosition()).inflate(30, 70, 30), Entity::isNoGravity);      // pas le butin tombe au sol
        player.setOnGround(false);
        check("la bleue : lance a soixante blocs du sol, vers le haut, la chute lente, six eclats suspendus a cueillir, et le choc l'epargne",
                up >= 60 && up <= 140 && player.getDeltaMovement().y > 1.2 && player.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING)
                        && gifts.size() == 6 && com.emerald.weather.Rifts.flying(player)
                        && com.emerald.weather.GravityShock.slam(level, player) == 0.0F,
                "a " + Math.round(up) + " blocs, elan " + String.format(java.util.Locale.ROOT, "%.2f", player.getDeltaMovement().y) + ", "
                        + gifts.size() + " eclats");
        gifts.forEach(Entity::discard);
        com.emerald.weather.WeatherManager.stop(level);

        // 6. la fin de la tempete ; le prix en temps
        com.emerald.weather.Rifts.clearForAutotest();
        com.emerald.weather.WeatherManager.force(level, com.emerald.weather.Weather.DECHIRURE, 2400);
        for (int k = 0; k < 3; k++) {
            com.emerald.weather.Rifts.debugOpen(level, com.emerald.weather.Rifts.Kind.SKY, door.add(k * 10.0, 0, 0), player, null);
        }
        for (int t = 0; t < 40; t++) {
            com.emerald.weather.Rifts.tickForAutotest(level);
        }
        int before = com.emerald.weather.Rifts.count(null);
        com.emerald.weather.WeatherManager.stop(level);
        for (int t = 0; t < 20; t++) {
            com.emerald.weather.Rifts.tickForAutotest(level);
        }
        check("la tempete finie, toutes se referment", before == 3 && com.emerald.weather.Rifts.count(null) == 0,
                before + " puis " + com.emerald.weather.Rifts.count(null));
        double[] cost = com.emerald.weather.Rifts.costsForAutotest();
        check("creuser une salle et photographier un lieu tiennent dans une tique", cost[0] < 50.0 && cost[1] < 50.0,
                String.format(java.util.Locale.ROOT, "au pire %.1f ms et %.1f ms", cost[0], cost[1]));
        com.emerald.weather.Rifts.clearForAutotest();
    }

    private static int count(ServerLevel level, BlockPos at, net.minecraft.world.level.block.Block block) {
        int n = 0;
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-8, -7, -8), at.offset(8, 2, 8))) {
            n += level.getBlockState(pos).is(block) ? 1 : 0;
        }
        return n;
    }

    /** Un cobaye que l'on peut blesser : le joueur factice du jeu est invulnerable. */
    private static FakePlayer mortal(ServerLevel level, String name, BlockPos feet) {
        FakePlayer player = new FakePlayer(level, new GameProfile(
                UUID.nameUUIDFromBytes(("autotest-partie:" + name).getBytes(StandardCharsets.UTF_8)), "[Partie]")) {
            @Override
            public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
                return false;
            }
        };
        player.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0.0F, 0.0F);
        try {
            // le jeu protege tout joueur trois secondes apres son apparition, sauf des chutes
            java.lang.reflect.Field grace = net.minecraft.server.level.ServerPlayer.class
                    .getDeclaredField("spawnInvulnerableTime");
            grace.setAccessible(true);
            grace.setInt(player, 0);
        } catch (ReflectiveOperationException e) {
            line("protection d'apparition non levee : " + e);
        }
        player.setHealth(player.getMaxHealth());
        return player;
    }

    // ================================================================ 5. le Grand Froid

    private static void cold(ServerLevel level, BlockPos spawn) {
        line("--- le Grand Froid de l'Aurore");
        BlockPos ground = surface(level, spawn.getX() + 12, spawn.getZ() - 12);
        // le village a ses propres feux : on s'en ecarte, sinon le cobaye a chaud, et c'est normal
        for (int step = 1; step <= 12 && AuroreCold.nearFire(level, ground); step++) {
            ground = surface(level, spawn.getX() + 12 + 8 * step, spawn.getZ() - 12 - 8 * step);
        }
        FakePlayer out = fake(level, "froid-dehors", ground);
        FakePlayer under = fake(level, "froid-sous-terre", new BlockPos(ground.getX(), level.getMinBuildHeight() + 12, ground.getZ()));
        long t0 = (level.getGameTime() / 40 + 1) * 40;
        for (long t = t0; t < t0 + 60; t++) {
            AuroreCold.tickPlayer(level, out, t);
            AuroreCold.tickPlayer(level, under, t);
        }
        int outside = out.getTicksFrozen();
        int below = under.getTicksFrozen();
        check("dehors, le gel monte (60 tiques : " + outside + ") ; sous terre, rien",
                outside >= 140 && below == 0, "dehors " + outside + ", sous terre " + below + " ; en " + ground.toShortString() + " sur "
                        + level.getBlockState(ground.below()).getBlock() + ", ciel " + level.getBrightness(net.minecraft.world.level.LightLayer.SKY, ground.above())
                        + ", feu proche " + AuroreCold.nearFire(level, ground));
        // un feu de camp allume a deux blocs : on se rechauffe
        BlockPos fire = ground.east(2);
        level.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true), 3);
        try {
            FakePlayer warm = fake(level, "froid-feu", ground);
            AuroreCold.forget(warm);
            for (long t = t0; t < t0 + 60; t++) {
                AuroreCold.tickPlayer(level, warm, t);
            }
            check("a deux blocs d'un feu de camp allume : pas de gel", warm.getTicksFrozen() == 0
                    && AuroreCold.nearFire(level, warm.blockPosition()), "gel " + warm.getTicksFrozen());
        } finally {
            level.setBlock(fire, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    // ================================================================ 6. la Battue

    private static void battue(ServerLevel level, BlockPos spawn) {
        line("--- la Battue : seule la Proie brille, de pres ; sa garde");
        BlockPos at = surface(level, spawn.getX() - 12, spawn.getZ() + 12);
        Entity made = EntityType.PIG.spawn(level, at, MobSpawnType.COMMAND);
        if (!(made instanceof net.minecraft.world.entity.LivingEntity beast)) {
            check("gibier d'essai pose", false, "cochon impossible");
            return;
        }
        SPAWNED.add(beast);
        BlockPos farSpot = surface(level, at.getX() + 40, at.getZ());
        FakePlayer hunter = fake(level, "battue", farSpot);
        BattueHunt.adoptForTest(level, beast, hunter);
        List<UUID> escort = BattueHunt.escortForTest();
        List<Entity> guards = new ArrayList<>();
        for (UUID id : escort) {
            Entity guard = level.getEntity(id);
            if (guard != null) {
                guards.add(guard);
                SPAWNED.add(guard);
            }
        }
        long t = (level.getGameTime() / 20 + 1) * 20;
        BattueHunt.tickForTest(level, t);
        boolean darkFar = !beast.hasGlowingTag();
        hunter.moveTo(at.getX() + 8.5, at.getY(), at.getZ() + 0.5, 0.0F, 0.0F);
        BattueHunt.tickForTest(level, t + 20);
        boolean litNear = beast.hasGlowingTag();
        boolean guardsDark = guards.stream().noneMatch(Entity::hasGlowingTag);
        boolean guardsTagged = guards.stream().allMatch(g -> g.getTags().contains(BattueHunt.TAG_ESCORT));
        check("la Proie : eteinte a 40 blocs, allumee a 8 ; sa garde (" + guards.size() + ") : marquee, jamais allumee",
                darkFar && litNear && guards.size() >= 2 && guardsDark && guardsTagged,
                "loin " + !darkFar + ", pres " + litNear + ", gardes " + guards.size() + ", eteintes " + guardsDark);
        // 21 oct. : frappee, la Proie fuit A L'OPPOSE du chasseur, et sa garde le prend pour cible
        guards.forEach(g -> {
            if (g instanceof net.minecraft.world.entity.Mob mob) {
                mob.setTarget(null);
            }
        });
        beast.setHealth(beast.getMaxHealth());
        beast.hurt(level.damageSources().playerAttack(hunter), 1.0F);
        // le recul la souleve : le jeu ne cherche pas de chemin en l'air ; sa regle de fuite
        // relance la course des qu'elle retombe, ce qu'on joue ici
        beast.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        beast.setOnGround(true);
        BattueHunt.flee(level, beast, hunter);
        net.minecraft.world.level.pathfinder.Path path = beast instanceof net.minecraft.world.entity.Mob m
                ? m.getNavigation().getPath() : null;
        BlockPos goal = path == null ? null : path.getTarget();
        double before = beast.distanceTo(hunter);
        double after = goal == null ? 0 : Math.sqrt(hunter.distanceToSqr(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5));
        long onHunter = guards.stream().filter(g -> g instanceof net.minecraft.world.entity.Mob mob
                && mob.getTarget() == hunter).count();
        check("frappee : la Proie fuit loin du chasseur, toute sa garde le prend pour cible",
                goal != null && after >= before + 12 && onHunter == guards.size() && onHunter >= 2,
                "chemin " + (goal != null) + ", " + Math.round(before) + " -> " + Math.round(after)
                        + " blocs du chasseur, gardes sur lui " + onHunter + "/" + guards.size());
        BattueHunt.endForTest(level);
        boolean gone = beast.isRemoved() && guards.stream().allMatch(Entity::isRemoved);
        check("fin de la Battue : la Proie et sa garde s'en vont", gone,
                "Proie retiree " + beast.isRemoved() + ", gardes retirees "
                        + guards.stream().filter(Entity::isRemoved).count() + "/" + guards.size());

        // au rechargement d'un troncon : les lueurs d'avant s'eteignent, sauf les yeux des Echos ;
        // une Proie ou un garde d'une Battue finie ne revient pas
        Zombie old = EntityType.ZOMBIE.create(level);
        Zombie eye = EntityType.ZOMBIE.create(level);
        Zombie stray = EntityType.ZOMBIE.create(level);
        if (old == null || eye == null || stray == null) {
            check("creatures d'essai", false, "zombie impossible");
            return;
        }
        for (Zombie z : List.of(old, eye, stray)) {
            z.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 3.5, 0.0F, 0.0F);
            SPAWNED.add(z);
        }
        old.setGlowingTag(true);
        eye.setGlowingTag(true);
        eye.addTag(com.emerald.mine.Echoes.TAG_EYE);
        stray.addTag(BattueHunt.TAG_ESCORT);
        level.addFreshEntity(old);
        level.addFreshEntity(eye);
        boolean strayAdded = level.addFreshEntity(stray);
        check("rechargement : une lueur d'une ancienne Battue s'eteint, l'oeil des Echos garde la sienne,"
                        + " un garde d'une Battue finie ne revient pas",
                !old.hasGlowingTag() && eye.hasGlowingTag() && !strayAdded,
                "ancienne lueur " + old.hasGlowingTag() + ", oeil " + eye.hasGlowingTag() + ", garde ajoute " + strayAdded);
    }

    // ================================================================ 7. les arches

    private static void arches(ServerLevel level, BlockPos spawn) {
        line("--- les arches d'Arcencium : porte doree, brumes de l'Aurore");
        // une arche posee a la main sur une dalle degagee : ou elle emporte, ou non
        //
        // LES DALLES DES BANCS PRECEDENTS D'ABORD. La dalle n'etait jamais retiree : chaque passage
        // posait la sienne trente blocs au-dessus de la precedente, et la septieme tombait hors du
        // monde (void_air, KO du 24 sept.). On les retire, et la notre a la fin.
        int archX = spawn.getX() + 20;
        int archZ = spawn.getZ() + 20;
        for (BlockPos top = surface(level, archX, archZ);
             level.getBlockState(top.below()).is(net.minecraft.world.level.block.Blocks.SMOOTH_STONE);
             top = surface(level, archX, archZ)) {
            clearSlab(level, top.below());
        }
        BlockPos base = surface(level, archX, archZ).above(30);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                level.setBlock(base.offset(dx, -1, dz), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                for (int dy = 0; dy <= 4; dy++) {
                    level.setBlock(base.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        net.minecraft.core.Direction facing = net.minecraft.core.Direction.NORTH;
        boolean fits = com.emerald.block.ArcPortals.fits(level, base, facing);
        com.emerald.block.ArcPortals.place(level, base, facing, com.emerald.block.ArcPortalBlock.Tint.DOREE);
        boolean placed = level.getBlockState(base).is(com.emerald.block.ModBlocks.ARC_PORTAL.get());
        FakePlayer walker = fake(level, "arche", base);
        java.util.function.BiFunction<Double, Double, Boolean> at = (lateral, depth) -> {
            // l'arche regarde le nord : la profondeur va vers -z, la largeur le long de x
            walker.moveTo(base.getX() + 0.5 - lateral, base.getY(), base.getZ() + 0.5 - depth, 0.0F, 0.0F);
            return com.emerald.block.ArcPortals.inVeil(walker, base, facing);
        };
        boolean centre = at.apply(0.0, 0.0);
        boolean edge = at.apply(0.7, 0.2);
        boolean pillar = at.apply(1.05, 0.0);
        boolean before = at.apply(0.0, 0.9);
        boolean behind = at.apply(0.0, -0.9);
        net.minecraft.world.phys.Vec3 out = com.emerald.block.ArcPortals.exit(base, facing);
        check("l'arche tient sur une dalle degagee ; le voile emporte au centre et au bord du passage, jamais contre"
                        + " un pilier, devant ni derriere ; on ressort devant elle",
                fits && placed && centre && edge && !pillar && !before && !behind && out.z < base.getZ() + 0.5 - 1.0,
                "tient " + fits + ", posee " + placed + ", centre " + centre + ", bord " + edge + ", pilier " + pillar
                        + ", devant " + before + ", derriere " + behind);
        com.emerald.block.ArcPortals.remove(level, base);
        check("retiree : plus de bloc", level.getBlockState(base).isAir(), level.getBlockState(base).toString());
        clearSlab(level, base.below());

        // la porte doree du village : a cote de l'atelier, jamais sur ses etablis
        GameState state = GameState.get(level);
        BlockPos workshop = state.workshop();
        if (workshop.equals(BlockPos.ZERO)) {
            line("pas d'atelier dans ce monde d'essai : porte du village non essayee");
        } else {
            com.emerald.weather.GoldenGate.begin(level);
            BlockPos village = com.emerald.weather.GoldenGate.villageGate();
            double far = village == null ? -1 : Math.sqrt(village.distSqr(workshop));
            boolean clearOfStations = village != null && !nearStationForTest(level, village);
            boolean arch = village != null && level.getBlockState(village).is(com.emerald.block.ModBlocks.ARC_PORTAL.get());
            check("Heure Doree : l'arche du village est posee a cote de l'atelier, a plus de quatre blocs de chaque etabli",
                    arch && clearOfStations && far >= 5.0,
                    "arche " + village + " (" + arch + "), a " + Math.round(far) + " blocs du centre de l'atelier, loin des etablis "
                            + clearOfStations);
            com.emerald.weather.GoldenGate.clear(level);
            check("fin de l'Heure Doree : l'arche s'en va", village == null || level.getBlockState(village).isAir(),
                    village == null ? "-" : level.getBlockState(village).toString());
        }

        // une paire de brumes : deux salles creusees sous terre, une arche dans chacune
        BlockPos roomA = new BlockPos(spawn.getX() + 40, level.getMinBuildHeight() + 30, spawn.getZ() + 40);
        BlockPos roomB = roomA.offset(0, 6, 36);
        for (BlockPos room : List.of(roomA, roomB)) {
            level.getChunkAt(room);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setBlock(room.offset(dx, -1, dz), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                    for (int dy = 0; dy <= 3; dy++) {
                        level.setBlock(room.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
        boolean pair = com.emerald.mine.AuroreCaves.placePair(level, roomA, roomB);
        List<BlockPos> mists = com.emerald.mine.AuroreCaves.mists();
        boolean both = mists.size() >= 2 && mists.stream().allMatch(m ->
                level.getBlockState(m).is(com.emerald.block.ModBlocks.ARC_PORTAL.get())
                        && com.emerald.mine.AuroreCaves.isArch(m));
        com.emerald.mine.AuroreCaves.end(level);
        boolean gone = mists.stream().allMatch(m -> !level.getBlockState(m).is(com.emerald.block.ModBlocks.ARC_PORTAL.get()));
        check("Aurore : une paire de brumes se leve en deux arches, et s'en va a la fin",
                pair && both && gone, "paire " + pair + ", arches " + mists + ", retirees " + gone);

        // LE RAPPEL, au fond d'une galerie d'un bloc : l'arche se taille dans la roche devant lui
        BlockPos tunnel = new BlockPos(spawn.getX() - 40, level.getMinBuildHeight() + 40, spawn.getZ() - 40);
        level.getChunkAt(tunnel);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = -1; dy <= 4; dy++) {
                    level.setBlock(tunnel.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                }
            }
        }
        level.setBlock(tunnel, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(tunnel.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        FakePlayer digger = fake(level, "rappel", tunnel);
        digger.setYRot(180.0F);                                  // il regarde le nord
        BlockPos recall = com.emerald.mine.AuroreCaves.recallForTest(level, digger);
        boolean arch = recall != null && level.getBlockState(recall).is(com.emerald.block.ModBlocks.ARC_PORTAL.get())
                && level.getBlockState(recall).getValue(com.emerald.block.ArcPortalBlock.TEINTE)
                == com.emerald.block.ArcPortalBlock.Tint.AUBE;
        com.emerald.mine.AuroreCaves.clearRecallsForTest(level);
        boolean cleared = recall == null || !level.getBlockState(recall).is(com.emerald.block.ModBlocks.ARC_PORTAL.get());
        check("Aurore finie, au fond d'une galerie d'un bloc : l'arche d'aube du rappel se taille dans la roche,"
                        + " a deux blocs, et s'en va a la fin de son temps",
                arch && cleared && recall.distSqr(tunnel) <= 9.0,
                "arche " + recall + " (" + arch + "), retiree " + cleared);
    }

    // ================================================================ 8. les passages, les effets d'armes

    /** Les passages de l'Aurore (cahier §119), quarante fois : ils s'ouvrent, et la suite ne fait rien tomber. */
    private static void passages(ServerLevel level, BlockPos spawn) {
        line("--- les passages de l'Aurore : couloir, escalier, cheminee, salle");
        BlockPos rock = new BlockPos(spawn.getX() + 90, level.getMinBuildHeight() + 36, spawn.getZ() - 90);
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        FakePlayer digger = fake(level, "passages", rock);
        int opened = 0;
        int narrow = 0;
        String crash = null;
        for (int run = 0; run < 40 && crash == null; run++) {
            for (BlockPos pos : BlockPos.betweenClosed(rock.offset(-22, -14, -22), rock.offset(22, 14, 22))) {
                if (level.getBlockState(pos) != stone) {
                    level.setBlock(pos, stone, 18);
                }
            }
            level.setBlock(rock, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 18);
            level.setBlock(rock.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 18);
            digger.setYRot(90.0F * (run / 4 % 4));
            net.minecraft.core.Direction ahead = digger.getDirection();
            var shape = com.emerald.mine.Breakthrough.Shape.values()[run % 4];
            if (!com.emerald.mine.Breakthrough.open(level, digger, rock.relative(ahead), shape)) {
                continue;
            }
            opened++;
            try {
                for (int t = 0; t < 120; t++) {
                    com.emerald.mine.Breakthrough.onLevelTick(
                            new net.neoforged.neoforge.event.tick.LevelTickEvent.Post(() -> true, level));
                }
            } catch (RuntimeException e) {
                crash = shape + " : " + e;
            }
            if (shape == com.emerald.mine.Breakthrough.Shape.COULOIR) {
                BlockPos in = rock.relative(ahead, 4);
                for (int w = -1; w <= 1; w++) {
                    if (!level.getBlockState(in.relative(ahead.getClockWise(), w)).getCollisionShape(level, in).isEmpty()) {
                        narrow++;
                    }
                }
            }
        }
        check("quarante passages s'ouvrent sans rien faire tomber (une Poche peut naitre au bout)",
                opened == 40 && crash == null, opened + " ouverts, " + (crash == null ? "aucune erreur" : crash));
        check("le couloir fait trois blocs de large", narrow == 0, narrow + " blocs dans le passage");
    }

    /** Les effets d'armes (cahier §120) : la gamme du sceptre, et tous les coups d'epee, de glaive et d'arc. */
    private static void weaponEffects(ServerLevel level, BlockPos spawn) {
        line("--- les effets d'armes : une couleur par tir, aucun coup ne tombe en erreur");
        BlockPos feet = new BlockPos(spawn.getX(), 200, spawn.getZ() + 24);
        FakePlayer hero = fake(level, "effets", feet);
        var scepter = new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_SCEPTER.get());
        hero.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, scepter);
        List<Integer> notes = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) {
            hero.getPersistentData().remove("ArcenciumLastBolt");
            com.emerald.weapons.ArcenciumScepterItem.tryFire(hero, scepter);
            for (var bolt : level.getEntitiesOfClass(com.emerald.entity.PrismaticBoltEntity.class, new net.minecraft.world.phys.AABB(feet).inflate(8))) {
                notes.add(bolt.note());
                bolt.discard();
            }
        }
        check("le sceptre change de couleur a chaque tir, l'arc-en-ciel au huitieme",
                notes.equals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 0)), notes.toString());
        String crash = null;
        int hits = 0;
        try {
            for (var weapon : List.of(com.emerald.item.ModItems.EMERALD_SWORD.get(), com.emerald.item.ModItems.ARCENCIUM_GLAIVE.get())) {
                var stack = new net.minecraft.world.item.ItemStack(weapon);
                hero.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
                for (int i = 0; i < 300; i++) {
                    Zombie foe = zombie(level, feet.south(2), 180.0F);
                    level.addFreshEntity(foe);
                    weapon.hurtEnemy(stack, foe, hero);
                    foe.discard();
                    hits++;
                }
                weapon.use(level, hero, net.minecraft.world.InteractionHand.MAIN_HAND);
            }
            for (int i = 0; i < 60; i++) {
                Zombie foe = zombie(level, feet.south(3), 180.0F);
                Zombie near = zombie(level, feet.south(5), 180.0F);
                level.addFreshEntity(foe);
                level.addFreshEntity(near);
                var arrow = EntityType.ARROW.create(level);
                arrow.setOwner(hero);
                arrow.setPos(foe.position().add(0, 1, 0));
                arrow.setDeltaMovement(0, 0, 2);
                arrow.getPersistentData().putInt(com.emerald.weapons.ArcenciumBowItem.TAG_STAGE, 5);
                com.emerald.weapons.ArcenciumBowEvents.onProjectileImpact(new net.neoforged.neoforge.event.entity.ProjectileImpactEvent(
                        arrow, new net.minecraft.world.phys.EntityHitResult(foe)));
                foe.discard();
                near.discard();
                hits++;
            }
            hero.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, scepter);
            scepter.getItem().use(level, hero, net.minecraft.world.InteractionHand.MAIN_HAND);
        } catch (RuntimeException e) {
            crash = e + " " + (e.getStackTrace().length > 0 ? e.getStackTrace()[0] : "");
        }
        check("six cent soixante coups d'epee, de glaive et de fleches : tous leurs effets passent",
                crash == null && hits == 660, hits + " coups, " + (crash == null ? "aucune erreur" : crash));
        check("le bouclier tenu en main eclaire comme une torche (14)",
                com.emerald.item.ArcenciumShieldItem.HELD_LIGHT == 14, "" + com.emerald.item.ArcenciumShieldItem.HELD_LIGHT);
    }

    /** Un etabli a quatre blocs ou moins (la regle de la porte du village). */
    private static boolean nearStationForTest(ServerLevel level, BlockPos at) {
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-4, -1, -4), at.offset(4, 2, 4))) {
            net.minecraft.world.level.block.state.BlockState s = level.getBlockState(pos);
            if (s.is(com.emerald.block.ModBlocks.ARCENCIUM_FORGE.get()) || s.is(com.emerald.block.ModBlocks.SOCKET_BENCH.get())
                    || s.is(com.emerald.block.ModBlocks.SPECIALIZATION_ALTAR.get())) {
                return true;
            }
        }
        return false;
    }

    // ================================================================ outils

    /** La dalle de sept sur sept de l'essai des arches, rendue a l'air. */
    private static void clearSlab(ServerLevel level, BlockPos centre) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockPos p = centre.offset(dx, 0, dz);
                if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.SMOOTH_STONE)) {
                    level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    private static BlockPos surface(ServerLevel level, int x, int z) {
        level.getChunkAt(new BlockPos(x, 0, z));
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
    }

    private static FakePlayer fake(ServerLevel level, String name, BlockPos feet) {
        FakePlayer fake = new FakePlayer(level, new GameProfile(
                UUID.nameUUIDFromBytes(("autotest-partie:" + name).getBytes(StandardCharsets.UTF_8)), "[Partie]"));
        level.getChunkAt(feet);
        fake.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0.0F, 0.0F);
        return fake;
    }

    @javax.annotation.Nullable
    private static Zombie zombie(ServerLevel level, BlockPos feet, float yaw) {
        Zombie zombie = EntityType.ZOMBIE.create(level);
        if (zombie == null) {
            return null;
        }
        zombie.moveTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, yaw, 0.0F);
        zombie.setYHeadRot(yaw);
        zombie.setNoAi(true);
        level.addFreshEntity(zombie);
        SPAWNED.add(zombie);
        return zombie;
    }

    private static void end(MinecraftServer server) {
        line("RESULTAT : " + passed + " OK, " + failed + " KO");
        Path file = server.getServerDirectory().resolve("partie_autotest.txt");
        try {
            Files.writeString(file, OUT.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("autotest partie : rapport impossible a ecrire dans {}", file, e);
        }
        LOGGER.info("autotest partie : {} OK, {} KO, rapport dans {} ; arret du serveur",
                passed, failed, file.toAbsolutePath());
        server.halt(false);
    }

    private static void line(String text) {
        OUT.append(text).append('\n');
        LOGGER.info("autotest partie : {}", text);
    }

    private static void check(String what, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        line((ok ? "OK  " : "KO  ") + what + " -- " + detail);
    }
}
