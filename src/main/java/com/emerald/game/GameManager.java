package com.emerald.game;

import net.minecraft.nbt.CompoundTag;
import com.emerald.block.ModBlocks;
import com.emerald.block.OathBladeBlock;
import com.emerald.block.PrismaticAnchorBlock;
import com.emerald.item.ModItems;
import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Le chef d'orchestre du Mode Arcencium.
 *
 * Il tient les sieges en cours et enchaine les etapes : prologue au village,
 * rituels d'ancre, puis affrontement final. L'etat durable vit dans
 * {@link GameState} ; ce qui est ici est volatil et se reconstruit au besoin.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public class GameManager {

    /** Arcencium exige par palier de siege. */
    private static final int[] ANCHOR_COST = {8, 16, 32};

    /** Composition des vagues, par palier. */
    private static final int[][] WAVES = {
            {5, 7, 9},
            {6, 8, 10, 12},
            {8, 10, 12, 14, 16},
    };

    /** Volontairement court : le prologue enseigne, il ne doit pas user. */
    private static final int[] PROLOGUE_WAVES = {3, 5, 6};

    @Nullable
    private static Siege prologue;

    /** Les sites de sanctuaire encore a batir, un par seconde. */
    private static final List<BlockPos> pending = new ArrayList<>();
    /** Le chantier en cours, ou null : un sanctuaire a la fois. */
    @Nullable
    private static Sanctuary.Job site;
    /** Le sol vise par ce chantier : l'ancre finale sera plus haut. */
    private static BlockPos siteAt = BlockPos.ZERO;
    /** Ce qu'on s'autorise a batir par tique : douze des cinquante millisecondes. */
    private static final long BUILD_BUDGET_NANOS = 12L * 1_000_000L;

    /** Golems mis de cote le temps du siege, a rendre au village ensuite. */
    private static int borrowedGolems;
    private static final Map<BlockPos, Siege> anchorSieges = new HashMap<>();

    /**
     * Le Serment porte les defenseurs pendant toute la duree du prologue.
     *
     * Un buff de quarante secondes au retrait de la lame retombait bien avant la
     * derniere vague. Il est renouvele tant que le siege dure : c'est ce qui
     * rend le village tenable en armure de fer, et c'est coherent avec ce que
     * le Serment est cense etre.
     */
    private static void sustainOath(ServerLevel level) {
        if (level.getGameTime() % 20 != 0) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.DAMAGE_BOOST, 120, 0, true, false, true));
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 120, 0, true, false, true));
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.REGENERATION, 120, 0, true, false, true));
        }
    }

    /** Vrai pendant le siege du village : les regles de lobby s'assouplissent alors. */
    public static boolean prologueRunning() {
        return prologue != null;
    }

    // ------------------------------------------------------------- le tick

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !level.dimension().equals(Level.OVERWORLD)) {
            return;
        }
        // Les sieges d'ancre tournent MEME mode eteint.
        //
        // Eteindre le mode doit couper la partie -- confinement, meteo, Maree,
        // chronometre -- mais pas le bac a sable. Un sanctuaire se bâtit a la
        // commande justement pour l'essayer, et un rituel qu'on peut declencher
        // sans que ses vagues avancent jamais ne s'essaie pas.
        if (ModeSwitch.off()) {
            tickAnchorSieges(level);
            return;
        }
        // Les armes ceremonielles n'existent QUE pendant le prologue. Un balayage
        // periodique vaut mieux qu'un nettoyage a chaque bascule : il rattrape
        // aussi les cas qu'on n'a pas prevus -- lame rangee dans un coffre,
        // laissee au sol, ou recuperee apres un echec, qui permettait sinon
        // d'en accumuler autant qu'on ratait de sieges.
        if (level.getGameTime() % 20 == 0
                && GameState.get(level).status() != GameState.Status.PROLOGUE) {
            dissolveCeremonial(level);
        }
        tickBuilds(level);
        tickSanctuaryApproach(level);
        if (prologue != null) {
            sustainOath(level);
            prologue.tick();
            if (prologue.isDone()) {
                Siege finished = prologue;
                prologue = null;
                if (finished.isWon()) {
                    openTheGame(level, finished.center());
                } else {
                    announce(level, "game.emeraldweapons.village_lost",
                            "game.emeraldweapons.village_lost.sub", 0xFF616B);
                    GameState.get(level).returnToLobby();
                    dissolveCeremonial(level);
                    replantBlade(level, finished.center());
                    // sans repeuplement, la mission serait perdue pour toujours :
                    // sa condition d'echec est justement l'absence de villageois
                    surroundWithVillagers(level, finished.center());
                    WorldSetup.clearHostiles(level, finished.center());
                }
            }
        }
        tickAnchorSieges(level);
    }

    /**
     * LE CHANTIER, PAR PETITES BOUCHEES.
     *
     * On batissait un sanctuaire ENTIER dans une tique, un par seconde. Mesure
     * du journal du joueur : quatre gels de 3,5 a 7,1 secondes juste apres la
     * defense du village -- « je ne peux ni manger ni rien faire, je ne peux
     * meme pas ouvrir l'inventaire ». Le fil serveur etait pris, et le client
     * attendait ses reponses.
     *
     * Un seul chantier a la fois, et douze millisecondes de fil serveur par
     * tique -- moins d'un quart des cinquante disponibles. Les trois
     * sanctuaires mettent alors une minute ou deux a se dresser, a quatre cent
     * cinquante blocs de la, pendant qu'on s'equipe au village : personne ne
     * les regarde monter, et personne ne sent le serveur travailler.
     */
    private static void tickBuilds(ServerLevel level) {
        if (site == null) {
            if (pending.isEmpty()) {
                return;
            }
            siteAt = pending.remove(0);
            // LE PALIER SE LIT SUR LE RANG DE L'ANCRE, et non sur ce qui reste
            // a batir : une partie reprise ne remet en file que les sanctuaires
            // manquants, et « trois moins ce qui reste » aurait alors donne le
            // palier trois au premier venu.
            int index = GameState.get(level).anchors().indexOf(siteAt);
            site = Sanctuary.job(level, null, siteAt, index >= 0 ? index + 1 : 1,
                    GameState.get(level).themeAt(index));
            return;                       // le chantier commence a la tique suivante
        }
        site.advance(BUILD_BUDGET_NANOS);
        if (!site.done()) {
            return;
        }
        BlockPos raised = site.anchor();
        BlockPos asked = siteAt;
        site = null;
        siteAt = BlockPos.ZERO;
        // ON RETIENT QU'IL EST BATI, avant meme de deplacer l'ancre : c'est la
        // seule chose que la reprise pourra croire sur parole. Et on le dit au
        // journal : trois lignes par partie, et c'est la seule trace qui
        // permette de verifier qu'une reprise ne rebatira rien.
        GameState.get(level).markBuilt(asked, raised);
        org.slf4j.LoggerFactory.getLogger(EmeraldWeaponsMod.MODID).info(
                "Sanctuaire retenu comme bati : demande {}, dresse {}", asked, raised);
        // L'ancre BOUGE : elle coiffe le faite de la pyramide, non le sol vise.
        // Sans cette mise a jour, l'interface et la boussole montreraient le
        // pied du monument et le siege ne saurait pas ou se declencher.
        if (raised != null && !raised.equals(asked)) {
            GameState state = GameState.get(level);
            List<BlockPos> updated = new ArrayList<>(state.anchors());
            int at = updated.indexOf(asked);
            if (at >= 0) {
                updated.set(at, raised);
                state.setAnchors(updated);
            }
        }
    }

    /** Qui a deja ete accueilli a quel sanctuaire, dans cette session : le nom ne se dit qu'une fois. */
    private static final java.util.Set<String> GREETED = new java.util.HashSet<>();
    /** On aborde un sanctuaire a cette distance de son ancre : ses tours sont en vue. */
    private static final double APPROACH = 150.0;

    /**
     * L'APPROCHE D'UN SANCTUAIRE (cahier §90).
     *
     * Son nom s'affiche une fois, a qui arrive -- « le Sanctuaire du Givre ». Et s'il est encore
     * garni au palier d'un rang deja depasse -- tous se batissent au debut de la partie, avant
     * qu'on en ait pris un seul --, ses renforts arrivent : des gardes du palier du prochain
     * rang de prise, sur les tours, le chemin de ronde et dans la cour.
     */
    private static void tickSanctuaryApproach(ServerLevel level) {
        if (level.getGameTime() % 40 != 0) {
            return;
        }
        GameState state = GameState.get(level);
        if (state.status() != GameState.Status.RUNNING) {
            return;
        }
        List<BlockPos> anchors = state.anchors();
        for (int i = 0; i < anchors.size(); i++) {
            BlockPos anchor = anchors.get(i);
            if (state.isActivated(anchor) || !state.wasBuilt(anchor)) {
                continue;
            }
            SanctuaryTheme theme = state.themeAt(i);
            boolean near = false;
            for (ServerPlayer player : level.players()) {
                double dx = player.getX() - anchor.getX();
                double dz = player.getZ() - anchor.getZ();
                if (dx * dx + dz * dz > APPROACH * APPROACH || player.isSpectator()) {
                    continue;
                }
                near = true;
                if (GREETED.add(player.getUUID() + "/" + state.cycle() + "/" + i)) {
                    int rank = Math.min(3, state.anchorsActive() + 1);
                    player.connection.send(new ClientboundSetTitlesAnimationPacket(
                            10, 60, 20));
                    player.connection.send(new ClientboundSetSubtitleTextPacket(
                            Component.translatable("game.emeraldweapons.sanctuaire.approche", rank)
                                    .withStyle(ChatFormatting.GRAY)));
                    player.connection.send(new ClientboundSetTitleTextPacket(
                            theme.displayName().copy().withStyle(style -> style.withColor(color(theme)))));
                }
            }
            int wanted = Math.min(3, state.anchorsActive() + 1);
            if (near && wanted > state.garrisonRank(i)) {
                int posted = Sanctuary.reinforce(level, anchor, theme, wanted);
                state.setGarrisonRank(i, wanted);
                org.slf4j.LoggerFactory.getLogger(EmeraldWeaponsMod.MODID).info(
                        "Sanctuaire {} ({}) : {} renforts du palier {}", i + 1, theme, posted, wanted);
                for (ServerPlayer player : level.players()) {
                    if (player.distanceToSqr(anchor.getX(), player.getY(), anchor.getZ()) <= APPROACH * APPROACH) {
                        player.displayClientMessage(Component.translatable("game.emeraldweapons.sanctuaire.renfort",
                                wanted).withStyle(ChatFormatting.RED), true);
                    }
                }
            }
        }
    }

    /** La couleur du nom d'un sanctuaire : or, bleu pale, rouge braise. */
    private static int color(SanctuaryTheme theme) {
        return switch (theme) {
            case SABLES -> 0xF2C866;
            case GIVRE -> 0xBFE6FF;
            case BRAISES -> 0xFF6A3D;
        };
    }

    private static void tickAnchorSieges(ServerLevel level) {
        if (anchorSieges.isEmpty()) {
            return;
        }
        List<BlockPos> finished = new ArrayList<>();
        for (Map.Entry<BlockPos, Siege> entry : anchorSieges.entrySet()) {
            Siege siege = entry.getValue();
            siege.tick();
            if (siege.isDone()) {
                finished.add(entry.getKey());
            }
        }
        for (BlockPos pos : finished) {
            Siege siege = anchorSieges.remove(pos);
            resolveAnchor(level, pos, siege.isWon());
        }
    }

    /**
     * Ecarte les golems de fer le temps du siege.
     *
     * Ils abattaient les vagues a la place des joueurs, qui n'avaient plus
     * qu'a regarder : le prologue est cense apprendre a se battre avec les
     * armes du mode. Ils sont rendus au village des qu'il est tenu -- les
     * retirer definitivement priverait la suite de la partie de ses gardiens.
     */
    private static void setGolemsAside(ServerLevel level, BlockPos center) {
        var golems = level.getEntitiesOfClass(
                net.minecraft.world.entity.animal.IronGolem.class,
                new net.minecraft.world.phys.AABB(center).inflate(Siege.LEASH * 2));
        borrowedGolems = Math.max(borrowedGolems, golems.size());
        golems.forEach(net.minecraft.world.entity.Entity::discard);
    }

    /** Rend au village autant de golems qu'on lui en avait pris. */
    private static void returnGolems(ServerLevel level, BlockPos center) {
        for (int i = 0; i < borrowedGolems; i++) {
            double angle = i / (double) Math.max(1, borrowedGolems) * Math.PI * 2;
            BlockPos spot = WorldSetup.findOpenGround(level, center.offset(
                    (int) Math.round(Math.cos(angle) * 7), 0,
                    (int) Math.round(Math.sin(angle) * 7)), 8);
            var golem = net.minecraft.world.entity.EntityType.IRON_GOLEM.spawn(level, spot,
                    net.minecraft.world.entity.MobSpawnType.EVENT);
            if (golem != null) {
                golem.setPlayerCreated(false);
            }
        }
        borrowedGolems = 0;
    }

    /**
     * Prete aux autres defenseurs l'une des trois armes du mode.
     *
     * Celui qui tire la lame porte l'epee ; les autres recoivent un arc, un
     * sceptre ou un glaive. La composition d'equipe existe donc des le
     * prologue, et chacun voit ce que le mode reserve sans qu'on court-circuite
     * la progression -- tout est repris a la fin du siege.
     *
     * ON DISTRIBUE, on ne tire pas au sort pour chacun. Trois tirages
     * independants donnent trois sceptres une fois sur vingt-sept, et la
     * composition que le prologue est justement cense montrer n'existe alors
     * plus. On melange donc les trois armes une fois, puis on les fait tourner :
     * a trois defenseurs, chacun tient une arme differente ; au-dela, le cycle
     * recommence. Le hasard porte sur QUI recoit quoi, pas sur ce qui sort.
     */
    private static void lendCeremonialArms(ServerLevel level, Player puller) {
        java.util.List<net.minecraft.world.item.Item> pool = new java.util.ArrayList<>(
                java.util.List.of(ModItems.ARCENCIUM_BOW.get(),
                        ModItems.ARCENCIUM_SCEPTER.get(),
                        ModItems.ARCENCIUM_GLAIVE.get()));
        java.util.Collections.shuffle(pool, new java.util.Random(level.random.nextLong()));

        int dealt = 0;
        for (ServerPlayer other : level.players()) {
            if (other == puller) {
                continue;
            }
            net.minecraft.world.item.Item chosen = pool.get(dealt++ % pool.size());
            ItemStack weapon = new ItemStack(chosen);
            weapon.set(com.emerald.artifact.ModDataComponents.CEREMONIAL.get(),
                    net.minecraft.util.Unit.INSTANCE);
            if (chosen == ModItems.ARCENCIUM_BOW.get()) {
                // Infinite, plutot qu'une reserve qui s'epuise au milieu du siege.
                // Vanilla exige malgre tout une fleche en poche pour que
                // l'enchantement s'applique : on en laisse quelques-unes.
                enchant(other, weapon,
                        net.minecraft.world.item.enchantment.Enchantments.INFINITY, 1);
                other.getInventory().add(
                        new ItemStack(net.minecraft.world.item.Items.ARROW, 16));
            }
            other.getInventory().add(weapon);
        }
    }

    /** Vrai pour tout ce qui n'a ete prete que le temps du prologue. */
    private static boolean isCeremonial(ItemStack stack) {
        return stack.is(ModItems.OATH_BLADE.get())
                || stack.has(com.emerald.artifact.ModDataComponents.CEREMONIAL.get());
    }

    /** Efface toute arme ceremonielle du monde : inventaires et objets au sol. */
    private static void dissolveCeremonial(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            var inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                if (isCeremonial(inventory.getItem(slot))) {
                    inventory.setItem(slot, ItemStack.EMPTY);
                    sparkle(level, player.blockPosition());
                }
            }
        }
        for (net.minecraft.world.entity.item.ItemEntity dropped
                : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(level.getSharedSpawnPos())
                                .inflate(GameState.PLAY_RADIUS),
                        e -> isCeremonial(e.getItem()))) {
            sparkle(level, dropped.blockPosition());
            dropped.discard();
        }
    }

    private static void sparkle(ServerLevel level, BlockPos pos) {
        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.0,
                pos.getZ() + 0.5, 12, 0.3, 0.5, 0.3, 0.08);
    }

    // -------------------------------------------------------- mise en place

    /**
     * Prepare une partie : village, Lame du Serment, trois ancres.
     *
     * Le village est le point d'apparition du monde plutot qu'un village
     * genere : c'est le seul endroit dont on soit certain qu'il existe et qu'il
     * soit accessible, quel que soit le monde tire.
     */
    /**
     * Le ciel appartient au mode, pas au cycle vanilla.
     *
     * Deux raisons. La premiere est de conception : une averse tiree par le jeu
     * pendant une Aurore ou une Brume brouille une meteo qu'on vient
     * d'annoncer, et le joueur n'a aucun moyen de savoir laquelle des deux il
     * regarde. La seconde est technique : la pluie du jeu est dessinee en blanc
     * pur, sans point d'entree pour la teinter, si bien que la seule facon
     * d'obtenir une VRAIE pluie d'Arcencium est de remplacer sa texture -- ce
     * qui n'est acceptable que si nous sommes seuls a declencher la pluie.
     */
    private static void seizeTheSky(ServerLevel level) {
        level.getServer().getGameRules()
                .getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE)
                .set(false, level.getServer());
        level.setWeatherParameters(6000, 0, false, false);
    }

    public static void setup(ServerLevel level, BlockPos center) {
        setup(level, center, true);
    }

    /**
     * @param welcome placer les joueurs de l'overworld au village, kit compris, et leur annoncer le
     *                village. FAUX quand le lobby de la ville se rouvre : ils partent dans leurs
     *                appartements, et le kit, qui vide l'inventaire, n'est donne qu'au depart du QG.
     */
    public static void setup(ServerLevel level, BlockPos center, boolean welcome) {
        GameState state = GameState.get(level);
        removePreviousBlade(level, state);
        state.reset();
        // UNE NOUVELLE PARTIE PART TOUJOURS MODE ALLUME.
        //
        // Le commutateur est une variable de session, non un etat de partie :
        // il survit a la mise en place, et seul un redemarrage du serveur le
        // rallume. Apres une seance de mise au point -- ou l'on coupe le mode
        // pour batir en paix -- la partie suivante s'ouvrait donc en apparence,
        // banniere et villageois compris, sans qu'une seule vague ne tourne. On
        // cherchait un bug dans le siege, qui n'avait jamais tourne.
        ModeSwitch.set(level, true);
        pending.clear();
        // Les registres des sceaux et de la brume sont VOLATILS mais cumulatifs :
        // trois sanctuaires par partie s'y ajouteraient sans jamais en sortir, et
        // une ancre d'une partie precedente reclamerait encore ses sceaux.
        SanctuarySeals.clearAll();
        SanctuaryMist.clearAll();

        BlockPos ground = WorldSetup.findOpenGround(level, center, 24);
        state.setVillage(ground);
        plantBlade(level, ground);
        // l'atelier -- Forge, etabli, Autel -- a douze blocs de la Lame
        Workshop.place(level, ground);
        surroundWithVillagers(level, ground);

        List<BlockPos> anchors = ring(level, ground, GameState.ANCHOR_DISTANCE);
        state.setAnchors(anchors);
        state.assignThemes(level.random);        // Sables, Givre, Braises : tires au sort (cahier §90)
        state.returnToLobby();
        WorldSetup.clearHostiles(level, ground);
        seizeTheSky(level);

        BlockPos stand = playerSpot(level, ground);
        level.setDefaultSpawnPos(stand, 0.0F);
        if (welcome) {
            for (ServerPlayer player : level.players()) {
                player.teleportTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
                player.setRespawnPosition(level.dimension(), stand, 0.0F, true, false);
                equipStarter(player);
            }
            announce(level, "game.emeraldweapons.village_intro",
                    "game.emeraldweapons.village_intro.sub", 0x9CE8FF);
        }
        org.slf4j.LoggerFactory.getLogger(EmeraldWeaponsMod.MODID).info(
                "Lame du Serment posee en {}", ground);
    }

    /**
     * Les trois ancres autour d'un centre : a `distance`, a 120 degres l'une
     * de l'autre, l'ensemble tourne au hasard et chacune glisse d'au plus
     * ANCHOR_JITTER blocs sur chaque axe. Le meme anneau sert a la mise en
     * place et a chaque cycle du mode Libre, pour qu'aucune partie ne
     * ressemble a la precedente. Les positions sont ecrites dans le journal :
     * c'est ce que lit le banc, et ce qu'on cherche quand on doute.
     */
    private static List<BlockPos> ring(ServerLevel level, BlockPos center, int distance) {
        net.minecraft.util.RandomSource random = level.getRandom();
        double turn = random.nextDouble() * 360.0;
        List<BlockPos> anchors = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            double angle = Math.toRadians(90 + turn + i * 120);
            int x = center.getX() + (int) Math.round(Math.cos(angle) * distance)
                    + random.nextIntBetweenInclusive(-GameState.ANCHOR_JITTER, GameState.ANCHOR_JITTER);
            int z = center.getZ() + (int) Math.round(Math.sin(angle) * distance)
                    + random.nextIntBetweenInclusive(-GameState.ANCHOR_JITTER, GameState.ANCHOR_JITTER);
            // LE SITE LE PLUS PLAT a portee, au sol median (cahier §92) : le raccord au terrain
            // en sera doux, et aucun troncon n'est genere pour le trouver
            anchors.add(Sanctuary.site(level, x, z).ground());
        }
        org.slf4j.LoggerFactory.getLogger(EmeraldWeaponsMod.MODID).info(
                "Ancres posees a {} du village {} (tour {}) : {}", distance, center,
                Math.round(turn), anchors);
        return anchors;
    }

    /**
     * Ou poser les joueurs : a cote du socle, jamais dessus.
     *
     * Le bloc de la lame a une boite de collision : y teleporter un joueur
     * l'emmure. On cherche donc un appui degage a quelques pas, ce qui a aussi
     * l'avantage de lui faire voir le monument en arrivant.
     */
    private static BlockPos playerSpot(ServerLevel level, BlockPos blade) {
        // colle au socle : la lame doit etre sous les yeux des la premiere seconde
        return WorldSetup.findOpenGround(level, blade.offset(3, 0, 0), 4);
    }

    /**
     * Retire la lame de la mise en place precedente.
     *
     * Sans cela, refaire la mise en place en laisse DEUX dans le monde : la
     * nouvelle en surface, et l'ancienne la ou les regles d'alors l'avaient
     * posee -- souvent sous terre. Un joueur qui suit d'anciennes coordonnees
     * tombe sur la mauvaise et croit que rien n'a change.
     */
    private static void removePreviousBlade(ServerLevel level, GameState state) {
        BlockPos old = state.village();
        if (old.equals(BlockPos.ZERO)) {
            return;
        }
        if (level.getBlockState(old).is(ModBlocks.OATH_BLADE.get())) {
            level.setBlockAndUpdate(old, Blocks.AIR.defaultBlockState());
        }
    }

    /** Meme piege que pour la lame : sans chargement force, la hauteur vaut -64. */
    private static BlockPos surface(ServerLevel level, BlockPos around) {
        return new BlockPos(around.getX(),
                WorldSetup.surfaceY(level, around.getX(), around.getZ()), around.getZ());
    }

    /**
     * Plante la lame sur un socle.
     *
     * La lame seule, fichee dans l'herbe, ne se lit pas : c'est le socle qui
     * fait le monument. Trois anneaux, du plus large au plus etroit, avec des
     * lanternes aux angles -- de quoi la reperer de loin et de nuit.
     */
    private static void plantBlade(ServerLevel level, BlockPos ground) {
        BlockState rim = ModBlocks.POLISHED_GANGUE.get().defaultBlockState();
        BlockState core = ModBlocks.ARCENCIUM_BRICKS.get().defaultBlockState();
        BlockState crown = ModBlocks.CHISELED_ARCENCIUM.get().defaultBlockState();

        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int ring = Math.max(Math.abs(dx), Math.abs(dz));
                BlockPos base = ground.offset(dx, -1, dz);
                level.setBlockAndUpdate(base, ring == 0 ? crown : (ring == 1 ? core : rim));
                if (ring <= 1 && !(dx == 0 && dz == 0)) {
                    level.setBlockAndUpdate(base.above(), net.minecraft.world.level.block.Blocks.AIR
                            .defaultBlockState());
                }
                if (ring == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                    level.setBlockAndUpdate(base.above(),
                            ModBlocks.ARCENCIUM_LANTERN.get().defaultBlockState());
                }
            }
        }
        // on degage la colonne au-dessus du socle : plante sous un plafond, la
        // lame serait invisible et les joueurs coinces
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 0; dy < 5; dy++) {
                    BlockPos above = ground.offset(dx, dy, dz);
                    if (!level.getBlockState(above).isAir()) {
                        level.setBlockAndUpdate(above,
                                net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
        level.setBlockAndUpdate(ground, ModBlocks.OATH_BLADE.get().defaultBlockState()
                .setValue(OathBladeBlock.PLANTED, true));
    }

    private static void replantBlade(ServerLevel level, BlockPos ground) {
        plantBlade(level, ground);
    }

    /** Nombre de villageois garanti avant chaque tentative de defense. */
    private static final int MIN_VILLAGERS = 6;

    /**
     * Les villageois autour de la lame.
     *
     * Ils sont l'appat qui attire les joueurs vers la place -- mais surtout,
     * ce sont EUX qu'il faut garder en vie : le prologue n'est perdu que
     * lorsqu'il n'en reste aucun. On en repose donc autant qu'il en manque
     * avant chaque tentative, sans quoi un village decime rendrait la mission
     * definitivement injouable.
     */
    private static void surroundWithVillagers(ServerLevel level, BlockPos center) {
        int present = level.getEntitiesOfClass(
                net.minecraft.world.entity.npc.Villager.class,
                new net.minecraft.world.phys.AABB(center).inflate(Siege.LEASH),
                e -> e.isAlive()).size();
        int missing = MIN_VILLAGERS - present;
        for (int i = 0; i < missing; i++) {
            double angle = i / (double) MIN_VILLAGERS * Math.PI * 2;
            int x = center.getX() + (int) Math.round(Math.cos(angle) * 5);
            int z = center.getZ() + (int) Math.round(Math.sin(angle) * 5);
            var villager = EntityType.VILLAGER.spawn(level, surface(level, new BlockPos(x, 0, z)),
                    net.minecraft.world.entity.MobSpawnType.EVENT);
            if (villager != null) {
                // sans persistance, un villageois pose par le mod peut disparaitre
                // et faire echouer la mission tout seul
                villager.setPersistenceRequired();
                villager.restrictTo(center, Siege.LEASH);
            }
        }
    }

    /**
     * Le confort du mode : ce qu'on ne doit JAMAIS avoir a fabriquer.
     *
     * Le sac le plus grand du modpack et l'etabli de poche. Ce mode dure une
     * heure et demie et son propos est de ramasser puis de trier, pas de
     * refaire l'echelle des sacs a dos ; et un joueur qui doit poser une table
     * de craft au sol pour assembler une arme perd du temps sur ce qui fait
     * le mode. Resolus par leur identifiant : sans le mod, on n'a rien, et
     * rien ne casse.
     */
    private static void giveComfort(ServerPlayer player) {
        String[] wanted = {
                "sophisticatedbackpacks:netherite_backpack",   // tous les emplacements
                "actuallyadditions:crafter_on_a_stick",        // l'etabli de poche
        };
        for (String id : wanted) {
            net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getOptional(net.minecraft.resources.ResourceLocation.parse(id))
                    .filter(item -> item != net.minecraft.world.item.Items.AIR)
                    .ifPresent(item -> player.getInventory().add(new ItemStack(item)));
        }
    }

    /** Pose quand un joueur a recu son kit : il ne le recevra plus jamais a la place de ses affaires. */
    private static final String KIT = "emeraldweapons_kit";

    /**
     * Fer complet, bouclier, epee : assez pour tenir, pas pour se croire invincible.
     *
     * UNE SEULE FOIS PAR JOUEUR ET PAR MONDE (cahier §127). Le kit vidait l'inventaire a chaque depart, et a chaque reconnexion
     * pendant le siege du village : apres une defaite, armes, runes et ameliorations disparaissaient, alors que « on garde TOUT »
     * est la regle du Defi. Un joueur qui revient garde tout ; on ne lui donne que ce qui lui manque pour partir.
     */
    public static void equipStarter(ServerPlayer player) {
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        var journey = com.emerald.haven.journey.HavenProgress.peek(player.getUUID());
        boolean veteran = kept.getBoolean(KIT) || journey != null && journey.departures > 1
                || com.emerald.hero.HeroLevel.level(player) > 1;
        kept.putBoolean(KIT, true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        if (veteran) {
            topUp(player);
            return;
        }
        player.getInventory().clearContent();
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                enchanted(player, net.minecraft.world.item.Items.IRON_HELMET,
                        net.minecraft.world.item.enchantment.Enchantments.PROTECTION, 1));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,
                enchanted(player, net.minecraft.world.item.Items.IRON_CHESTPLATE,
                        net.minecraft.world.item.enchantment.Enchantments.PROTECTION, 1));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS,
                enchanted(player, net.minecraft.world.item.Items.IRON_LEGGINGS,
                        net.minecraft.world.item.enchantment.Enchantments.PROTECTION, 1));
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET,
                enchanted(player, net.minecraft.world.item.Items.IRON_BOOTS,
                        net.minecraft.world.item.enchantment.Enchantments.PROTECTION, 1));
        player.getInventory().add(enchanted(player, net.minecraft.world.item.Items.IRON_SWORD,
                net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 1));
        player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.SHIELD));
        player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.BREAD, 16));
        // Rien ne peut etre casse avant le depart : sans de quoi monter, un
        // joueur au pied d'une falaise reste bloque. L'echafaudage sert a ca et
        // a rien d'autre -- il ne se transforme en aucune ressource.
        player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.SCAFFOLDING, 32));
        // LA PIOCHE FAIT PARTIE DU NECESSAIRE.
        //
        // La mine est l'une des trois activites du mode, et l'Arcencium se
        // casse desormais au fer : partir sans pioche fermait cette voie
        // pendant les dix premieres minutes, le temps d'en fabriquer une.
        player.getInventory().add(enchanted(player, net.minecraft.world.item.Items.IRON_PICKAXE,
                net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY, 1));
        player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.TORCH, 32));
        giveComfort(player);
        // LE SAC D'ARCENCIUM, si Sophisticated Backpacks est la. On ne touche
        // a sa classe qu'apres avoir demande : elle importe l'API du sac.
        if (net.neoforged.fml.ModList.get().isLoaded("sophisticatedbackpacks")) {
            ArcenciumBackpack.give(player);
        }
    }

    /** De quoi repartir, sans rien retirer : une arme, une pioche, a manger, de quoi s'eclairer -- seulement si cela manque. */
    private static void topUp(ServerPlayer player) {
        boolean weapon = false;
        boolean pick = false;
        int food = 0;
        int light = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            weapon |= com.emerald.item.GearEligibility.isWeapon(stack);
            pick |= stack.is(net.minecraft.tags.ItemTags.PICKAXES);
            food += stack.has(net.minecraft.core.component.DataComponents.FOOD) ? stack.getCount() : 0;
            light += stack.is(net.minecraft.world.item.Items.TORCH) ? stack.getCount() : 0;
        }
        List<ItemStack> missing = new ArrayList<>();
        if (!weapon) {
            missing.add(new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        }
        if (!pick) {
            missing.add(new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
        }
        if (food < 8) {
            missing.add(new ItemStack(net.minecraft.world.item.Items.BREAD, 16));
        }
        if (light < 16) {
            missing.add(new ItemStack(net.minecraft.world.item.Items.TORCH, 32));
        }
        for (ItemStack stack : missing) {
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
    }

    /** Protection I et Tranchant I, comme prevu au cahier. */
    private static ItemStack enchanted(ServerPlayer player, net.minecraft.world.item.Item item,
                                       net.minecraft.resources.ResourceKey<
                                               net.minecraft.world.item.enchantment.Enchantment> key,
                                       int level) {
        return enchant(player, new ItemStack(item), key, level);
    }

    /** Pose un enchantement sur une pile existante, en resolvant son registre. */
    private static ItemStack enchant(ServerPlayer player, ItemStack stack,
                                     net.minecraft.resources.ResourceKey<
                                             net.minecraft.world.item.enchantment.Enchantment> key,
                                     int level) {
        player.level().registryAccess()
                .lookup(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .flatMap(registry -> registry.get(key))
                .ifPresent(holder -> stack.enchant(holder, level));
        return stack;
    }

    // ----------------------------------------------------- la Lame du Serment

    /** Le retrait de la lame : c'est ici, et nulle part ailleurs, que la partie commence. */
    public static void pullOathBlade(Level world, BlockPos pos, Player player) {
        if (!(world instanceof ServerLevel level)) {
            return;
        }
        GameState state = GameState.get(level);
        if (state.status() != GameState.Status.LOBBY
                && state.status() != GameState.Status.PROLOGUE) {
            return;
        }
        // LE REGIME SE CHOISIT AVANT DE TIRER LA LAME, JAMAIS APRES.
        //
        // La lame refuse de venir tant que personne n'a tranche. Un choix par
        // defaut aurait suffi -- mais lancer par megarde un chronometre de
        // quatre-vingt-dix minutes sur un monde qu'on voulait habiter est
        // exactement le genre d'erreur qu'on ne peut plus defaire.
        if (!ModeChoice.ready(level, player)) {
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        player.getInventory().add(new ItemStack(ModItems.OATH_BLADE.get()));

        lendCeremonialArms(level, player);
        seedElements(level);

        // le Serment lie toute l'equipe, pas seulement celui qui a tire la lame
        for (ServerPlayer other : level.players()) {
            other.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.DAMAGE_BOOST, 40 * 20, 0));
            other.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 40 * 20, 0));
        }

        level.playSound(null, pos, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.2F, 0.8F);
        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.0,
                pos.getZ() + 0.5, 60, 0.5, 1.0, 0.5, 0.25);
        announce(level, "game.emeraldweapons.blade_pulled",
                "game.emeraldweapons.blade_pulled.sub", 0xFFD36B);

        // TIRER LA LAME RALLUME LE MODE.
        //
        // Le tick du prologue est garde derriere ModeSwitch, pour qu'on puisse
        // batir et essayer en paix. Mais un mode coupe et oublie -- ce qui
        // arrive apres une seance de mise au point -- laissait la partie
        // s'ouvrir en apparence : la banniere s'affichait, les villageois
        // etaient la, et pas une vague ne venait. On cherchait alors un bug
        // dans le siege, qui n'avait simplement jamais tourne.
        //
        // Tirer la Lame du Serment EST la demande d'une partie. Le commutateur
        // suit, et on le dit.
        if (ModeSwitch.off()) {
            ModeSwitch.set(level, true);
            for (ServerPlayer any : level.players()) {
                any.sendSystemMessage(Component.translatable(
                                "game.emeraldweapons.mode_rearmed")
                        .withStyle(ChatFormatting.YELLOW));
            }
        }

        state.beginPrologue();
        surroundWithVillagers(level, pos);
        setGolemsAside(level, pos);
        prologue = new Siege(level, pos, 1, PROLOGUE_WAVES,
                Component.translatable("game.emeraldweapons.siege.village"),
                BossEvent.BossBarColor.RED, Siege.Failure.VILLAGERS);
    }

    /**
     * Le village est tenu : la lame se dissout et devient les trois ancres.
     *
     * Enchainer les deux moments plutot que les juxtaposer -- la lame ne
     * disparait pas, elle donne naissance a l'objectif suivant.
     */
    /** Ouvre la partie sans passer par le prologue : reserve aux essais (`/arcencium open`). */
    public static void openNow(ServerLevel level) {
        GameState state = GameState.get(level);
        if (state.status() == GameState.Status.RUNNING) {
            return;
        }
        prologue = null;
        openTheGame(level, state.village());
    }

    private static void openTheGame(ServerLevel level, BlockPos center) {
        GameState state = GameState.get(level);
        dissolveCeremonial(level);
        returnGolems(level, center);
        level.sendParticles(ParticleTypes.END_ROD, center.getX() + 0.5, center.getY() + 1.0,
                center.getZ() + 0.5, 120, 1.0, 1.5, 1.0, 0.5);
        level.playSound(null, center, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.4F, 0.9F);

        // TROIS SANCTUAIRES, et non trois blocs.
        //
        // Une ancre posee nue dans un champ ne se defend pas : on arrivait, on
        // la nourrissait, on repartait. Tout ce qu'on a bati -- la muraille,
        // les tours, la pyramide, le tombeau et ses cinq sceaux -- n'existait
        // que par une commande de test, c'est-a-dire pour personne.
        //
        // Chaque site en recoit donc un, et le PALIER suit l'ordre : la
        // premiere ancre paie moyennement, la troisieme doit armer pour le
        // boss. C'est la meme echelle que les tables de butin.
        // ON MET LES TROIS SANCTUAIRES EN FILE, on ne les batit pas ici.
        //
        // Chacun pose des centaines de milliers de blocs. Les enchainer dans le
        // tick qui valide la mission figeait le serveur plusieurs secondes au
        // pire moment : le joueur venait d'abattre la derniere vague et voyait
        // le jeu se bloquer, sans savoir s'il avait gagne. La recompense
        // arrivait apres une panne apparente.
        //
        // Un par seconde, donc. L'annonce part tout de suite, les monuments se
        // dressent a quatre cent cinquante blocs de la ou personne ne regarde,
        // et l'ancre de chacun rejoint la liste des qu'il est debout.
        pending.clear();
        pending.addAll(state.anchors());
        state.begin(level);
        // la premiere meteo de la partie sera l'Aurore : elle apprend le mode
        com.emerald.weather.WeatherManager.resetSchedule();
        announce(level, "game.emeraldweapons.anchors_risen",
                "game.emeraldweapons.anchors_risen.sub", 0x9CE8FF);
        announceLandmarks(level, center);
        // LA PREMIERE FORGE : de quoi faire une fois chacun des trois gestes du
        // mode, et l'atelier enfin visible. Voir FirstForge.
        FirstForge.award(level, center);
    }

    /**
     * LE CYCLE SUIVANT DU MONDE OUVERT : trois sanctuaires de plus, ailleurs.
     *
     * Les precedents restent ou ils sont. Ce sont des ruines qu'on a prises, et
     * les effacer volerait au joueur la trace de ce qu'il a fait -- c'est meme
     * l'un des interets du monde ouvert : la carte se couvre de sanctuaires
     * morts. La rosace tourne d'un cran et s'ecarte d'un cycle a l'autre pour
     * qu'aucun nouveau site ne retombe sur un ancien.
     */
    public static void raiseNextCycle(ServerLevel level) {
        GameState state = GameState.get(level);
        if (state.timed() || state.status() != GameState.Status.RUNNING) {
            return;
        }
        BlockPos village = state.village();
        if (village.equals(BlockPos.ZERO)) {
            return;
        }
        state.nextCycle();
        // les registres sont VOLATILS mais cumulatifs : sans ce nettoyage, les
        // sceaux du cycle precedent reclameraient encore leur ancre disparue
        SanctuarySeals.clearAll();
        SanctuaryMist.clearAll();
        Finale.clear();

        int distance = GameState.ANCHOR_DISTANCE + Math.min(3, state.cycle() - 1) * 60;
        List<BlockPos> anchors = ring(level, village, distance);
        state.setAnchors(anchors);
        state.assignThemes(level.random);
        pending.clear();
        pending.addAll(anchors);
        announce(level, Component.translatable("game.emeraldweapons.cycle.next", state.cycle())
                        .withStyle(style -> style.withColor(0x9CE8FF)),
                Component.translatable("game.emeraldweapons.cycle.next.sub")
                        .withStyle(ChatFormatting.GRAY));
        org.slf4j.LoggerFactory.getLogger(EmeraldWeaponsMod.MODID).info(
                "Monde ouvert : cycle {} ouvert, sanctuaires en {}", state.cycle(), anchors);
    }

    /**
     * CE QU'UNE PARTIE REPRISE DOIT RETROUVER.
     *
     * LE CHRONOMETRE SE GARDE TOUT SEUL : il se compte en tics de MONDE, qui ne
     * courent pas pendant que le jeu est ferme. On revient a la seconde exacte
     * ou l'on est parti, sans rien faire pour cela -- c'etait deja le cas.
     *
     * Deux choses, en revanche, ne vivaient qu'en memoire vive et disparaissaient
     * a la fermeture :
     *
     *  - LE SIEGE DU VILLAGE. Quitter pendant le prologue laissait la partie en
     *    PROLOGUE sans aucune vague : la lame retiree, le joueur confine au
     *    village, et plus rien qui puisse arriver. Une partie perdue pour de
     *    bon, et pas par le jeu. Il reprend, depuis sa premiere vague -- on ne
     *    sait pas ou il en etait, et redemander trois vagues vaut mieux que
     *    rendre la partie impossible ;
     *  - LES SANCTUAIRES EN ATTENTE. Quitter pendant qu'ils se dressent
     *    laissait des ancres annoncees a l'interface et RIEN sur le terrain.
     *    On regarde donc chaque ancre : si son bloc n'est pas la, le chantier
     *    retourne dans la file.
     */
    public static void resume(ServerLevel level) {
        GameState state = GameState.get(level);
        if (state.status() == GameState.Status.PROLOGUE && prologue == null) {
            BlockPos center = state.village();
            if (!center.equals(BlockPos.ZERO)) {
                surroundWithVillagers(level, center);
                setGolemsAside(level, center);
                prologue = new Siege(level, center, 1, PROLOGUE_WAVES,
                        Component.translatable("game.emeraldweapons.siege.village"),
                        BossEvent.BossBarColor.RED, Siege.Failure.VILLAGERS);
                for (ServerPlayer player : level.players()) {
                    player.sendSystemMessage(Component.translatable(
                                    "game.emeraldweapons.resume.prologue")
                            .withStyle(ChatFormatting.YELLOW));
                }
                org.slf4j.LoggerFactory.getLogger(EmeraldWeaponsMod.MODID).info(
                        "Partie reprise : le siege du village repart en {}", center);
            }
        }
        if (state.status() != GameState.Status.RUNNING) {
            return;
        }
        // LES TOMBEAUX D'ABORD : leurs sceaux se relisent depuis le journal de
        // bord, sans quoi un sanctuaire bati la veille n'a plus de serrure.
        SanctuarySeals.restore(level);
        int missing = 0;
        for (BlockPos anchor : state.anchors()) {
            // ET SURTOUT PAS CE QUI EST DEJA BATI. Le bloc d'ancre absent ne
            // veut pas dire « chantier inacheve » : une ancre activee n'en est
            // plus une, un joueur peut l'avoir cassee, et sa pose peut avoir
            // echoue. Dans ce dernier cas la position retenue est le FAITE de
            // la pyramide, si bien que chaque ouverture du monde rebatissait un
            // sanctuaire entier quarante blocs plus haut que le precedent --
            // jusqu'au plafond du monde, ou plus rien ne tient.
            if (state.wasBuilt(anchor) || state.isActivated(anchor)) {
                continue;
            }
            if (!level.getBlockState(anchor).is(ModBlocks.PRISMATIC_ANCHOR.get())
                    && !pending.contains(anchor) && !anchor.equals(siteAt)) {
                pending.add(anchor);
                missing++;
            }
        }
        if (missing > 0) {
            org.slf4j.LoggerFactory.getLogger(EmeraldWeaponsMod.MODID).info(
                    "Partie reprise : {} sanctuaire(s) a rebatir", missing);
        }
    }

    // ------------------------------------------------------------ les ancres

    /** Vrai pendant le siege de cette ancre. */
    public static boolean besieged(BlockPos anchor) {
        return anchorSieges.containsKey(anchor);
    }

    /** Ce que demandera la prochaine ancre, en lingots. */
    public static int anchorCost(GameState state) {
        return ANCHOR_COST[Math.max(1, Math.min(ANCHOR_COST.length, state.nextTier())) - 1];
    }

    public static void describeAnchor(Level world, BlockPos pos, Player player) {
        if (!(world instanceof ServerLevel level)) {
            return;
        }
        GameState state = GameState.get(level);
        if (state.isActivated(pos)) {
            player.displayClientMessage(Component.translatable(
                    "game.emeraldweapons.anchor.held").withStyle(ChatFormatting.AQUA), true);
            return;
        }
        // Les sceaux AVANT le prix.
        //
        // Ce message est celui qu'on lit en s'approchant, main vide, et il ne
        // consultait pas les sceaux : il annoncait un prix en lingots sans dire
        // qu'il faut d'abord reveiller le tombeau. On partait donc chercher
        // huit lingots pour se faire refuser au retour. Une condition qu'on
        // n'annonce qu'au moment de la refuser est une perte de temps offerte.
        int asleep = SanctuarySeals.remaining(level, pos);
        if (asleep > 0) {
            player.displayClientMessage(Component.translatable(
                            "game.emeraldweapons.anchor.sealed", asleep)
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            // et l'on montre ou : refuser sans indiquer, c'est renvoyer errer
            SanctuarySeals.reveal(level, pos, player);
            return;
        }

        int tier = state.nextTier();
        player.displayClientMessage(Component.translatable(
                "game.emeraldweapons.anchor.needs", ANCHOR_COST[tier - 1], tier)
                .withStyle(ChatFormatting.YELLOW), true);
    }

    /** Alimente une ancre en Arcencium. Vrai si le rituel demarre. */
    public static boolean feedAnchor(Level world, BlockPos pos, Player player, ItemStack stack) {
        if (!(world instanceof ServerLevel level)
                || !stack.is(ModItems.ARCENCIUM_INGOT.get())) {
            return false;
        }
        GameState state = GameState.get(level);
        if (state.isActivated(pos) || anchorSieges.containsKey(pos)) {
            return false;
        }
        // Elle refusait SANS RIEN DIRE hors partie.
        //
        // C'est le cas le plus frequent a l'essai : on bâtit un sanctuaire par
        // la commande, mode eteint, et l'on presente ses lingots a une ancre
        // qui ne repondra jamais. Rien a l'ecran, aucune piste -- « je n'arrive
        // pas a activer l'ancre alors que j'ai douze lingots ». Un refus doit
        // toujours se dire.
        // Mode eteint, l'ancre repond quand meme : c'est le bac a sable.
        //
        // Le refus etait juste en partie -- une ancre n'a pas de sens sans
        // chronometre -- mais il rendait le sanctuaire d'essai inutilisable,
        // alors qu'on l'a bâti par commande POUR l'essayer.
        if (ModeSwitch.enabled() && state.status() != GameState.Status.RUNNING) {
            player.displayClientMessage(Component.translatable(
                            "game.emeraldweapons.anchor.no_game")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        // Les sceaux d'abord.
        //
        // C'est ce qui rend l'interieur de la pyramide obligatoire : sans cette
        // condition, l'escalier exterieur suffisait a tout, et le tombeau ne
        // servait a rien. Le message donne le compte, ce qui enseigne la regle
        // en une fois sans qu'on ait a l'expliquer nulle part.
        int asleep = SanctuarySeals.remaining(level, pos);
        if (asleep > 0) {
            player.displayClientMessage(Component.translatable(
                            "game.emeraldweapons.anchor.sealed", asleep)
                    .withStyle(ChatFormatting.RED), true);
            SanctuarySeals.reveal(level, pos, player);
            return false;
        }

        int tier = state.nextTier();
        int cost = ANCHOR_COST[tier - 1];
        if (stack.getCount() < cost) {
            player.displayClientMessage(Component.translatable(
                    "game.emeraldweapons.anchor.needs", cost, tier)
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        stack.shrink(cost);

        state.anchorStarted();
        // la herse tombe : on est enferme avec ce qui arrive, ce qui est tout
        // le propos d'un siege
        SanctuaryGate.closeNearest(level, pos);
        // LES VAGUES DU SANCTUAIRE : les monstres de son theme, au palier du rang de prise
        anchorSieges.put(pos, new Siege(level, pos, tier, WAVES[tier - 1],
                Component.translatable("game.emeraldweapons.siege.anchor", tier),
                tier >= 3 ? BossEvent.BossBarColor.PURPLE : BossEvent.BossBarColor.BLUE,
                Siege.Failure.DEFENDERS).themed(state.themeOf(pos).monsters(tier)));

        level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.2F, 1.0F);
        announce(level, "game.emeraldweapons.ritual_begun",
                "game.emeraldweapons.ritual_begun.sub", 0xFFD36B);
        return true;
    }

    private static void resolveAnchor(ServerLevel level, BlockPos pos, boolean won) {
        SanctuaryGate.openNearest(level, pos);      // gagne ou perdu, on ressort
        GameState state = GameState.get(level);
        state.anchorFinished(pos, won);
        if (!won) {
            // l'Arcencium est perdu : c'est ce qui donne du poids au moment
            announce(level, "game.emeraldweapons.ritual_lost",
                    "game.emeraldweapons.ritual_lost.sub", 0xFF616B);
            return;
        }
        BlockState anchor = level.getBlockState(pos);
        if (anchor.hasProperty(PrismaticAnchorBlock.ACTIVE)) {
            level.setBlockAndUpdate(pos, anchor.setValue(PrismaticAnchorBlock.ACTIVE, true));
        }
        // une ancre tenue devient un point de reapparition
        for (ServerPlayer player : level.players()) {
            player.setRespawnPosition(level.dimension(), pos, 0.0F, true, false);
        }
        level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.4F, 1.2F);
        announce(level, "game.emeraldweapons.anchor_held",
                "game.emeraldweapons.anchor_held.sub", 0x78E8AE);

        // LA VRAIE PAIE DE L'ANCRE.
        //
        // Dix niveaux pour la premiere, douze pour chacune des deux suivantes :
        // trente-quatre en tout, soit le tiers de la progression rendu par les
        // trois sanctuaires. C'est deliberement enorme. Une ancre coute un
        // siege entier ; la recompenser par de l'experience ordinaire, que le
        // joueur venait de toute facon d'amasser en la defendant, ne se
        // remarquerait pas.
        //
        // La montee suit l'ORDRE des prises, pas l'identite du sanctuaire :
        // c'est le nombre d'ancres deja tenues qui compte, de sorte qu'on
        // puisse les prendre dans n'importe quel ordre.
        int held = state.anchorsActive();
        int reward = held <= 1 ? 10 : 12;
        for (ServerPlayer player : level.players()) {
            com.emerald.hero.HeroEvents.awardLevels(player, reward);
            // et parfois une Plume d'ailes (cahier §96) : trois chances sur cent, pour chacun
            if (level.random.nextFloat() < com.emerald.item.SkinFeatherItem.SANCTUARY_CHANCE) {
                com.emerald.item.SkinFeatherItem.reward(player, com.emerald.item.SkinFeatherItem.pickReward(
                        player, level.random), "game.emeraldweapons.wingskin.sanctuary");
            }
        }

        if (state.anchorsActive() >= 3 && state.finale().equals(BlockPos.ZERO)) {
            Finale.begin(level, null, null);
        }
    }

    // ------------------------------------------------------------ les reperes

    /**
     * La Cathedrale et la Citadelle, annoncees des l'ouverture.
     *
     * Elles existaient deja mais restaient introuvables : trois biomes
     * seulement les acceptaient et 96 chunks les separaient, si bien qu'aucune
     * ne tombait dans la zone de jeu. Rapprochees et ouvertes a toutes les
     * terres, elles deviennent ce qu'elles auraient toujours du etre : deux
     * objectifs OPTIONNELS, plus faciles qu'un sanctuaire, et le meilleur
     * rendement en Arcencium du mode. Encore faut-il savoir qu'elles sont la.
     */
    private static void announceLandmarks(ServerLevel level, BlockPos from) {
        hintLandmark(level, from, "arcencium_cathedral", "game.emeraldweapons.landmark.cathedral");
        hintLandmark(level, from, "arcencium_citadel", "game.emeraldweapons.landmark.citadel");
    }

    private static void hintLandmark(ServerLevel level, BlockPos from, String path, String key) {
        var tag = net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.STRUCTURE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                        EmeraldWeaponsMod.MODID, path));
        // recherche courte : le repere est cense etre dans la zone de jeu, pas
        // a l'autre bout du monde -- et un rayon large coute cher en generation
        BlockPos found = level.findNearestMapStructure(tag, from, 6, false);
        if (found == null) {
            return;                        // le relief n'en a pas voulu : on se tait
        }
        double dx = found.getX() - from.getX();
        double dz = found.getZ() - from.getZ();
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.translatable(key,
                            (int) Math.sqrt(dx * dx + dz * dz), Finale.cardinal(dx, dz))
                    .withStyle(ChatFormatting.AQUA));
        }
    }

    // ------------------------------------------------------------- annonces

    /** Titre plein ecran : reserve aux bascules, pour qu'il garde son poids. */
    public static void announce(ServerLevel level, String title, String subtitle, int color) {
        announce(level,
                Component.translatable(title).withStyle(style -> style.withColor(color)),
                Component.translatable(subtitle).withStyle(ChatFormatting.GRAY));
    }

    /** Titre qui reste a l'ecran le temps voulu : les fins de partie se lisent, elles ne clignotent pas. */
    public static void announce(ServerLevel level, String title, String subtitle, int color, int stay) {
        announce(level,
                Component.translatable(title).withStyle(style -> style.withColor(color)),
                Component.translatable(subtitle).withStyle(ChatFormatting.GRAY), stay);
    }

    /** Variante a composants deja construits, pour les titres parametres (meteo). */
    public static void announce(ServerLevel level, Component top, Component bottom) {
        announce(level, top, bottom, 70);
    }

    /** Les durees se fixent AVANT le titre ; les remettre apres ecrasait celles qu'on venait de choisir. */
    public static void announce(ServerLevel level, Component top, Component bottom, int stay) {
        title(level, top, bottom, stay);
        for (ServerPlayer player : level.players()) {
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.MASTER, 0.8F, 1.2F);
        }
    }

    /** Le titre seul, sans clochette : le lever de l'arene a ses propres bruits. */
    public static void title(ServerLevel level, Component top, Component bottom, int stay) {
        for (ServerPlayer player : level.players()) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(10, stay, 20));
            player.connection.send(new ClientboundSetTitleTextPacket(top));
            player.connection.send(new ClientboundSetSubtitleTextPacket(bottom));
        }
    }

    /** Abandonne tout siege en cours : arret de partie, ou rechargement du monde. */
    public static void clear() {
        Finale.clear();
        site = null;                      // un chantier abandonne ne reprend pas
        siteAt = BlockPos.ZERO;
        if (prologue != null) {
            prologue.cancel();
            prologue = null;
        }
        anchorSieges.values().forEach(Siege::cancel);
        anchorSieges.clear();
    }

    /**
     * Donne a chacun un element de depart, tire au sort.
     *
     * ON NE LAISSE PERSONNE CHOISIR AU LANCEMENT, et c'est le point. Un menu de
     * choix au depart demanderait de decider avant d'avoir vu quoi que ce soit
     * du bestiaire ; un tirage impose un point de vue, et c'est en decouvrant
     * ce qu'on affronte qu'on apprend s'il faut en changer. Le changement, lui,
     * reste libre -- il suffit de trouver une Pierre.
     *
     * ON TIRE SANS REMISE tant qu'il y a moins de joueurs que d'elements : a
     * quatre, chacun en a un different, ce qui donne d'emblee une equipe qui se
     * complete. Le hasard sert a surprendre, pas a donner deux fois la meme
     * chose.
     */
    private static void seedElements(ServerLevel level) {
        java.util.List<com.emerald.element.Element> pool = new java.util.ArrayList<>(
                java.util.List.of(com.emerald.element.Element.EAU,
                        com.emerald.element.Element.FEU,
                        com.emerald.element.Element.LUMIERE,
                        com.emerald.element.Element.OBSCUR));
        java.util.Collections.shuffle(pool, new java.util.Random(level.random.nextLong()));

        int dealt = 0;
        for (ServerPlayer player : level.players()) {
            com.emerald.element.Element given = pool.get(dealt++ % pool.size());
            com.emerald.element.Attunement.set(player, given);
            player.sendSystemMessage(Component.translatable(
                            "element.emeraldweapons.granted", given.label(),
                            given.opposite().label())
                    .withStyle(style -> style.withColor(given.colour())));
            player.connection.send(new ClientboundSetTitleTextPacket(
                    Component.translatable("element.emeraldweapons.granted.title", given.label())
                            .withStyle(style -> style.withColor(given.colour()))));
            player.connection.send(new ClientboundSetSubtitleTextPacket(
                    Component.translatable("element.emeraldweapons.granted.sub")
                            .withStyle(ChatFormatting.GRAY)));
            level.playSound(null, player.blockPosition(),
                    SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.1F);
        }
    }
}
