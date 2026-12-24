package com.emerald.util;

import com.emerald.haven.HavenRules;
import com.emerald.main.EmeraldWeaponsMod;
import com.mojang.datafixers.util.Pair;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * L'automate de photos, pour regarder un terrain avant de le livrer -- INERTE sans
 * EMERALDWEAPONS_PHOTOS.
 *
 * « Regarder avant de livrer » : deux ports corriges sur des chiffres sont restes
 * casses en jeu. Pour la generation du monde (arbres, biomes), l'image est la seule
 * preuve : l'automate place le joueur dans chaque biome demande, a midi et par temps
 * clair, et le client prend la capture (PhotoClient), dans run/screenshots/.
 *
 * EMERALDWEAPONS_PHOTOS : des prises separees par « ; », chacune « nom@biome » ou
 * « nom@biome@hauteur » (blocs au-dessus du sol, regard plonge d'autant ; 0 par
 * defaut : a hauteur d'homme). EMERALDWEAPONS_PHOTOS_ORIGINE=« x,z » : d'ou chercher
 * les biomes (loin de tout ce qui est explore, pour des troncons neufs).
 *
 * Le joueur passe en chantier (la ville ne le retient pas), le mode Arcencium est
 * eteint (ni meteo ni confinement), et il vole en spectateur pour chaque prise.
 * Toutes les prises faites, le client se ferme.
 *
 * LA VITRINE (« nom@vitrine:face », « nom@vitrine:biais », « nom@vitrine:proche0 »...)
 * montre des BLOCS avant de les poser dans le monde : une estrade de pierre lisse en
 * plein ciel (y = 200, au-dessus du joueur ou de l'origine), les etats de bloc de
 * EMERALDWEAPONS_PHOTOS_VITRINE (« etat|etat|... », en syntaxe de commande, face au
 * nord) poses cote a cote tous les deux blocs, a midi ; la camera les regarde de face,
 * de biais, ou de pres (le bloc numero N) ; « nom@vitrine:face@18000 » la prend a
 * cette heure du jour (la nuit, pour les lueurs). Pour de grands objets (la porte de victoire,
 * trois blocs de large) : EMERALDWEAPONS_PHOTOS_VITRINE_PAS (l'ecart entre deux blocs),
 * _RECUL (la camera recule d'autant de fois) et _HAUTEUR (ou elle vise, en blocs).
 * _MUR=n empile chaque etat n fois (8 au plus) : avec un pas de 1, un vrai pan de mur,
 * ou se voient les raccords et les motifs qui se repetent. « nom@vitrine:plongee » regarde
 * d'en haut, pour les dessus ; _JARDIN=1 plante l'estrade d'herbe et de plantes de Prisme.
 *
 * EN MAIN (« nom@main:premiere », « leve », « face », « face_leve », « inventaire »,
 * « livre ») : l'objet EMERALDWEAPONS_PHOTOS_MAIN (un bouclier dans la main gauche, le
 * reste dans la droite), tenu par le joueur debout sur l'estrade de la vitrine, a midi,
 * INTERFACE VISIBLE (sans elle, le jeu ne dessine pas la main) : a la premiere personne,
 * leve (clic droit tenu), vu de face (troisieme personne), l'inventaire ouvert, ou le
 * livre ouvert (l'agenda de Haven : ses pages du moment).
 *
 * LES PORTES DOREES (« nom@porte:village », « nom@porte:village@18000 » la nuit) : l'Heure
 * Doree se leve pour de vrai (GoldenGate), et la camera cadre l'arche du village, l'atelier
 * derriere elle -- pour voir OU elle se pose, et non plus seulement a quoi elle ressemble.
 *
 * LES SANCTUAIRES (« nom@sanctuaire:givre_vol », « _porte », « _cour », « _tour », cahier §90) :
 * chaque theme demande est bati une fois, par le chantier de la partie (a la tique, pas
 * d'une traite), a cinq cents blocs a l'est du precedent, le spectateur au loin ; puis il
 * vient au-dessus de la cour et l'on attend quarante-cinq secondes (troncons recus, lointains
 * de Distant Horizons refaits) ; la camera le regarde alors d'en haut, depuis la porte sud,
 * depuis la cour, ou au pied de la tour sud-ouest. Mode eteint : la garnison reste a son
 * poste et le spectateur ne la derange pas.
 *
 * L'ARENE DU BOSS (« nom@arene:vol », « sol », « gradins », « lave », cahier §91) : elle
 * se leve pour de vrai a cinq cents blocs a l'est (Finale.begin, avec Ignis), l'arene de
 * Spargus se pose ; puis le spectateur vient au-dessus et l'on attend quarante-cinq secondes,
 * comme pour les sanctuaires. Les vues : d'en haut, depuis le sol face au boss, depuis les
 * gradins, et de pres sur une rigole de lave ; « tailles » et « geants » alignent les boss a
 * cote d'un mannequin de la taille d'un joueur, a leur taille d'origine puis agrandis ;
 * « combat0 », « combat1 »... mettent le vrai joueur, en survie, face a chacun (voir COMBAT).
 * Les vues du §133 : « danger » (en rafale : les dangers du theme eclatent devant la camera), « carte » (l'entree du boss,
 * interface visible), « vrai » (en rafale : le vrai joueur, en survie, le boss au dernier quart de sa vie -- les coups sont
 * comptes puis annules, comme au combat).
 *
 * L'ECLIPSE (« nom@eclipse:portail », « vague », « brume », cahier §88) : l'Eclipse se
 * leve pour de vrai la ou se tient le joueur, un portail s'ouvre a une dizaine de blocs,
 * et la camera le regarde de face (« portail »), puis quand sa vague est sortie
 * (« vague »), puis vers le lointain, ou le brouillard mange tout sauf les fentes rouges
 * des autres portails (« brume »).
 *
 * LES PRISES DE HAVEN (« nom@haven:accueil », « nom@haven:qg ») regardent le parcours
 * du joueur, INTERFACE VISIBLE : titre et barre d'objectif. Les animaux de la ville
 * (« faune_port », « faune_rue », « faune_bassin », « faune_large », « faune_armee ») sont
 * poses devant la camera, interface masquee (HavenFaunaPhotos). Rien n'est prepare -- ni
 * chantier, ni mode eteint : le joueur arrive dans la ville comme n'importe qui.
 * « accueil » attend la premiere arrivee et son titre ; « qg » pose le joueur dans le
 * Hip Hog, face a la borne, et attend que le titre soit parti. Le lot 2 : « envahie »
 * met le joueur au retour de son premier Defi et rouvre la ville (la deuxieme arrivee et
 * son titre) ; « ratelier » le pose devant le comptoir, face au ratelier ; « reprise »
 * lui fait prendre l'arme, meme place (la barre de la reprise) ; « victoire » le pose
 * dans l'overworld, attend que le terrain soit dessine, puis gagne un Defi a six blocs
 * devant lui : la porte de victoire se pose EN DIRECT, comme en partie. Les transports :
 * « arche » le pose dans l'arche ouest (il ressort a l'autre bout de la ville), « portail »
 * sur le plateau du pied de la tour ouest, le regard en haut (il monte a la terrasse) --
 * le vrai client, le vrai declenchement. « camera » le pose, en
 * spectateur et en vision nocturne, a la place et dans l'axe de
 * EMERALDWEAPONS_PHOTOS_CAMERA (« x,y,z,lacet,tangage », en cellules du volume ;
 * plusieurs places separees par « | », prises « camera0 », « camera1 »...), pour
 * regarder un coin sombre de la ville, interface masquee. « porteN » regarde la porte de Jak 3
 * numero N (HavenDoors.defaults : les appartements, le bar, le sas), fermee, de biais ; « _dos »
 * de derriere ; « _mi » la tient ouverte les dernieres tiques, la photo part a mi-course ;
 * « porteN_ouverte » met le vrai joueur debout devant elle, et elle s'ouvre pour lui ;
 * « porte_petite » pose une petite porte sur la rue devant le bar. Il faut un monde ou la
 * ville est posee et le lobby ouvert (EMERALDWEAPONS_PHOTOS_MONDE choisit la sauvegarde
 * du run « photos »).
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class PhotoAutomaton {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmeraldWeaponsMod.MODID);

    public static final String VARIABLE = "EMERALDWEAPONS_PHOTOS";
    private static final String SPEC = Objects.requireNonNullElse(System.getenv(VARIABLE), "").trim();
    private static final String ORIGIN = Objects.requireNonNullElse(System.getenv(VARIABLE + "_ORIGINE"), "").trim();
    private static final String SHOWCASE = Objects.requireNonNullElse(System.getenv(VARIABLE + "_VITRINE"), "").trim();
    /** L'objet des prises en main (« nom@main:vue »). */
    private static final String HELD = Objects.requireNonNullElse(System.getenv(VARIABLE + "_MAIN"), "").trim();
    /** La vue de la prise en main en cours, ou null. */
    @Nullable
    private static volatile String handsView;
    /** La camera libre de Haven : « x,y,z,lacet,tangage » en cellules du volume (prise « nom@haven:camera »). */
    private static final String CAMERA = Objects.requireNonNullElse(System.getenv(VARIABLE + "_CAMERA"), "").trim();
    /** « 0 » : la camera sans vision nocturne, pour juger la lumiere d'un lieu (le bar du Hip Hog, §103). */
    private static final boolean CAMERA_NIGHT = !"0".equals(System.getenv(VARIABLE + "_VISION"));
    /**
     * La vitrine « en direct » (EMERALDWEAPONS_PHOTOS_VITRINE_DIRECT=1) : l'estrade est batie
     * a la premiere prise, les blocs poses a la suivante, le joueur deja la -- comme un
     * portail qui s'ouvre pres de lui en partie, et non comme un troncon qui arrive tout fait.
     */
    private static final boolean SHOWCASE_LIVE = "1".equals(System.getenv(VARIABLE + "_VITRINE_DIRECT"));
    private static boolean showcaseFilled;
    private static boolean stageSeen;
    /** L'ecart entre deux blocs de la vitrine, en blocs. */
    private static final int SHOWCASE_STEP = intEnv(VARIABLE + "_VITRINE_PAS", 2);
    /** La hauteur du mur de la vitrine, en blocs (l'estrade est degagee sur huit). */
    private static final int SHOWCASE_WALL = Math.max(1, Math.min(8, intEnv(VARIABLE + "_VITRINE_MUR", 1)));
    /** La camera de la vitrine recule d'autant de fois. */
    private static final double SHOWCASE_BACK = doubleEnv(VARIABLE + "_VITRINE_RECUL", 1.0);
    /** EMERALDWEAPONS_PHOTOS_VITRINE_JARDIN=1 : l'estrade devient un jardin de Prisme. */
    private static final boolean SHOWCASE_GARDEN = "1".equals(System.getenv(VARIABLE + "_VITRINE_JARDIN"));
    /** Ou vise la camera de la vitrine, en blocs au-dessus de l'estrade. */
    private static final double SHOWCASE_AIM = doubleEnv(VARIABLE + "_VITRINE_HAUTEUR", 0.5);
    /** Les prises de Haven deja preparees (une seule fois chacune). */
    private static final java.util.Set<String> PREPARED = new java.util.HashSet<>();
    /** La prise « victoire » : tiques depuis l'arrivee dans l'overworld, puis depuis la victoire. */
    private static int victoryTicks;
    private static boolean victoryDone;
    /** Le centre de l'estrade de la vitrine, une fois batie. */
    @Nullable
    private static BlockPos stage;
    private static final List<BlockPos> STAGED = new ArrayList<>();
    /**
     * Tiques d'attente apres chaque deplacement, au moins : troncons generes, charges
     * et dessines. La premiere serie, a douze secondes sans autre controle, n'a montre
     * que le ciel et des brins d'herbe flottants : des troncons neufs, avec ces mods, se
     * generent et se dessinent plus lentement. On attend donc aussi que le client ait
     * tout dessine (PhotoClient), deux secondes de suite, une minute au plus.
     */
    private static final int SETTLE = 100;
    private static final int READY_TICKS = 40;
    private static final int MAX_WAIT = 1200;
    private static final int START_DELAY = 200;

    private record Shot(String name, ResourceLocation biome, int height) {
        /** Une prise du parcours de Haven, interface visible. */
        boolean haven() {
            return "haven".equals(this.biome.getNamespace());
        }

        /** Une prise de la vitrine de blocs. */
        boolean showcase() {
            return "vitrine".equals(this.biome.getNamespace());
        }

        /** Les lueurs d'amelioration et de rarete, cote a cote sur des mannequins (cahier §116). */
        boolean glow() {
            return "lueur".equals(this.biome.getNamespace());
        }

        /** Les effets des armes, figes a un age (cahier §120). */
        boolean effect() {
            return "effet".equals(this.biome.getNamespace());
        }

        /** Le sous-sol de l'Aurore : la Chambre, son filon, un passage, un puits (cahier §119). */
        boolean aurore() {
            return "aurore".equals(this.biome.getNamespace());
        }

        /** Une prise d'un objet en main. */
        boolean hands() {
            return "main".equals(this.biome.getNamespace());
        }

        /** Une prise des ailes du joueur, de dos ou en vol (cahier §96). */
        boolean wings() {
            return "ailes".equals(this.biome.getNamespace());
        }

        /** Une prise d'une porte doree posee par le jeu. */
        boolean gate() {
            return "porte".equals(this.biome.getNamespace());
        }

        /** Une prise de l'Eclipse. */
        boolean eclipse() {
            return "eclipse".equals(this.biome.getNamespace());
        }

        /** Une prise de la Battue (« nom@battue:boussole ») : interface visible. */
        boolean battue() {
            return "battue".equals(this.biome.getNamespace());
        }

        /** Une meteo en cours, la ou se tient le joueur (« nom@meteo:orage », « nom@meteo:orage_2 »). */
        boolean weather() {
            return "meteo".equals(this.biome.getNamespace());
        }

        /** Une creature posee seule, de jour, pour juger de sa forme (cahier §108). */
        boolean casting() {
            return "casting".equals(this.biome.getNamespace());
        }

        /** Une prise d'un vehicule de Haven, le joueur au volant (cahier §98). */
        boolean vehicle() {
            return "vehicule".equals(this.biome.getNamespace());
        }

        /**
         * Un ecran du mod ouvert, cahier 111 : l'inventaire d'Arcencium, la Forge, l'Autel,
         * l'Etabli (le nom de la prise commence par « menu_ »).
         */
        boolean screen() {
            return "ecran".equals(this.biome.getNamespace());
        }

        /** Une prise de l'arene du boss, levee pour elle. */
        boolean arena() {
            return "arene".equals(this.biome.getNamespace());
        }

        /** Une prise d'un sanctuaire bati pour elle. */
        boolean sanctuary() {
            return "sanctuaire".equals(this.biome.getNamespace());
        }

        /** Le theme d'une prise de sanctuaire : « givre » dans « givre_vol ». */
        String sanctuaryTheme() {
            String path = this.biome.getPath();
            int cut = path.indexOf('_');
            return cut < 0 ? path : path.substring(0, cut);
        }

        /** Tiques d'attente d'une prise de Haven : le titre visible, ou deja parti ; le bout de la ville, charge. */
        int havenSettle() {
            String path = this.biome.getPath();
            if ("accueil".equals(path) || "envahie".equals(path)) {
                return 30;
            }
            return "arche".equals(path) ? 200 : HAVEN_SETTLE;
        }

        /**
         * Une prise de Haven qui montre l'interface (titre, barre) ; la camera libre, les
         * animaux et les quetes la masquent -- sauf celles des quetes qui montrent justement
         * un ecran ou un compteur (« _ui »).
         */
        boolean havenGui() {
            String path = this.biome.getPath();
            if (path.startsWith("quete_") || path.startsWith("board_")) {
                return path.endsWith("_ui");
            }
            return !path.startsWith("camera") && !path.startsWith("faune_");
        }
    }

    /** Une prise de Haven attend au plus une minute que le joueur soit arrive. */
    private static final int HAVEN_MAX_WAIT = 1200;
    /** Les tiques d'une prise de Haven ordinaire, une fois le joueur place. */
    private static final int HAVEN_SETTLE = 140;
    /** La porte que la prise « _mi » tient ouverte, et la tique d'ou elle la tient. */
    @Nullable
    private static BlockPos heldDoor;
    private static int heldFrom;
    private static int havenWait;
    /** La prise en cours montre l'interface (prises de Haven). */
    private static volatile boolean pendingGui;
    private static volatile int pendingSettle = SETTLE;

    private static final List<Shot> SHOTS = parse();
    private static int index;
    private static int ticks;
    private static volatile int waited;
    private static boolean prepared;
    /** La prise que le client doit faire maintenant, ou null. */
    @Nullable
    private static volatile String pending;
    private static volatile boolean taken;
    private static volatile boolean finished;
    /** Tiques de suite ou le client a dit avoir tout dessine. */
    private static volatile int clientReady;

    private PhotoAutomaton() {
    }

    private static int intEnv(String name, int fallback) {
        try {
            return Integer.parseInt(Objects.requireNonNullElse(System.getenv(name), "").trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static double doubleEnv(String name, double fallback) {
        try {
            return Double.parseDouble(Objects.requireNonNullElse(System.getenv(name), "").trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static boolean enabled() {
        return !SHOTS.isEmpty();
    }

    @Nullable
    public static String pending() {
        return pending;
    }

    /** Le monde a eu le temps de se generer et de se dessiner : le client peut prendre la photo. */
    public static boolean readyToShoot() {
        int ready = pendingGui ? 10 : READY_TICKS;
        return pending != null && waited >= pendingSettle && (clientReady >= ready || waited >= MAX_WAIT);
    }

    /** La vue de la prise en main en cours (« premiere », « leve »...), ou null : pour le client. */
    @Nullable
    public static String handsView() {
        return handsView;
    }

    /** La prise en cours montre-t-elle l'interface (titre, barre d'objectif) ? */
    public static boolean pendingGui() {
        return pendingGui;
    }

    /**
     * Le client attend-il encore avant de prendre la prise d'ecran ? Sans cela il la prend une
     * seconde apres l'ouverture (le livre met le jeu en pause) : avant le remplacement de la ceinture.
     */
    public static boolean holdsScreen() {
        return pending != null && waited < holdUntil;
    }

    /** La prise attend depuis plus d'une minute : le client la fait quand meme. */
    public static boolean overdue() {
        return pending != null && waited >= MAX_WAIT;
    }

    /** Le client dit, a chaque tique, s'il a fini de dessiner le terrain autour de lui. */
    public static void clientTerrain(boolean done) {
        clientReady = done ? clientReady + 1 : 0;
    }

    public static void taken(String name) {
        if (name.equals(pending)) {
            taken = true;
        }
    }

    public static boolean finished() {
        return finished;
    }

    private static List<Shot> parse() {
        List<Shot> out = new ArrayList<>();
        if (SPEC.isEmpty()) {
            return out;
        }
        for (String part : SPEC.split(";")) {
            String[] bits = part.trim().split("@");
            if (bits.length < 2) {
                continue;
            }
            ResourceLocation biome = ResourceLocation.tryParse(bits[1].trim());
            int height = bits.length > 2 ? Integer.parseInt(bits[2].trim()) : 0;
            if (biome != null) {
                out.add(new Shot(bits[0].trim(), biome, height));
            }
        }
        return out;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (SHOTS.isEmpty() || finished) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getPlayerList().getPlayerCount() == 0) {
            return;
        }
        boolean havenNext = index < SHOTS.size() && SHOTS.get(index).haven();
        if (++ticks < START_DELAY && !havenNext) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        ServerLevel overworld = server.overworld();
        if (havenNext && !finished) {
            havenShot(server, player, SHOTS.get(index));
            return;
        }
        if (!prepared) {
            prepared = true;
            HavenRules.setChantier(player, true);
            run(server, "arcencium mode off");
            run(server, "gamerule doDaylightCycle false");
            run(server, "gamerule doWeatherCycle false");
            run(server, "time set 6000");
            run(server, "weather clear 1000000");
            LOGGER.info("photos : {} prises, depuis {}", SHOTS.size(), ORIGIN.isEmpty() ? "le joueur" : ORIGIN);
        }
        if (index >= SHOTS.size()) {
            finished = true;
            LOGGER.info("photos : toutes les prises sont faites, fermeture");
            return;
        }
        Shot shot = SHOTS.get(index);
        if (pending == null && shot.sanctuary() && !sanctuaryBuilt(overworld, player, shot)) {
            return;                       // le chantier avance ; la prise attend qu'il soit fini
        }
        if (pending == null && shot.arena() && !arenaRaised(overworld, player)) {
            return;                       // l'arene se pose ; la prise attend
        }
        if (pending == null) {
            if (!place(server, overworld, player, shot)) {
                LOGGER.warn("photos : biome {} introuvable, prise {} sautee", shot.biome(), shot.name());
                index++;
                return;
            }
            pending = shot.name();
            taken = false;
            waited = 0;
            clientReady = 0;
            return;
        }
        // on laisse le monde se generer et se dessiner, puis le client prend la photo
        ++waited;
        if (effectStep != null) {
            effectStep.accept(waited);
        }
        if (shot.weather() && waited >= pendingSettle - 40 && !shot.biome().getPath().endsWith("_nether")) {
            // une creature collee a l'objectif ne laisse rien voir du ciel
            overworld.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, player.getBoundingBox().inflate(16.0, 24.0, 16.0))
                    .forEach(net.minecraft.world.entity.Entity::discard);
        }
        if (shot.wings() && handsView != null && handsView.startsWith("vol")) {
            orbit(player);
        }
        if (beltSwapAt > 0) {
            beltSteps(player);
        }
        if (quickView != null && waited == holdUntil - 5) {
            quickReport(player);
        }
        if (explosionTarget != null && burstStarted) {
            com.emerald.jak.vehicle.VehicleDamage.damage(explosionTarget, com.emerald.jak.vehicle.VehicleDamage.NOVA);
            explosionTarget = null;
        }
        if (waited >= pendingSettle && taken) {
            if (shot.arena() && shot.biome().getPath().startsWith("combat")) {
                combatReport(shot);
                pendingSettle = SETTLE;
            }
            if (shot.arena() && shot.biome().getPath().startsWith("vrai")) {
                LOGGER.info("photos : {} coups recus et annules, {} points de vie ; le joueur en {}", combatHits, combatDamage, player.position());
                pendingSettle = SETTLE;
                // hors d'atteinte avant qu'un coup compte pour de bon : le monde se rouvrait sur l'ecran de mort
                player.setGameMode(GameType.SPECTATOR);
                player.setHealth(player.getMaxHealth());
                combatActive = false;
            }
            LOGGER.info("photos : prise {} faite apres {} tiques, a {} images par seconde{}", shot.name(), waited,
                    net.minecraft.client.Minecraft.getInstance().getFps(), waited >= MAX_WAIT ? " (terrain pas entierement dessine)" : "");
            pending = null;
            pendingGui = false;
            effectStep = null;
            com.emerald.fx.WeaponFx.photoAge = -1;
            holdUntil = 0;
            handsView = null;
            index++;
        }
    }

    /** Le jardin de la vitrine : herbe de Prisme en deux niveaux, plantes au hasard (le meme), un arbre. */
    private static void plantGarden(ServerLevel level, BlockPos center) {
        BlockState grass = com.emerald.block.ModBlocks.PRISMATIC_GRASS_BLOCK.get().defaultBlockState();
        BlockState leaves = com.emerald.block.ModBlocks.PRISM_LEAVES.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
        java.util.Random dice = new java.util.Random(11);
        for (int x = -7; x <= 7; x++) {
            for (int z = -5; z <= 4; z++) {
                int ground = z >= 1 ? 1 : 0;
                level.setBlock(center.offset(x, -1, z), grass, 3);
                if (ground == 1) {
                    level.setBlock(center.offset(x, 0, z), grass, 3);
                }
                int roll = dice.nextInt(12);
                BlockState plant = roll < 5 ? com.emerald.block.ModBlocks.PRISM_TUFT.get().defaultBlockState()
                        : roll == 5 ? com.emerald.block.ModBlocks.PRISM_BLOOM.get().defaultBlockState()
                        : roll == 6 && z % 2 == 0 ? com.emerald.block.ModBlocks.PRISM_SAPLING.get().defaultBlockState() : null;
                if (plant != null) {
                    level.setBlock(center.offset(x, ground, z), plant, 3);
                }
            }
        }
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = 4; y <= 6; y++) {
                    if (y < 6 || Math.abs(x) + Math.abs(z) < 3) {
                        level.setBlock(center.offset(x - 3, y, z + 2), leaves, 3);
                    }
                }
            }
        }
        for (int y = 1; y <= 5; y++) {
            level.setBlock(center.offset(-3, y, 2), com.emerald.block.ModBlocks.PRISM_LOG.get().defaultBlockState(), 3);
        }
    }

    /**
     * La vitrine : l'estrade batie une fois, puis la camera placee pour la prise -- de
     * face, de biais, ou de pres du bloc numero N (« proche2 »).
     */
    private static boolean placeShowcase(ServerLevel level, ServerPlayer player, Shot shot) {
        // l'heure de la prise : midi, ou celle qu'elle demande
        run(level.getServer(), "time set " + (shot.height() > 0 ? shot.height() : 6000));
        if (stage == null) {
            BlockPos from = player.blockPosition();
            if (!ORIGIN.isEmpty()) {
                String[] xz = ORIGIN.split(",");
                from = new BlockPos(Integer.parseInt(xz[0].trim()), 64, Integer.parseInt(xz[1].trim()));
            }
            BlockPos center = new BlockPos(from.getX(), 200, from.getZ());
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    level.getChunk((center.getX() >> 4) + dx, (center.getZ() >> 4) + dz);
                }
            }
            for (int x = -7; x <= 7; x++) {
                for (int z = -5; z <= 4; z++) {
                    level.setBlock(center.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    for (int y = 0; y <= 7; y++) {
                        level.setBlock(center.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
            stage = center;
            LOGGER.info("photos : estrade batie en {}", center.toShortString());
        }
        // les blocs : tout de suite, ou a la prise suivante si la vitrine est « en direct »
        boolean firstCall = !showcaseFilled && STAGED.isEmpty() && !stageSeen;
        stageSeen = true;
        if (!showcaseFilled && !(SHOWCASE_LIVE && firstCall)) {
            showcaseFilled = true;
            BlockPos center = stage;
            String[] states = SHOWCASE.isEmpty() ? new String[0] : SHOWCASE.split("\\|");
            for (int i = 0; i < states.length; i++) {
                BlockPos at = center.offset((int) Math.round((i - (states.length - 1) / 2.0) * SHOWCASE_STEP), 0, 0);
                try {
                    BlockState state = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(),
                            states[i].trim(), false).blockState();
                    for (int y = 0; y < SHOWCASE_WALL; y++) {
                        level.setBlock(at.above(y), state, 3);
                    }
                    STAGED.add(at);
                } catch (Exception e) {
                    LOGGER.warn("photos : vitrine, etat illisible « {} » : {}", states[i], e.getMessage());
                }
            }
            if (SHOWCASE_GARDEN) {
                plantGarden(level, center);
            }
            LOGGER.info("photos : vitrine garnie en {}, {} bloc(s){}", center.toShortString(), STAGED.size(),
                    SHOWCASE_LIVE ? ", en direct" : "");
        }
        double cx = stage.getX() + 0.5;
        double cy = stage.getY();
        double cz = stage.getZ() + 0.5;
        String view = shot.biome().getPath();
        double ex;
        double ey;
        double ez;
        double tx = cx;
        double ty = cy + SHOWCASE_AIM;
        double tz = cz;
        double k = SHOWCASE_BACK;
        if (view.startsWith("proche") && !STAGED.isEmpty()) {
            int n = Math.max(0, Math.min(STAGED.size() - 1, Integer.parseInt(view.substring(6).isEmpty() ? "0" : view.substring(6))));
            BlockPos at = STAGED.get(n);
            tx = at.getX() + 0.5;
            ty = cy + SHOWCASE_AIM + 0.05;
            ex = tx + 0.8 * k;
            ey = ty + 0.5 * k;
            ez = cz - 1.6 * k;
        } else if ("plongee".equals(view)) {
            ex = cx;
            ey = ty + 2.6 * k;
            ez = cz - 2.2 * k;
        } else if ("biais".equals(view)) {
            ex = cx + 2.8 * k;
            ey = ty + 1.0 * k;
            ez = cz - 3.0 * k;
        } else {
            ex = cx;
            ey = ty + 0.5 * k;
            ez = cz - 3.8 * k;
        }
        double dx = tx - ex;
        double dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(ty - ey, Math.sqrt(dx * dx + dz * dz)));
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, ex, ey - player.getEyeHeight(), ez, yaw, pitch);
        List<String> staged = new ArrayList<>();
        for (BlockPos at : STAGED) {
            staged.add(at.toShortString() + " " + level.getBlockState(at) + (level.getBlockEntity(at) == null ? "" : " +entite"));
        }
        LOGGER.info("photos : {} (vitrine, {}) camera {} {} {} ; blocs {}", shot.name(), view,
                Math.round(ex * 10) / 10.0, Math.round(ey * 10) / 10.0, Math.round(ez * 10) / 10.0, staged);
        return true;
    }

    /**
     * Une prise en main : le joueur debout au centre de l'estrade (batie par la vitrine),
     * regard au nord, en survie ; l'objet dans la bonne main. Pour « livre », l'agenda de
     * Haven s'ouvre (ses pages du moment) ; le client fait le reste (camera, clic tenu,
     * inventaire).
     */
    /**
     * L'INVENTAIRE D'ARCENCIUM ET LES POSTES (cahier 111) : le joueur equipe, le Sac d'Arcencium
     * garni, une boite de Shulker dans la barre (le second onglet), puis l'ecran ouvert par le
     * serveur : « inventaire », « inventaire_bas » (le sac defile jusqu'en bas),
     * « inventaire_boite » (le second onglet), « forge », « autel », « etabli ».
     */
    private static boolean placeScreen(ServerLevel level, ServerPlayer player, Shot shot) {
        if (stage == null) {
            placeShowcase(level, player, new Shot(shot.name(), ResourceLocation.fromNamespaceAndPath("vitrine", "face"), 0));
        }
        String view = shot.biome().getPath();
        if (PREPARED.add(shot.name())) {
            player.closeContainer();
            player.setGameMode(GameType.SURVIVAL);
            player.getAbilities().invulnerable = true;
            player.onUpdateAbilities();
            player.teleportTo(level, stage.getX() + 0.5, stage.getY(), stage.getZ() - 2.5, 180.0F, 8.0F);
            screenKit(player);
            if (view.endsWith("_aide")) {
                // un seul sac : le panneau montre sa ligne d'aide, qui dit la touche pour ranger
                player.getInventory().setItem(8, net.minecraft.world.item.ItemStack.EMPTY);
            }
            net.minecraft.world.inventory.ContainerLevelAccess none = net.minecraft.world.inventory.ContainerLevelAccess.NULL;
            if (view.startsWith("forge")) {
                player.getInventory().selected = 0;      // l'epee en main monte d'elle-meme sur la forge
                player.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, p) ->
                        new com.emerald.menu.ArcenciumForgeMenu(id, inventory, none), com.emerald.block.ArcenciumForgeBlock.TITLE));
            } else if (view.startsWith("pari")) {
                // « pari » : au hasard, une mise posee ; « pari_vise » : une apparence visee
                com.emerald.specialization.SpecializationStore.get(player.getUUID()).unlocked.clear();
                com.emerald.specialization.SpecializationStore.get(player.getUUID()).luck = 12;
                com.emerald.specialization.Specialization.set(player, 16, com.emerald.specialization.WingSkin.BRAISE);
                player.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, p) -> new com.emerald.menu.WingWagerMenu(id, inventory),
                        net.minecraft.network.chat.Component.translatable("wager.emeraldweapons.title")));
                player.containerMenu.getSlot(0).set(new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_INGOT.get(), 9));
                player.containerMenu.getSlot(1).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 12));
                player.containerMenu.clickMenuButton(player, view.endsWith("_vise") ? com.emerald.specialization.WingSkin.PAPILLON.ordinal()
                        : com.emerald.menu.WingWagerMenu.RANDOM);
            } else if (view.startsWith("autel")) {
                player.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, p) ->
                        new com.emerald.menu.SpecializationAltarMenu(id, inventory, none),
                        com.emerald.block.SpecializationAltarBlock.TITLE));
            } else if (view.startsWith("etabli")) {
                player.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, p) ->
                        new com.emerald.menu.SocketBenchMenu(id, inventory, none), com.emerald.block.SocketBenchBlock.TITLE));
            } else if (view.startsWith("coffre")) {
                net.minecraft.world.SimpleContainer loot = lootChest();
                player.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, p) ->
                        net.minecraft.world.inventory.ChestMenu.threeRows(id, inventory, loot),
                        net.minecraft.network.chat.Component.translatable("container.chest")));
            } else {
                com.emerald.menu.ArcInventoryMenu.open(player);
            }
            if (view.endsWith("_alt") || view.endsWith("_suppr") || view.endsWith("_touche")) {
                // le client rejoue le geste a sa dixieme tique d'ecran (PhotoClient) ; la prise attend.
                // « _touche » : les commandes changees, puis remises, pendant une trentaine de tiques
                quickView = view;
                holdUntil = view.endsWith("_touche") ? 80 : 60;
            }
            if (view.contains("_ceinture")) {
                // la ceinture de cuir de Relics d'abord (elle ajoute des charmes) ; remplacee plus tard,
                // ecran ouvert (beltSteps) -- « _ceinture » montre les ceintures, « _ceinture_charmes » le bas
                BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("relics:leather_belt")).ifPresent(item -> {
                    com.emerald.item.CuriosStash.unequip(player, item);
                    com.emerald.item.CuriosStash.equip(player, "belt", new net.minecraft.world.item.ItemStack(item));
                });
                BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("artifacts:warp_drive"))
                        .ifPresent(item -> com.emerald.item.CuriosStash.unequip(player, item));
                beltSwapAt = 50;
                beltView = view.endsWith("_ceinture") ? "belt" : null;
                holdUntil = beltSwapAt + 20;
            }
            if (player.containerMenu instanceof com.emerald.menu.bag.BagMenu menu) {
                if (view.endsWith("_bas")) {
                    menu.clickMenuButton(player, com.emerald.menu.bag.BagPanel.BUTTON_ROW + 99);
                }
                if (view.endsWith("_boite")) {
                    menu.clickMenuButton(player, com.emerald.menu.bag.BagPanel.BUTTON_TAB + 1);
                }
                if (view.endsWith("_artefacts")) {
                    menu.clickMenuButton(player, com.emerald.menu.curio.CurioPanel.BUTTON_ROW + 99);
                }
                menu.broadcastChanges();
            }
            LOGGER.info("photos : {} (ecran {}, menu {})", shot.name(), view, player.containerMenu.getClass().getSimpleName());
        }
        handsView = null;
        pendingGui = true;
        return true;
    }

    /** L'equipement des prises d'ecran : armure, bouclier, barre, inventaire, un sac garni. */
    private static void screenKit(ServerPlayer player) {
        net.minecraft.world.entity.player.Inventory inv = player.getInventory();
        inv.clearContent();
        inv.setItem(39, new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_HELMET.get()));
        inv.setItem(38, new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_CHESTPLATE.get()));
        inv.setItem(37, new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_LEGGINGS.get()));
        inv.setItem(36, new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_BOOTS.get()));
        inv.setItem(40, new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_SHIELD.get()));
        inv.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
        inv.setItem(1, new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_BOW.get()));
        inv.setItem(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 24));
        inv.setItem(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 64));
        inv.setItem(4, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
        net.minecraft.world.item.ItemStack box = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CYAN_SHULKER_BOX);
        box.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 64),
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GLASS, 32),
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LANTERN, 12))));
        inv.setItem(8, box);
        inv.setItem(9, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
        inv.setItem(10, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 40));
        inv.setItem(13, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COOKED_BEEF, 16));
        inv.setItem(20, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
        if (!net.neoforged.fml.ModList.get().isLoaded("curios")) {
            return;
        }
        // quelques artefacts dans leurs cases, si le mod est la
        for (String[] curio : new String[][]{{"necklace", "artifacts:lucky_scarf"}, {"belt", "artifacts:cloud_in_a_bottle"},
                {"feet", "artifacts:running_shoes"}, {"hands", "artifacts:power_glove"}}) {
            BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(curio[1])).ifPresent(item -> {
                // une seule piece : avec des cases en plus, chaque prise en ajoutait une (trois echarpes)
                com.emerald.item.CuriosStash.unequip(player, item);
                com.emerald.item.CuriosStash.equip(player, curio[0], new net.minecraft.world.item.ItemStack(item));
            });
        }
        if (!com.emerald.game.ArcenciumBackpack.available()) {
            return;
        }
        List<com.emerald.menu.bag.Bag> bags = com.emerald.menu.bag.Bags.scan(player, 4);
        com.emerald.menu.bag.Bag bag = null;
        for (com.emerald.menu.bag.Bag candidate : bags) {
            if (candidate.size() > 27) {
                bag = candidate;
                break;
            }
        }
        if (bag == null) {
            com.emerald.item.CuriosStash.equip(player, "back", com.emerald.game.ArcenciumBackpack.make());
            bag = com.emerald.menu.bag.Bags.scan(player, 4).get(0);
        }
        for (int slot = 0; slot < bag.size(); slot++) {
            bag.set(slot, net.minecraft.world.item.ItemStack.EMPTY);
        }
        Object[][] contents = {
                {net.minecraft.world.item.Items.IRON_INGOT, 256}, {net.minecraft.world.item.Items.IRON_INGOT, 44},
                {net.minecraft.world.item.Items.GOLD_INGOT, 120}, {net.minecraft.world.item.Items.DIAMOND, 21},
                {com.emerald.item.ModItems.ARCENCIUM_INGOT.get(), 9}, {com.emerald.item.ModItems.FORGE_STONE.get(), 6},
                {com.emerald.item.ModItems.ARCENCIUM_FEATHER.get(), 14}, {com.emerald.item.ModItems.FATE_SHARD.get(), 5},
                {net.minecraft.world.item.Items.ARROW, 180}, {net.minecraft.world.item.Items.COAL, 90},
                {net.minecraft.world.item.Items.RAW_IRON, 38}, {net.minecraft.world.item.Items.EMERALD, 47},
                {net.minecraft.world.item.Items.ROTTEN_FLESH, 12}, {net.minecraft.world.item.Items.COOKED_PORKCHOP, 30},
                {net.minecraft.world.item.Items.IRON_SWORD, 1}, {net.minecraft.world.item.Items.GOLDEN_APPLE, 3},
                {net.minecraft.world.item.Items.REDSTONE, 150}, {net.minecraft.world.item.Items.LAPIS_LAZULI, 64},
                {net.minecraft.world.item.Items.STRING, 22}, {net.minecraft.world.item.Items.BONE, 17},
                {net.minecraft.world.item.Items.ENDER_PEARL, 9}, {net.minecraft.world.item.Items.EXPERIENCE_BOTTLE, 24}};
        int slot = 0;
        for (Object[] entry : contents) {
            bag.set(slot++, new net.minecraft.world.item.ItemStack((net.minecraft.world.item.Item) entry[0], (Integer) entry[1]));
        }
        // le bas du sac : pour la prise defilee
        bag.set(110, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_INGOT, 2));
        bag.set(116, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLAZE_ROD, 11));
        bag.set(119, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TOTEM_OF_UNDYING));
    }

    /**
     * LES LUEURS (cahier §116). « armes_0 » : six mannequins, l'arme de +0 a +5 ; « armes_5 » : de +5
     * a +10. « armures_0 », « armures_5 » : l'armure d'Arcencium, de meme. « raretes » : rang 6, 7, 8,
     * au +0 puis au +10 ; « armures_raretes » : de meme, l'armure. « main_7 », « main_7_8 » : dans la main
     * du joueur, au cran 7, rang 8. L'arme : EMERALDWEAPONS_PHOTOS_MAIN, ou l'epee d'emeraude.
     */
    private static boolean placeGlow(ServerLevel level, ServerPlayer player, Shot shot) {
        if (stage == null) {
            placeShowcase(level, player, new Shot(shot.name(), ResourceLocation.fromNamespaceAndPath("vitrine", "face"), 0));
        }
        run(level.getServer(), "time set " + (shot.height() > 0 ? shot.height() : 13200));
        net.minecraft.world.item.Item weapon = BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                HELD.isEmpty() ? "emeraldweapons:emerald_sword" : HELD));
        String[] parts = shot.biome().getPath().split("_");
        for (net.minecraft.world.entity.Entity old : level.getEntities((net.minecraft.world.entity.Entity) null,
                new net.minecraft.world.phys.AABB(stage).inflate(12), e -> !(e instanceof ServerPlayer))) {
            old.discard();
        }
        if ("main".equals(parts[0])) {
            player.setGameMode(GameType.SURVIVAL);
            player.getAbilities().invulnerable = true;
            player.onUpdateAbilities();
            player.getInventory().selected = 0;
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, glowing(weapon,
                    Integer.parseInt(parts[1]), parts.length > 2 ? Integer.parseInt(parts[2]) : 0));
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            player.teleportTo(level, stage.getX() + 0.5, stage.getY(), stage.getZ() - 2.5, 180.0F, 4.0F);
            handsView = null;
            pendingGui = true;
            return true;
        }
        boolean iron = "fer".equals(parts[0]);
        boolean armour = "armures".equals(parts[0]) || iron;
        if ("glaive".equals(parts[0]) || "arc".equals(parts[0]) || "sceptre".equals(parts[0]) || "bouclier".equals(parts[0])) {
            weapon = ("glaive".equals(parts[0]) ? com.emerald.item.ModItems.ARCENCIUM_GLAIVE.get()
                    : "bouclier".equals(parts[0]) ? com.emerald.item.ModItems.ARCENCIUM_SHIELD.get()
                    : "arc".equals(parts[0]) ? com.emerald.item.ModItems.ARCENCIUM_BOW.get()
                    : com.emerald.item.ModItems.ARCENCIUM_SCEPTER.get());
        }
        boolean ranks = "raretes".equals(parts[parts.length - 1]);
        for (int i = 0; i < 6; i++) {
            int plus = ranks ? (i < 3 ? 0 : 10) : Integer.parseInt(parts[1]) + i;
            int rank = ranks ? 6 + i % 3 : 0;
            net.minecraft.world.entity.decoration.ArmorStand stand = new net.minecraft.world.entity.decoration.ArmorStand(level,
                    stage.getX() + 0.5 - (i - 2.5) * 1.75, stage.getY(), stage.getZ() + 1.5);
            net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
            stand.addAdditionalSaveData(tag);
            tag.putBoolean("ShowArms", true);
            tag.putBoolean("NoBasePlate", true);
            stand.readAdditionalSaveData(tag);
            stand.setNoGravity(true);
            float yaw = armour ? 180.0F : 90.0F;
            stand.setYRot(yaw);
            stand.setYBodyRot(yaw);
            stand.setYHeadRot(yaw);
            if (armour) {
                stand.setRightArmPose(new net.minecraft.core.Rotations(-8.0F, 0.0F, 12.0F));
                stand.setLeftArmPose(new net.minecraft.core.Rotations(-8.0F, 0.0F, -12.0F));
                stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, glowing(iron ? net.minecraft.world.item.Items.IRON_HELMET : com.emerald.item.ModItems.ARCENCIUM_HELMET.get(), plus, rank));
                stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, glowing(iron ? net.minecraft.world.item.Items.DIAMOND_CHESTPLATE : com.emerald.item.ModItems.ARCENCIUM_CHESTPLATE.get(), plus, rank));
                stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, glowing(iron ? net.minecraft.world.item.Items.NETHERITE_LEGGINGS : com.emerald.item.ModItems.ARCENCIUM_LEGGINGS.get(), plus, rank));
                stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, glowing(iron ? net.minecraft.world.item.Items.IRON_BOOTS : com.emerald.item.ModItems.ARCENCIUM_BOOTS.get(), plus, rank));
            } else {
                stand.setRightArmPose(new net.minecraft.core.Rotations(-62.0F, 0.0F, 0.0F));
                stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, glowing(weapon, plus, rank));
            }
            level.addFreshEntity(stand);
        }
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, stage.getX() + 0.5, stage.getY() + 1.35 - player.getEyeHeight(), stage.getZ() - 2.2, 0.0F, 3.0F);
        handsView = null;
        pendingSettle = 70;
        LOGGER.info("photos : {} (lueurs, {})", shot.name(), shot.biome().getPath());
        return true;
    }

    /** Ce que la prise en cours rejoue a chaque tique. */
    @Nullable
    private static java.util.function.IntConsumer effectStep;

    /**
     * LES EFFETS DES ARMES (cahier §120), sur des zombies immobiles. « impact_3_5 » : couleur 3, fige a cinq
     * tiques ; de meme coup, gemme, rage. « onde_9 », « foudre_4 », « curee_6 », « ruee_5 », « eclat_6 »,
     * « soin_10 », « ecran_15 », « marque_12 » : l'age seul. « traits », « fleches » : des tirs qui traversent
     * l'image ; « tir » : le sceptre en premiere personne.
     */
    private static boolean placeEffect(ServerLevel level, ServerPlayer player, Shot shot) {
        if (stage == null) {
            placeShowcase(level, player, new Shot(shot.name(), ResourceLocation.fromNamespaceAndPath("vitrine", "face"), 0));
        }
        run(level.getServer(), "time set " + (shot.height() > 0 ? shot.height() : 14500));
        for (net.minecraft.world.entity.Entity old : level.getEntities((net.minecraft.world.entity.Entity) null,
                new net.minecraft.world.phys.AABB(stage).inflate(24), e -> !(e instanceof ServerPlayer))) {
            old.discard();
        }
        String[] parts = shot.biome().getPath().split("_");
        String view = parts[0];
        int colour = parts.length > 2 ? Integer.parseInt(parts[1]) : 7;
        int age = parts.length > 1 ? Integer.parseInt(parts[parts.length - 1]) : -1;
        net.minecraft.world.phys.Vec3 mid = new net.minecraft.world.phys.Vec3(stage.getX() + 0.5, stage.getY(), stage.getZ() + 1.5);
        handsView = null;
        pendingSettle = 70;
        if ("tir".equals(view)) {
            player.setGameMode(GameType.SURVIVAL);
            player.getAbilities().invulnerable = true;
            player.onUpdateAbilities();
            player.getInventory().selected = 0;
            net.minecraft.world.item.ItemStack scepter = new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_SCEPTER.get());
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, scepter);
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            player.teleportTo(level, stage.getX() + 0.5, stage.getY(), stage.getZ() - 2.5, 160.0F, -4.0F);
            handsView = "repos";
            pendingGui = true;
            effectStep = t -> com.emerald.weapons.ArcenciumScepterItem.tryFire(player, scepter);
            return true;
        }
        if (view.startsWith("geste") || view.startsWith("leve")) {
            // LE GESTE DU SCEPTRE fige a l'instant demande : geste_2, gesteface_2 (le tir) ; leve_4, leveface_7 (l'onde)
            net.minecraft.world.item.ItemStack staff = new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_SCEPTER.get());
            player.setGameMode(GameType.SURVIVAL);
            player.getAbilities().invulnerable = true;
            player.onUpdateAbilities();
            player.getInventory().selected = 0;
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, staff);
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            player.teleportTo(level, stage.getX() + 0.5, stage.getY(), stage.getZ() - 2.5, 160.0F, -4.0F);
            handsView = view.endsWith("face") ? "face" : "repos";
            pendingGui = true;
            com.emerald.fx.WeaponFx.photoAge = age;
            boolean wave = view.startsWith("leve");
            effectStep = t -> {
                if (t == 30) {
                    net.minecraft.world.phys.Vec3 look = player.getLookAngle();
                    com.emerald.fx.WeaponFx.send(level, wave ? com.emerald.fx.WeaponFx.Kind.CONCORD : com.emerald.fx.WeaponFx.Kind.CAST,
                            wave ? player.position() : player.getEyePosition().add(look.scale(1.15)).add(com.emerald.weapons.ArcenciumScepterItem.toHand(look)),
                            look, 4, wave ? 10.0F : 1.0F, player);
                }
            };
            return true;
        }
        if ("tension".equals(view)) {                         // l'arc bande : de l'oeil, ou de face (tension_1)
            player.setGameMode(GameType.SURVIVAL);
            player.getAbilities().invulnerable = true;
            player.onUpdateAbilities();
            player.getInventory().selected = 0;
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.emerald.item.ModItems.ARCENCIUM_BOW.get()));
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW, 64));
            player.teleportTo(level, stage.getX() + 0.5, stage.getY(), stage.getZ() - 2.5, 160.0F, -4.0F);
            handsView = age > 0 ? "face_leve" : "leve";
            pendingGui = true;
            pendingSettle = 90;
            return true;
        }
        if ("lanternes".equals(view)) {
            var lantern = com.emerald.block.ModBlocks.ARCENCIUM_LANTERN.get().defaultBlockState();
            BlockPos at = stage.offset(0, 0, 1);
            level.setBlock(at.offset(1, 0, 0), lantern, 3);
            level.setBlock(at.offset(-1, 3, 0), Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
            level.setBlock(at.offset(-1, 2, 0), lantern.setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true), 3);
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(level, mid.x + 0.6, mid.y + 1.7 - player.getEyeHeight(), mid.z - 2.6, 8.0F, 12.0F);
            effectStep = t -> {
                if (t == 69) {
                    LOGGER.info("photos : lanternes {}", level.getBlockState(at.offset(1, 0, 0)));
                }
            };
            return true;
        }
        boolean wide = "onde".equals(view) || "foudre".equals(view) || "curee".equals(view) || "ruee".equals(view) || "traits".equals(view)
                || "fleches".equals(view) || "explosion".equals(view);
        double back = "onde".equals(view) || "supernova".equals(view) ? 13.0 : wide ? 8.5 : 4.2;
        double high = "onde".equals(view) || "supernova".equals(view) ? 7.0 : wide ? 3.2 : 1.9;
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, mid.x, mid.y + high - player.getEyeHeight(), mid.z - back, 0.0F, "onde".equals(view) || "supernova".equals(view) ? 24.0F : wide ? 10.0F : 12.0F);
        net.minecraft.world.phys.Vec3 right = new net.minecraft.world.phys.Vec3(-1, 0, 0);
        if ("traits".equals(view)) {
            effectStep = t -> {
                if (t % 3 == 0) {
                    com.emerald.entity.PrismaticBoltEntity bolt = new com.emerald.entity.PrismaticBoltEntity(level, player);
                    bolt.setPos(mid.add(9.0, 0.7 + 0.75 * (t / 3 % 5), t / 3 % 2));
                    bolt.setNote(t / 3 % 8);
                    bolt.shoot(-1, 0, 0, 1.9F, 0.0F);
                    level.addFreshEntity(bolt);
                }
            };
            return true;
        }
        if ("fleches".equals(view)) {
            effectStep = t -> {
                if (t % 4 == 0) {
                    int cran = t / 4 % 5 + 1;
                    net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(level, mid.x + 12.0,
                            mid.y + 0.6 + 0.75 * cran, mid.z, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
                    arrow.shoot(-1, 0.02, 0, 2.7F, 0.0F);
                    level.addFreshEntity(arrow);
                    com.emerald.fx.WeaponFx.send(level, com.emerald.fx.WeaponFx.Kind.ARROW, arrow.position(), arrow.getDeltaMovement(), cran, 1.0F, arrow);
                }
            };
            return true;
        }
        net.minecraft.world.entity.monster.Zombie dummy = new net.minecraft.world.entity.monster.Zombie(level);
        dummy.setNoAi(true);
        dummy.setSilent(true);
        dummy.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
        dummy.moveTo(mid.x, mid.y, mid.z, 150.0F, 0.0F);
        dummy.setYHeadRot(150.0F);
        dummy.setYBodyRot(150.0F);
        level.addFreshEntity(dummy);
        com.emerald.fx.WeaponFx.photoAge = age;
        com.emerald.fx.WeaponFx.Kind kind = switch (view) {
            case "impact" -> com.emerald.fx.WeaponFx.Kind.BOLT_HIT;
            case "coup" -> com.emerald.fx.WeaponFx.Kind.SLASH;
            case "gemme" -> com.emerald.fx.WeaponFx.Kind.GEM;
            case "rage" -> com.emerald.fx.WeaponFx.Kind.RAGE;
            case "onde" -> com.emerald.fx.WeaponFx.Kind.CONCORD;
            case "foudre" -> com.emerald.fx.WeaponFx.Kind.THUNDER;
            case "curee" -> com.emerald.fx.WeaponFx.Kind.CULL;
            case "ruee" -> com.emerald.fx.WeaponFx.Kind.DASH;
            case "canon" -> com.emerald.fx.WeaponFx.Kind.MUZZLE;
            case "balle" -> com.emerald.fx.WeaponFx.Kind.GUN_HIT;
            case "explosion", "supernova" -> com.emerald.fx.WeaponFx.Kind.GUN_BLAST;
            case "eclat" -> com.emerald.fx.WeaponFx.Kind.BURST;
            case "soin" -> com.emerald.fx.WeaponFx.Kind.HEAL;
            case "ecran" -> com.emerald.fx.WeaponFx.Kind.WARD;
            default -> com.emerald.fx.WeaponFx.Kind.MARK;
        };
        effectStep = t -> {
            if (t != 30) {
                return;                   // le temps que le terrain soit la
            }
            net.minecraft.world.phys.Vec3 body = com.emerald.fx.WeaponFx.middle(dummy);
            net.minecraft.world.phys.Vec3 away = new net.minecraft.world.phys.Vec3(-0.75, 0.0, 0.65);
            switch (kind) {
                case BOLT_HIT -> com.emerald.fx.WeaponFx.send(level, kind, body.add(0, 0, -0.35), new net.minecraft.world.phys.Vec3(0.4, 0.1, -1), colour, 0.9F, null);
                case MUZZLE, GUN_HIT, GUN_BLAST -> {
                    int rgb = new int[]{0xFF5A2C, 0xFFC93A, 0x46B4FF, 0xA85CFF}[colour & 3];
                    com.emerald.fx.WeaponFx.send(level, kind, kind == com.emerald.fx.WeaponFx.Kind.GUN_BLAST ? dummy.position().add(0, 0.5, 0) : body.add(0, 0, -0.35),
                            new net.minecraft.world.phys.Vec3(0.9, 0.15, -0.3), rgb, "supernova".equals(view) ? 6.0F : kind == com.emerald.fx.WeaponFx.Kind.GUN_BLAST ? 2.6F : 1.2F, null);
                }
                case SLASH, RAGE -> com.emerald.fx.WeaponFx.send(level, kind, body, away, colour, 1.0F, null);
                case GEM -> com.emerald.fx.WeaponFx.send(level, kind, dummy.position(), away, colour, dummy.getBbHeight(), dummy);
                case CONCORD -> com.emerald.fx.WeaponFx.send(level, kind, dummy.position(), net.minecraft.world.phys.Vec3.ZERO, 7, 10.0F, null);
                case CULL -> com.emerald.fx.WeaponFx.send(level, kind, dummy.position(), net.minecraft.world.phys.Vec3.ZERO, 5, 5.0F, null);
                case DASH -> com.emerald.fx.WeaponFx.send(level, kind, mid.add(6.0, 1.0, 0.0), right.scale(12.0), 3, 1.0F, null);
                case BURST -> com.emerald.fx.WeaponFx.send(level, kind, body, net.minecraft.world.phys.Vec3.ZERO, 7, 0.7F, null);
                default -> com.emerald.fx.WeaponFx.send(level, kind, dummy.position(), net.minecraft.world.phys.Vec3.ZERO, 7, 1.0F, dummy);
            }
        };
        LOGGER.info("photos : {} (effet {})", shot.name(), shot.biome().getPath());
        return true;
    }

    /**
     * LE SOUS-SOL DE L'AURORE (cahier §119), dans une masse de pierre batie pour l'essai. « chambre » l'ouvre
     * et la prend depuis son entree, « retour » depuis le fond ; « filon » : ce qu'on voit en sortant de
     * l'arche jumelle, « arrivee » : l'arche vue du filon ; « couloir », « escalier », « salle » : les
     * passages ; « puits » : la colonne de lumiere.
     */
    private static boolean placeAurore(ServerLevel level, ServerPlayer player, Shot shot) {
        String view = shot.biome().getPath();
        String[] xz = (ORIGIN.isEmpty() ? "9000,9000" : ORIGIN).split(",");
        BlockPos base = new BlockPos(Integer.parseInt(xz[0].trim()), 18, Integer.parseInt(xz[1].trim()));
        if (auroreRock == null) {
            auroreRock = base;
            for (BlockPos pos : BlockPos.betweenClosed(base.offset(-14, -14, -44), base.offset(44, 20, 62))) {
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2 | 16);
            }
            for (BlockPos pos : BlockPos.betweenClosed(base.offset(-1, 1, 42), base.offset(0, 2, 43))) {
                level.setBlock(pos, Blocks.DIAMOND_ORE.defaultBlockState(), 2);
            }
        }
        player.setGameMode(GameType.SPECTATOR);
        handsView = null;
        pendingSettle = 110;
        net.minecraft.world.phys.Vec3 eye;
        float yaw = 0.0F;
        float pitch = 4.0F;
        switch (view) {
            case "chambre" -> {
                pocket(level, base);
                player.teleportTo(level, base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0.0F, 0.0F);
                com.emerald.weather.WeatherEffects.guideForTest(player, base.offset(0, 1, 42));
                LOGGER.info("photos : chambre d'Aurore ouverte {}", com.emerald.mine.AuroreChamber.open(level, player));
                eye = Vec3.atBottomCenterOf(base).add(0.0, 1.62, 1.0);
            }
            case "retour" -> {
                eye = Vec3.atBottomCenterOf(base).add(2.4, 2.2, 6.0);
                yaw = 150.0F;
                pitch = 14.0F;
            }
            case "filon", "arrivee" -> {
                BlockPos twin = null;
                for (BlockPos mist : com.emerald.mine.AuroreCaves.mists()) {
                    if (twin == null || mist.getZ() > twin.getZ()) {
                        twin = mist;
                    }
                }
                if (twin == null) {
                    return false;
                }
                Direction facing = level.getBlockState(twin).getValue(com.emerald.block.ArcPortalBlock.FACING);
                Vec3 out = com.emerald.block.ArcPortals.exit(twin, facing);
                boolean back = "arrivee".equals(view);
                eye = out.add(back ? facing.getStepX() * 4.0 : 0.0, 1.62, back ? facing.getStepZ() * 4.0 : 0.0);
                yaw = back ? facing.getOpposite().toYRot() : facing.toYRot();
            }
            case "voile" -> {
                // l'essai du depart, avec un vrai joueur : dix tiques dedans puis dehors, rien ; une seconde, on part
                BlockPos arch = com.emerald.mine.AuroreCaves.mists().stream().min(java.util.Comparator.comparingInt(BlockPos::getZ)).orElse(null);
                if (arch == null) {
                    return false;
                }
                Direction facing = level.getBlockState(arch).getValue(com.emerald.block.ArcPortalBlock.FACING);
                Vec3 inside = Vec3.atBottomCenterOf(arch);
                Vec3 front = inside.add(facing.getStepX() * 3.0, 0.0, facing.getStepZ() * 3.0);
                player.setGameMode(GameType.SURVIVAL);
                player.getAbilities().invulnerable = true;
                player.onUpdateAbilities();
                pendingSettle = 170;
                effectStep = t -> {
                    switch (t) {
                        case 20, 60 -> player.teleportTo(level, inside.x, inside.y, inside.z, facing.toYRot(), 0.0F);
                        case 30 -> player.teleportTo(level, front.x, front.y, front.z, facing.toYRot(), 0.0F);
                        case 55 -> LOGGER.info("voile : traverse en dix tiques, parti {} (attendu false)", player.isPassenger());
                        case 70 -> LOGGER.info("voile : arrete depuis dix tiques, parti {} (attendu false)", player.isPassenger());
                        case 90 -> LOGGER.info("voile : arrete depuis trente tiques, parti {} (attendu true)", player.isPassenger());
                        case 165 -> LOGGER.info("voile : a l'arrivee, reparti {} (attendu false), a {} blocs du depart", player.isPassenger(),
                                Math.round(player.position().distanceTo(inside)));
                        default -> {
                        }
                    }
                };
                eye = front.add(0.0, 1.62, 0.0);
            }
            case "mur", "torche", "bouclier" -> {
                // une galerie sans lumiere, le joueur debout : les mains vides, une torche, le bouclier
                for (BlockPos pos : BlockPos.betweenClosed(base.offset(26, 0, -40), base.offset(30, 3, -28))) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                player.setGameMode(GameType.SURVIVAL);
                player.getAbilities().invulnerable = true;
                player.onUpdateAbilities();
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
                player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, "mur".equals(view) ? net.minecraft.world.item.ItemStack.EMPTY
                        : new net.minecraft.world.item.ItemStack("torche".equals(view) ? net.minecraft.world.item.Items.TORCH
                        : com.emerald.item.ModItems.ARCENCIUM_SHIELD.get()));
                handsView = "repos";
                pendingGui = true;
                eye = net.minecraft.world.phys.Vec3.atBottomCenterOf(base.offset(28, 0, -29)).add(0.0, 1.62, 0.0);
                yaw = 180.0F;
            }
            case "puits" -> {
                BlockPos floor = base.offset(28, 0, 10);
                for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-6, 1, -6), floor.offset(6, 13, 6))) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
                com.emerald.mine.AuroreCaves.wellForTest(floor, 13);
                eye = Vec3.atBottomCenterOf(floor).add(0.0, 3.0, -5.5);
                pitch = -8.0F;
            }
            default -> {
                int row = "couloir".equals(view) ? 0 : "escalier".equals(view) ? 1 : 2;
                BlockPos from = base.offset(row * 20 - 4, 0, -10);
                pocket(level, from);
                player.teleportTo(level, from.getX() + 0.5, from.getY(), from.getZ() + 0.5, 180.0F, 0.0F);
                LOGGER.info("photos : {} ouvert {}", view, com.emerald.mine.Breakthrough.open(level, player, from.north(),
                        com.emerald.mine.Breakthrough.Shape.valueOf(view.toUpperCase(java.util.Locale.ROOT))));
                level.setBlock(from.north(), Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(from.north().above(), Blocks.AIR.defaultBlockState(), 3);
                eye = Vec3.atBottomCenterOf(from).add(0.0, 1.62, 0.3);
                yaw = 180.0F;
                pitch = row == 1 ? 25.0F : 4.0F;
            }
        }
        player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z, yaw, pitch);
        LOGGER.info("photos : {} (aurore, {})", shot.name(), view);
        return true;
    }

    private static BlockPos auroreRock;

    private static void pocket(ServerLevel level, BlockPos feet) {
        level.setBlock(feet, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(feet.above(), Blocks.AIR.defaultBlockState(), 3);
    }

    private static net.minecraft.world.item.ItemStack glowing(net.minecraft.world.item.Item item, int plus, int rank) {
        net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(item);
        com.emerald.item.Upgrade.set(stack, plus);
        com.emerald.item.GearRarity.set(stack, com.emerald.item.GearRarity.values()[rank]);
        return stack;
    }

    private static boolean placeHands(ServerLevel level, ServerPlayer player, Shot shot) {
        net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                HELD.isEmpty() ? "emeraldweapons:arcencium_shield" : HELD));
        if (stage == null) {
            placeShowcase(level, player, new Shot(shot.name(), ResourceLocation.fromNamespaceAndPath("vitrine", "face"), 0));
        }
        run(level.getServer(), "time set 6000");
        String view = shot.biome().getPath();
        player.setGameMode(GameType.SURVIVAL);
        player.getAbilities().invulnerable = true;
        player.onUpdateAbilities();
        net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(item);
        boolean offhand = item instanceof net.minecraft.world.item.ShieldItem;
        player.getInventory().selected = 0;
        if (item == com.emerald.item.ModItems.MORPH_GUN.get()) {
            // LE MORPH GUN n'existe que dans Haven, et c'est son gardien qui le donne (numero du lobby,
            // formes du joueur) : toutes les formes debloquees, la barre videe, il le pose en premiere case
            com.emerald.haven.journey.HavenProgress.grantForms(player.getUUID(), 0xFFF);
            player.getInventory().clearContent();
            handsView = shot.biome().getPath();
            pendingGui = true;
            player.teleportTo(level, stage.getX() + 0.5, stage.getY(), stage.getZ() - 2.5, 180.0F, 8.0F);
            LOGGER.info("photos : {} (en main : le Morph Gun du gardien, {})", shot.name(), shot.biome().getPath());
            return true;
        }
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                offhand ? net.minecraft.world.item.ItemStack.EMPTY : stack.copy());
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,
                offhand ? stack.copy() : net.minecraft.world.item.ItemStack.EMPTY);
        if (offhand) {
            player.getInventory().setItem(1, stack.copy());     // l'icone dans la barre d'objets aussi
        }
        player.teleportTo(level, stage.getX() + 0.5, stage.getY(), stage.getZ() - 2.5, 180.0F, 8.0F);
        if (view.startsWith("livre") && item == com.emerald.item.ModItems.HAVEN_AGENDA.get()) {
            // « livre3 » : l'agenda ouvert a sa page 3 (en comptant de 0) ; les rues reprises, pour avoir
            // les pages des quetes et de la bourse. « livre3_plein » : toutes les quetes faites, l'argent
            // aux epreuves de Tess -- les lignes les plus longues, pour voir si la page les tient
            com.emerald.haven.journey.HavenProgress.get(player.getUUID()).reprise = true;
            if (view.endsWith("_plein")) {
                for (com.emerald.haven.quest.HavenQuest quest : com.emerald.haven.quest.HavenQuestBook.ALL) {
                    com.emerald.haven.journey.HavenProgress.completeQuest(player.getUUID(), quest.id());
                    if (quest.medals()) {
                        com.emerald.haven.journey.HavenProgress.setMedal(player.getUUID(), quest.id(), 2);
                    }
                }
            }
            com.emerald.haven.journey.HavenAgenda.open(player);
        }
        handsView = view;
        pendingGui = true;
        LOGGER.info("photos : {} (en main : {}, {})", shot.name(), BuiltInRegistries.ITEM.getKey(item), view);
        return true;
    }

    /**
     * La porte doree du village, posee par le jeu : l'Heure Doree se leve une fois, puis la
     * camera se met derriere l'arche, un peu en hauteur, et regarde l'atelier a travers elle.
     */
    private static boolean placeGate(ServerLevel level, ServerPlayer player, Shot shot) {
        if (PREPARED.add("porte")) {
            com.emerald.weather.GoldenGate.begin(level);
        }
        run(level.getServer(), "time set " + (shot.height() > 0 ? shot.height() : 6000));
        BlockPos gate = com.emerald.weather.GoldenGate.villageGate();
        net.minecraft.core.Direction facing = gate == null ? null : com.emerald.weather.GoldenGate.facing(gate);
        BlockPos workshop = com.emerald.game.GameState.get(level).workshop();
        if (gate == null || facing == null) {
            LOGGER.warn("photos : pas d'arche du village (pas de village dans ce monde ?)");
            return false;
        }
        net.minecraft.world.phys.Vec3 target = workshop.equals(BlockPos.ZERO)
                ? net.minecraft.world.phys.Vec3.atBottomCenterOf(gate).add(0.0, 1.5, 0.0)
                : net.minecraft.world.phys.Vec3.atBottomCenterOf(gate).add(net.minecraft.world.phys.Vec3.atBottomCenterOf(workshop))
                .scale(0.5).add(0.0, 1.0, 0.0);
        net.minecraft.core.Direction side = facing.getClockWise();
        net.minecraft.world.phys.Vec3 eye = net.minecraft.world.phys.Vec3.atBottomCenterOf(gate)
                .add(-facing.getStepX() * 7.0 + side.getStepX() * 3.0, 4.5, -facing.getStepZ() * 7.0 + side.getStepZ() * 3.0);
        double dx = target.x - eye.x;
        double dz = target.z - eye.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(target.y - eye.y, Math.sqrt(dx * dx + dz * dz)));
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z, yaw, pitch);
        LOGGER.info("photos : {} (porte doree du village en {}, regarde {}, atelier en {})", shot.name(), gate, facing, workshop);
        return true;
    }

    /** Le portail de l'Eclipse ouvert pour les photos, et d'ou la camera le regarde. */
    @Nullable
    private static BlockPos eclipseRift;
    @Nullable
    private static net.minecraft.core.Direction eclipseFacing;
    @Nullable
    private static BlockPos eclipseStand;
    /** Le guetteur pose pour la prise « guetteur », ou la camera le regarde. */
    @Nullable
    private static net.minecraft.world.phys.Vec3 eclipseWatcher;
    /** La creature du casting, retiree a la prise suivante, et la place d'ou on la regarde. */
    @Nullable
    private static net.minecraft.world.entity.Entity castingSubject;
    @Nullable
    private static BlockPos castingStand;

    /**
     * Le casting des horreurs (cahier §108) : « nom@casting:deeperdarker.sculk_centipede » pose cette
     * creature seule, sans IA, face a la camera, a une distance faite a sa taille -- pour juger de sa
     * forme avant de la mettre dans l'Eclipse. Un STUDIO : une dalle noire a 200 de haut, a minuit
     * (les morts-vivants ne brulent pas, le loup-garou d'EvilCraft est loup), la creature eclairee
     * par des lumieres invisibles, sur le ciel de nuit. Au bord d'un lac en plein jour, la premiere
     * serie les montrait petites, dans l'eau, en feu, ou en villageois.
     */
    private static boolean placeCasting(ServerLevel level, ServerPlayer player, Shot shot) {
        String id = shot.biome().getPath().replaceFirst("[.]", ":");
        if (castingStand == null) {
            castingStand = new BlockPos(player.getBlockX(), 200, player.getBlockZ());
            level.setDayTime(18000L);
            // l'Afrit d'Occultism met le feu autour de lui : la seconde serie en brulait encore
            level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOFIRETICK).set(false, level.getServer());
            level.setWeatherParameters(20 * 600, 0, false, false);
            net.minecraft.world.level.block.state.BlockState floor =
                    net.minecraft.world.level.block.Blocks.BLACK_CONCRETE.defaultBlockState();
            for (int dx = -9; dx <= 9; dx++) {
                for (int dz = -16; dz <= 7; dz++) {
                    level.setBlock(castingStand.offset(dx, -1, dz), floor, 2);
                }
            }
            net.minecraft.world.level.block.state.BlockState light = net.minecraft.world.level.block.Blocks.LIGHT
                    .defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 15);
            int[][] lamps = {{-3, 1, -3}, {3, 1, -3}, {-3, 4, -3}, {3, 4, -3}, {0, 2, -5}, {0, 6, 0}, {-4, 2, 2}, {4, 2, 2}};
            for (int[] lamp : lamps) {
                level.setBlock(castingStand.offset(lamp[0], lamp[1], lamp[2]), light, 2);
            }
        }
        if (PREPARED.add("casting_" + shot.name())) {
            if (castingSubject != null) {
                castingSubject.discard();
                castingSubject = null;
            }
            // le studio remis a neuf : ni feu ni restes (projectiles, invocations) de la precedente
            for (BlockPos pos : BlockPos.betweenClosed(castingStand.offset(-9, 0, -16), castingStand.offset(9, 7, 7))) {
                if (level.getBlockState(pos).is(net.minecraft.tags.BlockTags.FIRE)) {
                    level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
            }
            for (net.minecraft.world.entity.Entity left : level.getEntities((net.minecraft.world.entity.Entity) null,
                    new net.minecraft.world.phys.AABB(castingStand).inflate(24.0), e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
                left.discard();
            }
            BlockPos at = castingStand;
            castingSubject = net.minecraft.world.entity.EntityType.byString(id)
                    .map(type -> type.spawn(level, at, net.minecraft.world.entity.MobSpawnType.COMMAND))
                    .orElse(null);
            if (castingSubject == null) {
                LOGGER.warn("photos : casting, {} ne se cree pas", id);
                return false;
            }
            if (castingSubject instanceof net.minecraft.world.entity.Mob mob) {
                mob.setNoAi(true);
                mob.setPersistenceRequired();
                mob.setYBodyRot(180.0F);
            }
            castingSubject.setYRot(180.0F);
            castingSubject.setYHeadRot(180.0F);
            LOGGER.info("photos : casting {} ({} x {}) en {}", id, castingSubject.getBbWidth(),
                    castingSubject.getBbHeight(), castingSubject.position());
        }
        if (castingSubject == null) {
            return false;
        }
        // de face, a une distance faite a sa taille ; la camera au-dessus du sol ou elle se trouve
        float size = Math.max(castingSubject.getBbHeight(), castingSubject.getBbWidth());
        double back = Math.max(2.6, 2.0 * size + 1.5);
        net.minecraft.world.phys.Vec3 center = castingSubject.position().add(0.0, castingSubject.getBbHeight() * 0.5, 0.0);
        net.minecraft.world.phys.Vec3 eye = new net.minecraft.world.phys.Vec3(center.x,
                castingStand.getY() + Math.max(1.62, castingSubject.getBbHeight() * 0.6), center.z - back);
        double dx = center.x - eye.x;
        double dz = center.z - eye.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(center.y - eye.y, Math.sqrt(dx * dx + dz * dz)));
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z, yaw, pitch);
        return true;
    }

    /** L'horreur posee pour une prise « horreur/... », retiree a la suivante. */
    @Nullable
    private static net.minecraft.world.entity.Entity eclipseHorror;

    /**
     * L'Eclipse : levee une fois, la ou se tient le joueur ; un portail a une dizaine de
     * blocs, tourne vers lui. « portail » le regarde de face ; « vague » laisse d'abord
     * sortir sa vague ; « brume » regarde au loin, vers le portail le plus lointain.
     */
    private static boolean placeEclipse(ServerLevel level, ServerPlayer player, Shot shot) {
        String view = shot.biome().getPath();
        if (PREPARED.add("eclipse")) {
            eclipseStand = player.blockPosition();
            com.emerald.weather.WeatherManager.force(level, com.emerald.weather.Weather.ECLIPSE, 20 * 280);
            com.emerald.block.ArcPortals.Placement spot = com.emerald.block.ArcPortals.find(level, eclipseStand,
                    9.0, 13.0, 6, 10, 60, eclipseStand, level.random);
            if (spot == null || !com.emerald.weather.Eclipse.open(level, spot.anchor(), spot.facing())) {
                LOGGER.warn("photos : pas de place pour un portail de l'Eclipse pres de {}", eclipseStand);
                return false;
            }
            eclipseRift = spot.anchor();
            eclipseFacing = spot.facing();
            // et les trois portails lointains d'un joueur (le spectateur n'en recoit pas)
            com.emerald.weather.Eclipse.openAround(level, eclipseStand, null, 3);
            LOGGER.info("photos : Eclipse levee, portail en {} tourne {}, portails lointains {}", eclipseRift,
                    eclipseFacing, com.emerald.weather.Eclipse.rifts());
        }
        if (eclipseRift == null || eclipseFacing == null || eclipseStand == null) {
            return false;
        }
        if ("vague".equals(view)) {
            // la vague sort d'un coup : les tiques de l'Eclipse, en avance
            for (int t = 0; t < 60 + 30 * 4 + 5; t++) {
                com.emerald.weather.Eclipse.tickForAutotest(level);
            }
        }
        net.minecraft.world.phys.Vec3 rift = net.minecraft.world.phys.Vec3.atBottomCenterOf(eclipseRift);
        net.minecraft.world.phys.Vec3 eye;
        net.minecraft.world.phys.Vec3 target;
        if ("guetteur".equals(view) || "loin".equals(view) || "cote".equals(view) || view.startsWith("horreur/")) {
            // « loin » : a soixante blocs du centre des portails, dos a eux -- l'obscurite hors danger ;
            // « guetteur » : de la, une silhouette au bord du noir, qu'on regarde (§108) ;
            // « cote » : le meme guetteur, du coin de l'oeil (le regard a 35 degres de lui)
            double cx = 0.0;
            double cz = 0.0;
            List<BlockPos> all = com.emerald.weather.Eclipse.rifts();
            for (BlockPos p : all) {
                cx += p.getX();
                cz += p.getZ();
            }
            cx /= Math.max(1, all.size());
            cz /= Math.max(1, all.size());
            double ax = eclipseStand.getX() - cx;
            double az = eclipseStand.getZ() - cz;
            double len = Math.max(0.01, Math.sqrt(ax * ax + az * az));
            int fx = (int) Math.round(eclipseStand.getX() + ax / len * 60.0);
            int fz = (int) Math.round(eclipseStand.getZ() + az / len * 60.0);
            int fy = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, fx, fz);
            eye = new net.minecraft.world.phys.Vec3(fx + 0.5, fy + 1.62, fz + 0.5);
            float away = (float) Math.toDegrees(Math.atan2(-ax, az));
            target = eye.add(-Math.sin(Math.toRadians(away)) * 20.0, -1.0, Math.cos(Math.toRadians(away)) * 20.0);
            if ("guetteur".equals(view)) {
                if (PREPARED.add("guetteur_" + shot.name())) {
                    player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z, away, 0.0F);
                    net.minecraft.world.entity.Entity watcher = null;
                    for (int attempt = 0; attempt < 8 && watcher == null; attempt++) {
                        player.setYRot(away + attempt * 45.0F);
                        watcher = com.emerald.weather.EclipseWatchers.appearForTest(level, player);
                    }
                    eclipseWatcher = watcher == null ? null
                            : watcher.position().add(0.0, watcher.getBbHeight() * 0.8, 0.0);
                    LOGGER.info("photos : guetteur {} en {}", watcher == null ? "aucun" : watcher.getType(), eclipseWatcher);
                }
                if (eclipseWatcher != null) {
                    target = eclipseWatcher;
                }
            } else if ("cote".equals(view) && eclipseWatcher != null) {
                net.minecraft.world.phys.Vec3 to = eclipseWatcher.subtract(eye);
                double a = Math.toRadians(35.0);
                target = eye.add(to.x * Math.cos(a) - to.z * Math.sin(a), to.y, to.x * Math.sin(a) + to.z * Math.cos(a));
            } else if (view.startsWith("horreur/")) {
                // « horreur/deeperdarker.shattered » : cette creature a sept blocs, de face, loin des
                // portails -- la voit-on quand le noir se referme sur elle ?
                if (PREPARED.add("horreur_" + shot.name())) {
                    if (eclipseHorror != null) {
                        eclipseHorror.discard();
                        eclipseHorror = null;
                    }
                    String id = view.substring("horreur/".length()).replaceFirst("[.]", ":");
                    int hx = (int) Math.floor(eye.x - Math.sin(Math.toRadians(away)) * 7.0);
                    int hz = (int) Math.floor(eye.z + Math.cos(Math.toRadians(away)) * 7.0);
                    BlockPos at = new BlockPos(hx, level.getHeight(
                            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, hx, hz), hz);
                    eclipseHorror = net.minecraft.world.entity.EntityType.byString(id)
                            .map(type -> type.spawn(level, at, net.minecraft.world.entity.MobSpawnType.COMMAND))
                            .orElse(null);
                    if (eclipseHorror instanceof net.minecraft.world.entity.Mob mob) {
                        mob.setNoAi(true);
                        mob.setPersistenceRequired();
                        float face = away + 180.0F;
                        mob.setYRot(face);
                        mob.setYHeadRot(face);
                        mob.setYBodyRot(face);
                    }
                    LOGGER.info("photos : horreur {} en {}", id, eclipseHorror == null ? "aucune" : eclipseHorror.position());
                }
                if (eclipseHorror != null) {
                    target = eclipseHorror.position().add(0.0, eclipseHorror.getBbHeight() * 0.55, 0.0);
                }
            }
        } else if ("brume".equals(view)) {
            BlockPos far = eclipseRift;
            for (BlockPos p : com.emerald.weather.Eclipse.rifts()) {
                if (p.distSqr(eclipseStand) > far.distSqr(eclipseStand)) {
                    far = p;
                }
            }
            eye = net.minecraft.world.phys.Vec3.atBottomCenterOf(eclipseStand).add(0.0, 1.62, 0.0);
            target = net.minecraft.world.phys.Vec3.atBottomCenterOf(far).add(0.0, 2.0, 0.0);
        } else {
            double back = "vague".equals(view) ? 11.0 : 8.5;
            net.minecraft.core.Direction side = eclipseFacing.getClockWise();
            double lateral = "vague".equals(view) ? 3.0 : 1.2;
            eye = rift.add(eclipseFacing.getStepX() * back + side.getStepX() * lateral, 1.9,
                    eclipseFacing.getStepZ() * back + side.getStepZ() * lateral);
            target = rift.add(0.0, 2.2, 0.0);
        }
        double dx = target.x - eye.x;
        double dz = target.z - eye.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(target.y - eye.y, Math.sqrt(dx * dx + dz * dz)));
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z, yaw, pitch);
        LOGGER.info("photos : {} (Eclipse, {}) camera en {}", shot.name(), view, eye);
        return true;
    }

    /** Les sanctuaires batis pour les prises : le centre de leur cour, par theme. */
    private static final java.util.Map<String, BlockPos> SANCTUARIES = new java.util.HashMap<>();
    @Nullable
    private static com.emerald.game.Sanctuary.Job sanctuaryJob;
    @Nullable
    private static BlockPos sanctuaryGround;
    /**
     * Le chantier des photos va un peu plus vite que celui de la partie -- personne ne joue --,
     * sans prendre tout le fil serveur : a quarante millisecondes, avec la generation du terrain
     * autour, le client a cesse de repondre (24 sept.).
     */
    private static final long SANCTUARY_BUDGET = 20_000_000L;
    /** Tiques d'attente apres le chantier, le spectateur au-dessus de la cour. */
    private static final int SANCTUARY_SETTLE = 900;
    private static int sanctuaryWait;
    /** Les vues d'un sanctuaire : l'oeil puis le point vise, par rapport au centre de la cour. */
    private static final java.util.Map<String, double[]> SANCTUARY_VIEWS = java.util.Map.of(
            "vol", new double[]{-120, 85, 150, 0, 12, -10},
            "porte", new double[]{10, 4, 150, 0, 20, 70},
            "cour", new double[]{62, 2.6, 78, 0, 18, 0},
            "tour", new double[]{-150, 25, 140, -96, 25, 96});

    /**
     * Le sanctuaire du theme de la prise est-il debout ? Sinon, son chantier avance d'une
     * bouchee -- le premier appel le lance, a cinq cents blocs a l'est du precedent.
     */
    private static boolean sanctuaryBuilt(ServerLevel level, ServerPlayer player, Shot shot) {
        String theme = shot.sanctuaryTheme();
        if (SANCTUARIES.containsKey(theme)) {
            return true;
        }
        if (sanctuaryJob == null && sanctuaryWait <= 0) {
            BlockPos from = player.blockPosition();
            if (!ORIGIN.isEmpty()) {
                String[] xz = ORIGIN.split(",");
                from = new BlockPos(Integer.parseInt(xz[0].trim()), 64, Integer.parseInt(xz[1].trim()));
            }
            int x = from.getX() + 500 * (SANCTUARIES.size() + 1);
            int z = from.getZ();
            sanctuaryGround = com.emerald.game.Sanctuary.site(level, x, z).ground();
            // LE SPECTATEUR RESTE AU LOIN pendant le chantier : pose sous ses yeux, chaque bloc
            // partait vers le client, qui rebatissait ses troncons sans fin -- la fenetre a gele
            // et Windows l'a fermee (24 sept.). Il recoit ensuite les troncons finis.
            sanctuaryJob = com.emerald.game.Sanctuary.job(level, null, sanctuaryGround, 1,
                    com.emerald.game.SanctuaryTheme.byId(theme));
            LOGGER.info("photos : sanctuaire {} en chantier en {}", theme, sanctuaryGround);
            return false;
        }
        if (sanctuaryJob != null) {
            sanctuaryJob.advance(SANCTUARY_BUDGET);
            if (!sanctuaryJob.done()) {
                return false;
            }
            LOGGER.info("photos : sanctuaire {} bati, cour en {}, ancre en {}", theme, sanctuaryGround,
                    sanctuaryJob.anchor());
            sanctuaryJob = null;
            // PUIS LE SPECTATEUR ARRIVE, et l'on attend : le client recoit les troncons finis, et
            // Distant Horizons refait ses lointains. Sans cette attente, la foret d'avant le
            // chantier -- les lointains de DH, calcules sur le terrain vierge -- recouvrait la
            // cour et la pyramide sur les photos.
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(level, sanctuaryGround.getX() + 0.5, sanctuaryGround.getY() + 70,
                    sanctuaryGround.getZ() + 60.5, 180.0F, 45.0F);
            sanctuaryWait = SANCTUARY_SETTLE;
            return false;
        }
        if (--sanctuaryWait > 0) {
            return false;
        }
        SANCTUARIES.put(theme, sanctuaryGround);
        return true;
    }

    /** La camera devant un sanctuaire bati : d'en haut, a la porte, dans la cour ou au pied d'une tour. */
    private static boolean placeSanctuary(ServerLevel level, ServerPlayer player, Shot shot) {
        BlockPos centre = SANCTUARIES.get(shot.sanctuaryTheme());
        String path = shot.biome().getPath();
        double[] view = SANCTUARY_VIEWS.get(path.substring(path.indexOf('_') + 1));
        if (centre == null || view == null) {
            LOGGER.warn("photos : vue de sanctuaire inconnue {}", path);
            return false;
        }
        net.minecraft.world.phys.Vec3 base = net.minecraft.world.phys.Vec3.atBottomCenterOf(centre.above());
        net.minecraft.world.phys.Vec3 eye = base.add(view[0], view[1], view[2]);
        net.minecraft.world.phys.Vec3 target = base.add(view[3], view[4], view[5]);
        double dx = target.x - eye.x;
        double dz = target.z - eye.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(target.y - eye.y, Math.sqrt(dx * dx + dz * dz)));
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z, yaw, pitch);
        LOGGER.info("photos : {} (sanctuaire {}) camera en {}", shot.name(), path, eye);
        return true;
    }

    /** Le centre de l'arene levee pour les prises, ou null avant. */
    @Nullable
    private static BlockPos arenaCentre;
    private static boolean arenaSettling;
    private static int arenaWait;
    /** Les vues de l'arene : l'oeil puis le point vise, par rapport au centre de son sol. */
    private static final java.util.Map<String, double[]> ARENA_VIEWS = java.util.Map.ofEntries(
            java.util.Map.entry("vol", new double[]{0, 44, 22, 0, 0, -28}),
            java.util.Map.entry("sol", new double[]{0, 2.6, 46, 0, 5, 0}),
            java.util.Map.entry("gradins", new double[]{-50, 12, 30, 0, 2, 0}),
            java.util.Map.entry("lave", new double[]{31, 5.5, 38, 22, 0, 22}),
            java.util.Map.entry("dehors", new double[]{-150, 32, 125, 0, 12, 0}),
            // le phenomene du ciel (cahier §133) : sous lui, au pied des rochers, du village, puis de tres loin
            java.util.Map.entry("ciel", new double[]{4, 2.6, 22, 0, 50, 0}),
            java.util.Map.entry("pied", new double[]{-118, 5, 128, 0, 110, 0}),
            java.util.Map.entry("village", new double[]{-215, 6, 210, 0, 105, 0}),
            java.util.Map.entry("loin", new double[]{-700, 45, 500, 0, 150, 0}),
            java.util.Map.entry("horizon", new double[]{-1300, 40, 900, 0, 200, 0}),
            java.util.Map.entry("danger", new double[]{0, 4.2, 38, 0, 1.5, 10}),
            java.util.Map.entry("fin", new double[]{-175, 70, 185, 0, 105, 0}),
            java.util.Map.entry("finsol", new double[]{0, 2.6, 34, 0, 34, 0}),
            java.util.Map.entry("tailles", new double[]{0, 5, 44, 0, 4, 18}),
            java.util.Map.entry("geants", new double[]{0, 8, 50, 0, 7, 18}));
    /**
     * LE COMBAT (« nom@arene:combat0 », « combat1 »...) : le vrai joueur, en survie, face a un
     * boss de l'arene -- le boss numero N/2, a sa taille d'origine si N est pair, geant sinon.
     * Un golem de fer ne servait a rien : trois boss sur quatre ne le regardaient meme pas. Et
     * mille points de vie ne protegeaient pas le joueur -- Ignis l'a tue en moins de vingt
     * secondes, les boss de Cataclysm frappent en proportion de la vie de leur cible. Chaque
     * coup recu est donc COMPTE PUIS ANNULE : le joueur garde ses vingt points de vie, ne meurt
     * pas, ne recule pas. La prise se fait apres vingt secondes, et le journal dit ce qu'il a
     * encaisse.
     */
    private static final int COMBAT = 400;
    /** Le combat en cours : ce que le joueur a encaisse, et en combien de coups. */
    private static boolean combatActive;
    private static float combatDamage;
    private static int combatHits;

    /**
     * L'arene est-elle posee ? Le premier appel la leve a cinq cents blocs a l'est,
     * le spectateur au loin ; quand le dernier bloc est pose, il vient au-dessus du sol et l'on
     * attend (voir les sanctuaires).
     */
    private static boolean arenaRaised(ServerLevel level, ServerPlayer player) {
        if (arenaCentre == null) {
            // le site le plus plat a quarante-huit blocs et plus, loin des sanctuaires des prises,
            // comme en partie (cahier §92) : un point fixe tombait dans un lac, et sans distance
            // imposee l'arene s'est collee aux Braises
            // EMERALDWEAPONS_PHOTOS_ARENE=« x,z » : la poser ailleurs, en pleine jungle par exemple
            String near = Objects.requireNonNullElse(System.getenv(VARIABLE + "_ARENE"), "").trim();
            int nearX = near.isEmpty() ? player.getBlockX() + 500 : Integer.parseInt(near.split(",")[0].trim());
            int nearZ = near.isEmpty() ? player.getBlockZ() : Integer.parseInt(near.split(",")[1].trim());
            com.emerald.game.SiteTerrain.Site flat = com.emerald.game.SiteTerrain.flattest(level,
                    nearX, nearZ, com.emerald.game.Finale.ARENA_HALF, 48,
                    (x, z) -> SANCTUARIES.values().stream().allMatch(s -> Math.hypot(s.getX() - x, s.getZ() - z)
                            >= com.emerald.game.Finale.KEEP_FROM_ANCHORS));
            BlockPos site = new BlockPos(flat.x(), 0, flat.z());
            String boss = System.getenv("EMERALDWEAPONS_PHOTOS_BOSS");
            arenaCentre = com.emerald.game.Finale.begin(level, site, boss == null || boss.isBlank() ? "cataclysm:ignis" : boss);
            if (arenaCentre == null) {
                arenaCentre = BlockPos.ZERO;
            }
            LOGGER.info("photos : arene levee en {}", arenaCentre);
            return false;
        }
        if (com.emerald.game.Finale.arenaRising()) {
            return false;
        }
        if (!arenaSettling) {
            arenaSettling = true;
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(level, arenaCentre.getX() + 0.5, arenaCentre.getY() + 60, arenaCentre.getZ() + 50.5,
                    180.0F, 45.0F);
            arenaWait = SANCTUARY_SETTLE;
            return false;
        }
        return --arenaWait <= 0;
    }

    private static String arenaWeather = "";

    /** La camera dans l'arene : d'en haut, sur le sol face au boss, dans les gradins, pres d'une rigole. */
    private static boolean placeArena(ServerLevel level, ServerPlayer player, Shot shot) {
        if (shot.biome().getPath().startsWith("combat")) {
            return placeCombat(level, player, shot);
        }
        String arenaView = shot.biome().getPath();
        // « village/orage » : la meme vue sous une autre meteo, a qui il faut le temps de monter
        int cut = arenaView.indexOf('/');
        if (cut > 0) {
            String weather = arenaView.substring(cut + 1);
            arenaView = arenaView.substring(0, cut);
            if (!weather.equals(arenaWeather)) {
                arenaWeather = weather;
                run(level.getServer(), "arcencium weather " + weather);
                pendingSettle = SETTLE + 240;
            }
        }
        // « village_vide » : le ciel d'un autre boss sur la meme arene
        int sky = -1;
        for (com.emerald.game.ArenaTheme theme : com.emerald.game.ArenaTheme.values()) {
            if (arenaView.endsWith("_" + theme.id())) {
                sky = theme.ordinal();
                arenaView = arenaView.substring(0, arenaView.length() - theme.id().length() - 1);
            }
        }
        com.emerald.client.ArenaClient.forced = sky;
        if ("carte".equals(arenaView) || "vrai".equals(arenaView)) {
            return placeDuel(level, player, shot, "vrai".equals(arenaView));
        }
        if ("danger".equals(arenaView)) {
            boolean[] lit = {false};
            burstStarted = false;
            effectStep = w -> {
                if (burstStarted && !lit[0]) {
                    lit[0] = true;
                    com.emerald.game.ArenaHazards.show(level, new double[]{0, 14});
                }
            };
        }
        if (arenaView.startsWith("fin")) {
            // LA CHUTE (en rafale, en dernier : la partie repart ensuite) : le boss vaincu, son ciel s'effondre
            pendingGui = "finsol".equals(arenaView);              // du sable, avec le titre qui vient apres l'eclat
            boolean[] won = {false};
            burstStarted = false;
            effectStep = w -> {
                net.minecraft.world.entity.LivingEntity fallen = burstStarted && !won[0] ? arenaBoss(level) : null;
                if (fallen != null) {
                    won[0] = true;
                    fallen.discard();
                    com.emerald.game.Finale.victory(level, arenaCentre);
                }
            };
        }
        net.minecraft.world.entity.LivingEntity giant = arenaBoss(level);
        if (giant != null) {
            LOGGER.info("photos : le boss est en {} du centre, {} % de sa vie", giant.position().subtract(net.minecraft.world.phys.Vec3.atBottomCenterOf(arenaCentre)),
                    Math.round(100.0F * giant.getHealth() / giant.getMaxHealth()));
        }
        if ("boss".equals(arenaView) && giant != null) {
            return placeBoss(level, player, shot, giant);
        }
        double[] view = ARENA_VIEWS.get(arenaView);
        if (arenaCentre == null || arenaCentre.equals(BlockPos.ZERO) || view == null) {
            LOGGER.warn("photos : pas d'arene, ou vue inconnue {}", shot.biome().getPath());
            return false;
        }
        String lineupView = shot.biome().getPath();
        if (("tailles".equals(lineupView) || "geants".equals(lineupView)) && PREPARED.add(lineupView)) {
            boolean giants = "geants".equals(lineupView);
            List<String> lineup = new ArrayList<>(com.emerald.game.Finale.bosses());
            lineup.add(0, "minecraft:armor_stand");       // un mannequin de la taille d'un joueur
            int step = giants ? 13 : 8;
            clearArena(level);
            for (int i = 0; i < lineup.size(); i++) {
                final int slot = i;
                net.minecraft.world.entity.EntityType.byString(lineup.get(i)).ifPresent(type -> {
                    BlockPos at = arenaCentre.offset(-(lineup.size() - 1) * step / 2 + slot * step, 0, 18);
                    net.minecraft.world.entity.Entity e = type.spawn(level, at, net.minecraft.world.entity.MobSpawnType.COMMAND);
                    if (e != null) {
                        e.setYRot(0.0F);
                        e.setYHeadRot(0.0F);
                        if (giants && slot > 0 && e instanceof net.minecraft.world.entity.LivingEntity living) {
                            com.emerald.game.Finale.giant(living);
                        }
                        if (e instanceof net.minecraft.world.entity.Mob mob) {
                            mob.setNoAi(true);
                            mob.setPersistenceRequired();
                            mob.setYBodyRot(0.0F);
                        }
                    }
                });
            }
        }
        // l'heure de la prise : midi, ou celle qu'elle demande (« @13000 » : la nuit)
        run(level.getServer(), "time set " + (shot.height() > 0 ? shot.height() : 6000));
        net.minecraft.world.phys.Vec3 base = net.minecraft.world.phys.Vec3.atBottomCenterOf(arenaCentre);
        net.minecraft.world.phys.Vec3 eye = base.add(view[0], view[1], view[2]);
        // loin de l'arene, la camera reste au-dessus du relief du lieu
        int surface = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                (int) Math.floor(eye.x), (int) Math.floor(eye.z));
        if (eye.y < surface + 3) {
            eye = new net.minecraft.world.phys.Vec3(eye.x, surface + 3, eye.z);
        }
        net.minecraft.world.phys.Vec3 target = base.add(view[3], view[4], view[5]);
        double dx = target.x - eye.x;
        double dz = target.z - eye.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(target.y - eye.y, Math.sqrt(dx * dx + dz * dz)));
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z, yaw, pitch);
        LOGGER.info("photos : {} (arene, {}) camera en {}", shot.name(), shot.biome().getPath(), eye);
        return true;
    }

    /**
     * Le joueur debout dans l'arene, interface visible. « carte » : en creatif, l'entree du boss figee a son plein. « vrai » :
     * en survie, le boss blesse aux trois quarts ; tout ce qui arrive ensuite est le jeu lui-meme.
     */
    private static boolean placeDuel(ServerLevel level, ServerPlayer player, Shot shot, boolean real) {
        run(level.getServer(), "time set " + (shot.height() > 0 ? shot.height() : 6000));
        player.setGameMode(real ? GameType.SURVIVAL : GameType.CREATIVE);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.removeAllEffects();
        player.setHealth(player.getMaxHealth());
        player.teleportTo(level, arenaCentre.getX() + 0.5, arenaCentre.getY(), arenaCentre.getZ() + (real ? 20.5 : 30.5), 180.0F, -6.0F);
        pendingGui = true;
        burstStarted = false;
        combatActive = real;
        combatDamage = 0.0F;
        combatHits = 0;
        if (real) {
            for (net.minecraft.world.entity.LivingEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    new net.minecraft.world.phys.AABB(arenaCentre).inflate(90), e -> e.getTags().contains(com.emerald.game.Finale.TAG_BOSS))) {
                e.setHealth(e.getMaxHealth() * 0.25F);
            }
            pendingSettle = 240;
        } else {
            effectStep = w -> com.emerald.client.ArenaCard.pose(52);
        }
        LOGGER.info("photos : {} (arene, {}) le joueur debout dans l'arene", shot.name(), real ? "en vrai" : "la carte du boss");
        return true;
    }

    /** L'ecart entre deux images d'une rafale, en tiques : les dangers de l'arene durent plus longtemps qu'un battement d'aile. */
    public static int burstStep() {
        return index >= SHOTS.size() || !SHOTS.get(index).arena() ? 2 : SHOTS.get(index).biome().getPath().startsWith("fin") ? 7 : 3;
    }

    /** Le boss de l'arene, ou null. */
    @Nullable
    private static net.minecraft.world.entity.LivingEntity arenaBoss(ServerLevel level) {
        for (net.minecraft.world.entity.LivingEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                new net.minecraft.world.phys.AABB(arenaCentre).inflate(200), e -> e.getTags().contains(com.emerald.game.Finale.TAG_BOSS))) {
            return e;
        }
        return null;
    }

    /** « boss » : le boss ramene au centre de son arene, a hauteur d'homme et de face, le grand rocher derriere lui. */
    private static boolean placeBoss(ServerLevel level, ServerPlayer player, Shot shot, net.minecraft.world.entity.LivingEntity giant) {
        run(level.getServer(), "time set " + (shot.height() > 0 ? shot.height() : 6000));
        net.minecraft.world.phys.Vec3 base = net.minecraft.world.phys.Vec3.atBottomCenterOf(arenaCentre);
        if (giant instanceof net.minecraft.world.entity.Mob mob) {
            mob.setNoAi(true);
            effectStep = w -> {
                if (taken) {
                    mob.setNoAi(false);
                }
            };
        }
        giant.moveTo(base.x, base.y, base.z, 0.0F, 0.0F);
        giant.setYHeadRot(0.0F);
        giant.setYBodyRot(0.0F);
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, base.x + 7.0, base.y + 1.0, base.z + 17.0, 157.0F, -13.0F);
        LOGGER.info("photos : {} (arene, le boss) haut de {} blocs", shot.name(), giant.getBbHeight());
        return true;
    }

    /** Le boss de l'arene, son Sculk, le rang d'avant : l'arene videe de ses monstres. */
    private static void clearArena(ServerLevel level) {
        for (net.minecraft.world.entity.Entity e : level.getEntities((net.minecraft.world.entity.Entity) null,
                new net.minecraft.world.phys.AABB(arenaCentre).inflate(90), e -> e instanceof net.minecraft.world.entity.Mob)) {
            e.discard();
        }
    }

    /**
     * Le combat numero N : l'arene videe, le joueur en survie avec mille points de vie a huit blocs
     * au sud du centre, le boss N/2 face a lui, a sa taille d'origine ou geant, et pour cible.
     */
    private static boolean placeCombat(ServerLevel level, ServerPlayer player, Shot shot) {
        int n = Integer.parseInt(shot.biome().getPath().substring("combat".length()));
        List<String> bosses = com.emerald.game.Finale.bosses();
        if (arenaCentre == null || arenaCentre.equals(BlockPos.ZERO) || n / 2 >= bosses.size()) {
            return false;
        }
        String id = bosses.get(n / 2);
        boolean giant = n % 2 == 1;
        clearArena(level);
        player.setGameMode(GameType.SURVIVAL);
        player.removeAllEffects();
        player.clearFire();
        player.setHealth(player.getMaxHealth());
        combatActive = true;
        combatDamage = 0.0F;
        combatHits = 0;
        player.teleportTo(level, arenaCentre.getX() + 0.5, arenaCentre.getY(), arenaCentre.getZ() + 8.5, 180.0F, -8.0F);
        net.minecraft.world.entity.Entity e = net.minecraft.world.entity.EntityType.byString(id)
                .map(type -> type.spawn(level, arenaCentre.offset(0, 0, -6), net.minecraft.world.entity.MobSpawnType.EVENT))
                .orElse(null);
        if (e instanceof net.minecraft.world.entity.LivingEntity living) {
            if (giant) {
                com.emerald.game.Finale.giant(living);
            }
            if (living instanceof net.minecraft.world.entity.Mob mob) {
                mob.setPersistenceRequired();
                mob.setTarget(player);
            }
        }
        pendingSettle = COMBAT;
        LOGGER.info("photos : {} ({} {}) face au joueur", shot.name(), id, giant ? "geant" : "a sa taille d'origine");
        return true;
    }

    /**
     * Une porte de Jak 3 (cahier §95). « porte2 » : la troisieme porte d'office, fermee, vue par un
     * spectateur a une fois et demie sa hauteur, un quart de biais ; « _dos » : de derriere ;
     * « _mi » : la meme vue, la porte tenue ouverte les dernieres tiques de la prise, qui part a
     * mi-course ; « _ouverte » : le vrai joueur debout au bord de la zone qui l'ouvre -- elle
     * s'ouvre pour lui. « porte_petite » : une petite porte posee sur la rue devant le bar, pour
     * la voir a sa taille.
     */
    private static boolean doorShot(MinecraftServer server, ServerPlayer player, Shot shot, String rest) {
        boolean open = rest.endsWith("_ouverte");
        String what = open ? rest.substring(0, rest.length() - "_ouverte".length()) : rest;
        boolean half = what.endsWith("_mi");
        what = half ? what.substring(0, what.length() - "_mi".length()) : what;
        boolean back = what.endsWith("_dos");
        what = back ? what.substring(0, what.length() - "_dos".length()) : what;
        ServerLevel level = (ServerLevel) player.level();
        BlockPos o = com.emerald.haven.HavenState.get(server).origin();
        com.emerald.haven.door.HavenDoorFrame door;
        if ("_petite".equals(what)) {
            BlockPos street = o.offset(com.emerald.haven.Haven.BAR_FRONT_CELL);
            door = new com.emerald.haven.door.HavenDoorFrame(com.emerald.haven.door.HavenDoorKind.PETITE,
                    street.getX() + 0.5, street.getY(), street.getZ() + 0.5, 0.0F);
            if (PREPARED.add("porte_petite")) {
                LOGGER.info("photos : petite porte posee sur la rue : {}",
                        com.emerald.haven.door.HavenDoors.place(level, door, false));
            }
        } else {
            List<com.emerald.haven.door.HavenDoorFrame> doors = com.emerald.haven.door.HavenDoors.defaults(server);
            int index = Integer.parseInt(what);
            if (index < 0 || index >= doors.size()) {
                LOGGER.warn("photos : pas de porte d'office numero {}", index);
                return false;
            }
            door = doors.get(index).moved(o.getX(), o.getY(), o.getZ());
        }
        com.emerald.haven.door.HavenDoorKind kind = door.kind();
        double side = back ? -1.0 : 1.0;
        double away = open ? kind.trigger - 0.5 : kind.depth / 2.0 + kind.height * 1.1 + 1.5;
        double across = open ? 0.0 : away * 0.25;
        double x = door.x() + side * door.frontX() * away + door.lateralX() * across;
        double z = door.z() + side * door.frontZ() * away + door.lateralZ() * across;
        double eye = door.y() + (open ? 1.62 : Math.max(1.62, kind.height * 0.45));
        double lookY = door.y() + kind.height * (open ? 0.35 : 0.5);
        double dx = door.x() - x;
        double dz = door.z() - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(lookY - eye, Math.sqrt(dx * dx + dz * dz)));
        player.setGameMode(open ? GameType.ADVENTURE : GameType.SPECTATOR);
        player.teleportTo(level, x, eye - player.getEyeHeight(), z, yaw, pitch);
        if (half) {
            // tenue ouverte les dernieres tiques : a la photo, les battants sont a mi-course (le
            // sas se deverrouille d'abord, ses battants ne bougent qu'au dernier tiers)
            heldDoor = door.controller();
            heldFrom = HAVEN_SETTLE - Math.round(kind.duration * (kind.openFrom + (1.0F - kind.openFrom) * 0.5F));
        }
        LOGGER.info("photos : {} (porte {}, {}{}) joueur en {} {} {}", shot.name(), kind,
                open ? "ouverte" : half ? "a mi-course" : "fermee", back ? ", de dos" : "", x, eye, z);
        return true;
    }

    /**
     * LE VOL D'UN VEHICULE DU TRAFIC (cahier §99), « haven:vol » : la ville passe en paisible et
     * le trafic vient ; le joueur est pose sur le vehicule du trafic le plus proche, dans sa voie
     * haute, et y monte comme d'un clic droit (JakVehicleEntity.board) -- le pilote descend. La
     * camera est derriere lui.
     */
    private static boolean theftReady(MinecraftServer server, ServerPlayer player, Shot shot) {
        if (player.getVehicle() instanceof com.emerald.jak.vehicle.JakVehicleEntity car
                && car.getTags().contains(com.emerald.haven.traffic.HavenTraffic.STOLEN_TAG)) {
            return true;
        }
        if (PREPARED.add(shot.name())) {
            com.emerald.haven.invasion.HavenInvasion.setMode(server, com.emerald.haven.invasion.HavenInvasion.Mode.PAISIBLE, null);
            return false;
        }
        ServerLevel level = player.serverLevel();
        com.emerald.jak.vehicle.JakVehicleEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (com.emerald.jak.vehicle.JakVehicleEntity car : com.emerald.haven.traffic.HavenTraffic.loaded(level)) {
            double d = car.distanceToSqr(player);
            if (car.occupant(0) instanceof net.minecraft.world.entity.npc.Villager && d < bestDistance) {
                best = car;
                bestDistance = d;
            }
        }
        if (best == null) {
            return false;                           // le trafic n'est pas encore la
        }
        player.setGameMode(GameType.SURVIVAL);
        player.getAbilities().invulnerable = true;
        player.onUpdateAbilities();
        player.teleportTo(level, best.getX(), best.getY() + 1.0, best.getZ(), best.getYRot(), 10.0F);
        boolean boarded = best.board(player);
        handsView = "dos";
        LOGGER.info("photos : {} vole {} en {} {} {} : {}", player.getGameProfile().getName(), best.model(),
                Math.round(best.getX()), Math.round(best.getY()), Math.round(best.getZ()), boarded ? "a bord" : "refuse");
        return false;
    }

    /**
     * LE JET-BOARD (cahier §100), autour du tremplin de l'est, ville paisible, la planche achetee :
     * « board_tremplin » le montre, et le rail qu'il vise, d'une camera libre au sud ; « board_course »
     * de meme, avec les reperes du depart de la course de Tess ; « board_planche » : le joueur debout
     * sur la planche, sept blocs a l'ouest, camera derriere ; « board_face » : de face ;
     * « board_elan » (a nommer « ..._rafale ») : de la, bouton tenu pendant la rafale -- le tremplin,
     * le vol, le rail ; « board_case_ui » : l'ecran Curios, la planche dans sa case. Sur la planche,
     * le joueur tient S jusqu'a la prise : bouton lache, elle repart seule a 10 m/s, comme dans Jak 3.
     */
    private static boolean boardReady(MinecraftServer server, ServerPlayer player, Shot shot, String view) {
        List<com.emerald.jak.board.JetBoardPads.Pad> pads = com.emerald.jak.board.JetBoardPads.pads();
        if (pads.isEmpty()) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        if (PREPARED.add(shot.name())) {
            com.emerald.haven.invasion.HavenInvasion.setMode(server, com.emerald.haven.invasion.HavenInvasion.Mode.PAISIBLE, null);
            if (!com.emerald.jak.board.JetBoard.owns(player.getUUID())) {
                com.emerald.haven.journey.HavenProgress.addBonus(player.getUUID(), com.emerald.jak.board.JetBoard.OWNED, 1);
            }
            player.stopRiding();
            com.emerald.haven.quest.QuestMarkers.clear(List.of(player));
            player.setGameMode(GameType.SURVIVAL);
            player.getAbilities().invulnerable = true;
            player.onUpdateAbilities();
            return false;
        }
        net.minecraft.world.phys.Vec3 pad = pads.get(0).at();
        if ("case_ui".equals(view)) {
            // la case se remplit toute seule (JetBoardKeeper, chaque seconde) ; l'ecran s'ouvre cote client
            if (!com.emerald.jak.board.JetBoard.equipped(player)) {
                return false;
            }
            handsView = "curios";
            return true;
        }
        if ("tremplin".equals(view) || "course".equals(view)) {
            // une camera libre au sud du tremplin, trois blocs en l'air : lui en bas, le rail qu'il vise au-dessus
            player.setGameMode(GameType.SPECTATOR);
            net.minecraft.world.phys.Vec3 eye = pad.add(-2.0, 3.0 + player.getEyeHeight(), 9.0);
            net.minecraft.world.phys.Vec3 aim = pad.add(-3.0, 4.0, -5.0);
            double flat = Math.hypot(aim.x - eye.x, aim.z - eye.z);
            player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z,
                    (float) Math.toDegrees(Math.atan2(-(aim.x - eye.x), aim.z - eye.z)),
                    (float) -Math.toDegrees(Math.atan2(aim.y - eye.y, flat)));
            if ("course".equals(view)) {
                com.emerald.haven.quest.QuestMarkers.show(List.of(player), com.emerald.haven.quest.runs.JetRaceRun.markers(
                        com.emerald.jak.board.JetBoardCourse.rings(), 0));
            }
            handsView = null;
            return true;
        }
        // sur la planche, sept blocs a l'ouest du tremplin, face a lui
        com.emerald.jak.board.JetBoardEntity board = com.emerald.init.Jak3Registry.JET_BOARD.get().create(level);
        if (board == null) {
            return false;
        }
        board.moveTo(pad.x - 7.0, pad.y + 0.5, pad.z, -90.0F, 0.0F);
        level.addFreshEntity(board);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        player.teleportTo(level, board.getX(), board.getY() + 0.1, board.getZ(), -90.0F, 12.0F);
        player.startRiding(board, true);
        handsView = "elan".equals(view) ? "planche_avance" : "face".equals(view) ? "planche_face" : "planche";
        return true;
    }

    /** La fenetre dont l'iris se ferme au debut de la rafale (« vitre_iris »), serveur. */
    @Nullable
    private static BlockPos irisTarget;
    /** La premiere vitre de la fenetre des photos, en cellule du volume : quatre de long en z, trois de haut. */
    private static final int[] WINDOW_AT = {924, 66, 272};

    /**
     * LES VITRES DE JAK 3 (cahier §101) : une fenetre de quatre sur trois posee en travers du quai
     * est, face a la baie, ville paisible. « vitre_ouverte » la regarde depuis la rue, a sept blocs ;
     * « vitre_iris » (a nommer « ..._rafale ») : de la, l'iris se ferme au debut de la rafale ;
     * « vitre_fermee » : fermee ; « vitre_dos » : fermee, vue depuis la baie. Camera libre, a la
     * hauteur du milieu de la fenetre.
     */
    private static boolean windowReady(MinecraftServer server, ServerPlayer player, Shot shot, String view) {
        ServerLevel level = player.serverLevel();
        BlockPos base = com.emerald.haven.HavenState.get(server).origin().offset(WINDOW_AT[0], WINDOW_AT[1], WINDOW_AT[2]);
        if (PREPARED.add(shot.name())) {
            com.emerald.haven.invasion.HavenInvasion.setMode(server, com.emerald.haven.invasion.HavenInvasion.Mode.PAISIBLE, null);
            player.stopRiding();
            if (!(level.getBlockState(base).getBlock() instanceof com.emerald.block.HavenWindowBlock)) {
                BlockState placed = com.emerald.block.ModBlocks.HAVEN_WINDOW.get().defaultBlockState()
                        .setValue(com.emerald.block.HavenWindowBlock.AXIS, net.minecraft.core.Direction.Axis.Z);
                for (int dy = 0; dy < 3; dy++) {
                    for (int dz = 0; dz < 4; dz++) {
                        BlockPos at = base.offset(0, dy, dz);
                        level.setBlock(at, com.emerald.block.HavenWindowBlock.connected(level, at, placed),
                                net.minecraft.world.level.block.Block.UPDATE_ALL);
                    }
                }
                LOGGER.info("photos : fenetre de vitres posee en {}", base.toShortString());
            }
            // ouverte pour la vue d'ouverture et pour la rafale (qui la ferme), fermee sinon
            boolean wanted = view.startsWith("fermee") || view.startsWith("dos");
            if (level.getBlockEntity(base) instanceof com.emerald.block.entity.HavenWindowBlockEntity pane
                    && pane.closed() != wanted) {
                com.emerald.haven.door.HavenWindows.toggle(level, base);
            }
            return false;
        }
        player.setGameMode(GameType.SPECTATOR);
        double eye = base.getY() + 1.5;
        double cz = base.getZ() + 2.0;
        boolean back = view.startsWith("dos");
        player.teleportTo(level, back ? base.getX() - 6.5 : base.getX() + 7.5, eye - player.getEyeHeight(), cz,
                back ? -90.0F : 90.0F, 0.0F);
        irisTarget = view.startsWith("iris") ? base : null;
        burstStarted = false;
        handsView = null;
        return true;
    }

    /** Apres la prise d'un combat : ce que le joueur a encaisse. */
    private static void combatReport(Shot shot) {
        int n = Integer.parseInt(shot.biome().getPath().substring("combat".length()));
        List<String> bosses = com.emerald.game.Finale.bosses();
        String id = n / 2 < bosses.size() ? bosses.get(n / 2) : "?";
        combatActive = false;
        LOGGER.info("photos : COMBAT {} {} : {} coups, {} PV encaisses en {} s", id, n % 2 == 1 ? "geant" : "d'origine",
                combatHits, Math.round(combatDamage), COMBAT / 20);
    }

    /** Pendant un combat, chaque coup que recoit le joueur est compte, puis annule. */
    @SubscribeEvent
    public static void onIncomingDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (combatActive && event.getEntity() instanceof ServerPlayer) {
            combatDamage += event.getAmount();
            combatHits++;
            event.setCanceled(true);
        }
    }

    /** Une prise du parcours de Haven : attendre le bon moment, puis la laisser au client, interface visible. */
    private static void havenShot(MinecraftServer server, ServerPlayer player, Shot shot) {
        if (pending == null) {
            if (!havenReady(server, player, shot)) {
                if (++havenWait > HAVEN_MAX_WAIT) {
                    LOGGER.warn("photos : {} jamais prete (Haven : ville posee, lobby ouvert, joueur arrive ?), sautee",
                            shot.name());
                    havenWait = 0;
                    index++;
                }
                return;
            }
            havenWait = 0;
            pending = shot.name();
            pendingGui = shot.havenGui();
            pendingSettle = shot.havenSettle();
            taken = false;
            waited = 0;
            clientReady = 0;
            LOGGER.info("photos : {} ({}), interface visible", shot.name(), shot.biome());
            return;
        }
        ++waited;
        if (irisTarget != null && burstStarted) {
            com.emerald.haven.door.HavenWindows.toggle(player.level(), irisTarget);
            irisTarget = null;
        }
        if (heldDoor != null && waited >= heldFrom
                && player.level().getBlockEntity(heldDoor) instanceof com.emerald.block.entity.HavenDoorBlockEntity door) {
            door.trigger(player.level());
        }
        if (waited >= pendingSettle && taken) {
            heldDoor = null;
            handsView = null;
            LOGGER.info("photos : prise {} faite apres {} tiques, en {} {} {}, lacet {}, tangage {}", shot.name(), waited,
                    Math.round(player.getX() * 10) / 10.0, Math.round(player.getY() * 10) / 10.0,
                    Math.round(player.getZ() * 10) / 10.0, Math.round(player.getYRot()), Math.round(player.getXRot()));
            pending = null;
            pendingGui = false;
            pendingSettle = SETTLE;
            index++;
            if (index >= SHOTS.size()) {
                finished = true;
                LOGGER.info("photos : toutes les prises sont faites, fermeture");
            }
        }
    }

    /**
     * Le moment d'une prise de Haven. « accueil » : le joueur est arrive et son titre
     * vient d'etre joue. « qg » : le joueur est pose dans le Hip Hog, face a la borne.
     */
    private static boolean havenReady(MinecraftServer server, ServerPlayer player, Shot shot) {
        if ("victoire".equals(shot.biome().getPath())) {
            return victoryReady(server, player, shot);
        }
        if (!com.emerald.haven.Haven.is(player.level()) || !com.emerald.haven.HavenArrival.lobbyOpen(server)) {
            return false;
        }
        if ("accueil".equals(shot.biome().getPath())) {
            return com.emerald.haven.journey.HavenProgress.get(player.getUUID()).welcomed
                    && !com.emerald.haven.journey.HavenJourney.titlePending(player.getUUID());
        }
        String path = shot.biome().getPath();
        if ("envahie".equals(path)) {
            // la deuxieme arrivee : revenu de son premier Defi, la ville rouvre, envahie
            if (PREPARED.add(shot.name())) {
                com.emerald.haven.journey.HavenProgress.markReturned(player.getUUID());
                ServerLevel overworld = server.overworld();
                com.emerald.game.GameManager.clear();
                com.emerald.game.GameManager.setup(overworld, overworld.getSharedSpawnPos(), false);
                com.emerald.haven.HavenArrival.reopen(server);
                LOGGER.info("photos : {} au retour de son premier Defi, ville rouverte", player.getGameProfile().getName());
                return false;
            }
            return com.emerald.haven.journey.HavenProgress.get(player.getUUID()).invaded
                    && !com.emerald.haven.journey.HavenJourney.titlePending(player.getUUID());
        }
        if ("depart".equals(path)) {
            // l'arche du depart (HavenDeparture) : ouverte une fois, puis le joueur debout
            // devant elle, a cinq blocs, qui la regarde -- interface visible (le rappel s'y lit)
            if (PREPARED.add(shot.name())) {
                com.emerald.haven.journey.HavenDeparture.open(server, com.emerald.game.GameState.Mode.DEFI, false);
            }
            BlockPos gate = com.emerald.haven.journey.HavenDeparture.gate();
            if (gate == null) {
                return false;
            }
            net.minecraft.core.Direction facing = com.emerald.haven.journey.HavenDeparture.facing();
            ServerLevel level = (ServerLevel) player.level();
            BlockPos stand = gate.relative(facing, 5);
            for (int back = 5; back >= 3; back--) {
                BlockPos at = gate.relative(facing, back);
                if (com.emerald.haven.HavenArrival.standable(level, at)) {
                    stand = at;
                    break;
                }
            }
            player.teleportTo(level, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5,
                    facing.getOpposite().toYRot(), 8.0F);
            return true;
        }
        if ("arche".equals(path) || "portail".equals(path)) {
            return gateReady(server, player, shot, path);
        }
        if ("vol".equals(path)) {
            return theftReady(server, player, shot);
        }
        if (path.startsWith("board_")) {
            return boardReady(server, player, shot, path.substring("board_".length()));
        }
        if (path.startsWith("vitre_")) {
            return windowReady(server, player, shot, path.substring("vitre_".length()));
        }
        if (path.startsWith("faune_")) {
            // les animaux de la ville (cahier §85), poses devant la camera
            return com.emerald.haven.fauna.HavenFaunaPhotos.ready(server, player, path, PREPARED.add(shot.name()));
        }
        if (path.startsWith("quete_")) {
            // les quetes des heros (cahier §86) : heros, bateau, orbe, cibles, reperes, boutique
            return com.emerald.haven.quest.HavenQuestPhotos.ready(server, player, path, PREPARED.add(shot.name()));
        }
        if ("ratelier".equals(path) || "reprise".equals(path)) {
            BlockPos rack = com.emerald.haven.journey.HavenRack.position(server);
            if ("reprise".equals(path) && PREPARED.add(shot.name())) {
                com.emerald.haven.journey.HavenRack.take(player, rack);
            }
            return faceRack(server, player, rack);
        }
        if (shot.biome().getPath().startsWith("porte")) {
            return doorShot(server, player, shot, shot.biome().getPath().substring("porte".length()));
        }
        if (shot.biome().getPath().startsWith("coffre")) {
            // le coffre d'amenagement de l'appartement 1 (cahier §107), ouvert sur l'onglet N
            String n = shot.biome().getPath().substring("coffre".length());
            ServerLevel haven = com.emerald.haven.Haven.level(server);
            com.emerald.haven.HavenArrival.Layout rooms = com.emerald.haven.HavenArrival.layout(server);
            if (haven == null || rooms == null || rooms.rooms().isEmpty()) {
                return false;
            }
            com.emerald.haven.HavenArrival.Room room = rooms.rooms().get(0);
            com.emerald.haven.furnish.HavenApartments.keepChests(server, haven);
            BlockPos chest = com.emerald.haven.furnish.HavenApartments.chestSpot(server, haven, room);
            if (chest == null) {
                return false;
            }
            if (PREPARED.add(shot.name())) {
                // une fois : un changement de mode ou de place a chaque tique refermerait le menu
                net.minecraft.core.Direction front = com.emerald.haven.furnish.HavenApartments.toDoor(room);
                BlockPos stand = chest.relative(front, 2);
                player.teleportTo(haven, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5,
                        front.getOpposite().toYRot(), 20.0F);
                if (!n.isEmpty()) {
                    com.emerald.haven.furnish.HavenFurnish.open(player, chest, Integer.parseInt(n));
                }
            }
            return true;
        }
        boolean ring = shot.biome().getPath().startsWith("anneau_ville");
        if (ring || shot.biome().getPath().startsWith("camera")) {
            if (ring && PREPARED.add(shot.name())) {
                // le Portail de Haven (§106) : l'anneau de la ville, au QG, tenu le temps des photos
                com.emerald.haven.journey.HavenPortal.pinForPhoto(server);
            }
            // « camera2 » : la troisieme place de EMERALDWEAPONS_PHOTOS_CAMERA (« place|place|... »), « anneau_ville1 » aussi
            String rest = shot.biome().getPath().substring(ring ? "anneau_ville".length() : 6);
            String[] places = CAMERA.split("[|]");
            String[] v = places[Math.max(0, Math.min(places.length - 1, rest.isEmpty() ? 0 : Integer.parseInt(rest)))].split(",");
            if (v.length < 5) {
                LOGGER.warn("photos : camera sans place (EMERALDWEAPONS_PHOTOS_CAMERA=\"x,y,z,lacet,tangage\")");
                return false;
            }
            BlockPos o = com.emerald.haven.HavenState.get(server).origin();
            player.setGameMode(GameType.SPECTATOR);
            if (CAMERA_NIGHT) {
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.NIGHT_VISION, 20 * 120, 0, false, false));
            }
            player.teleportTo((ServerLevel) player.level(), o.getX() + Double.parseDouble(v[0].trim()),
                    o.getY() + Double.parseDouble(v[1].trim()) - player.getEyeHeight(),
                    o.getZ() + Double.parseDouble(v[2].trim()), Float.parseFloat(v[3].trim()), Float.parseFloat(v[4].trim()));
            return true;
        }
        com.emerald.haven.HavenArrival.Layout rooms = com.emerald.haven.HavenArrival.layout(server);
        if (rooms == null) {
            return false;
        }
        BlockPos origin = com.emerald.haven.HavenState.get(server).origin();
        BlockPos center = rooms.hqCenter(origin);
        BlockPos vote = rooms.votePos(origin);
        ServerLevel level = (ServerLevel) player.level();
        BlockPos feet = null;
        for (int r = 0; r <= 8 && feet == null; r++) {
            for (int dx = -r; dx <= r && feet == null; dx++) {
                for (int dz = -r; dz <= r && feet == null; dz++) {
                    for (int dy = -3; dy <= 3 && feet == null; dy++) {
                        BlockPos at = center.offset(dx, dy, dz);
                        if (rooms.inHq(origin, at.getX() + 0.5, at.getY(), at.getZ() + 0.5)
                                && com.emerald.haven.HavenArrival.standable(level, at)) {
                            feet = at;
                        }
                    }
                }
            }
        }
        if (feet == null) {
            LOGGER.warn("photos : aucune place debout dans le Hip Hog pres de {}", center.toShortString());
            return false;
        }
        double dx = vote.getX() + 0.5 - (feet.getX() + 0.5);
        double dz = vote.getZ() + 0.5 - (feet.getZ() + 0.5);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        player.teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, yaw, 10.0F);
        return true;
    }

    /**
     * La porte de victoire posee en direct : le joueur dans l'overworld, regard a l'est ; dix
     * secondes pour que le terrain se dessine ; un Defi gagne (partie lancee, ville partie,
     * Finale.victory a six blocs devant lui) ; sept secondes pour que le titre de victoire
     * s'efface. Le monde de photos garde ensuite une partie gagnee : au demarrage suivant,
     * le retour du Defi rouvre la ville (HavenReturn).
     */
    private static boolean victoryReady(MinecraftServer server, ServerPlayer player, Shot shot) {
        ServerLevel overworld = server.overworld();
        if (PREPARED.add(shot.name())) {
            BlockPos stand = com.emerald.game.WorldSetup.findOpenGround(overworld,
                    overworld.getSharedSpawnPos().offset(60, 0, 30), 16);
            player.teleportTo(overworld, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, -90.0F, 12.0F);
            victoryTicks = 0;
            victoryDone = false;
            LOGGER.info("photos : {} dans l'overworld en {}, la victoire dans dix secondes", shot.name(), stand.toShortString());
            return false;
        }
        victoryTicks++;
        if (!victoryDone && victoryTicks >= 200) {
            com.emerald.game.GameState game = com.emerald.game.GameState.get(overworld);
            game.chooseMode(com.emerald.game.GameState.Mode.DEFI);
            game.begin(overworld);
            com.emerald.haven.HavenState.get(server).setPhase(com.emerald.haven.HavenState.Phase.PARTI);
            BlockPos where = player.blockPosition().east(6);
            com.emerald.game.Finale.victory(overworld, where);
            victoryDone = true;
            victoryTicks = 0;
            BlockPos door = com.emerald.haven.journey.HavenReturn.door();
            LOGGER.info("photos : victoire, porte en {}", door);
            // la camera face a la porte (devant ou derriere : l'anneau est le meme des deux
            // cotes), a cinq a dix blocs, sur un sol, et rien entre l'oeil et le centre de l'anneau
            BlockState placed = door == null ? null : overworld.getBlockState(door);
            if (placed != null && placed.hasProperty(com.emerald.block.HavenGateBlock.FACING)) {
                net.minecraft.core.Direction facing = placed.getValue(com.emerald.block.HavenGateBlock.FACING);
                net.minecraft.world.phys.Vec3 target = net.minecraft.world.phys.Vec3.atBottomCenterOf(door).add(0.0, 1.9, 0.0);
                boolean placedCamera = false;
                for (int dist = 7; dist <= 12 && !placedCamera; dist++) {
                    for (net.minecraft.core.Direction side : new net.minecraft.core.Direction[]{facing, facing.getOpposite()}) {
                        for (int dy = 0; dy <= 6 && !placedCamera; dy++) {
                            BlockPos at = door.relative(side, dist).above(dy % 2 == 0 ? dy / 2 : -(dy + 1) / 2);
                            if (!com.emerald.haven.HavenArrival.standable(overworld, at)) {
                                continue;
                            }
                            net.minecraft.world.phys.Vec3 eye = net.minecraft.world.phys.Vec3.atBottomCenterOf(at)
                                    .add(0.0, player.getEyeHeight(), 0.0);
                            net.minecraft.world.phys.BlockHitResult hit = overworld.clip(new net.minecraft.world.level.ClipContext(
                                    eye, target, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                                    net.minecraft.world.level.ClipContext.Fluid.NONE, player));
                            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && !hit.getBlockPos().equals(door)) {
                                continue;
                            }
                            double ddx = target.x - eye.x;
                            double ddz = target.z - eye.z;
                            float yaw = (float) Math.toDegrees(Math.atan2(-ddx, ddz));
                            float pitch = (float) -Math.toDegrees(Math.atan2(target.y - eye.y, Math.sqrt(ddx * ddx + ddz * ddz)));
                            player.teleportTo(overworld, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, pitch);
                            LOGGER.info("photos : camera en {} face a la porte", at.toShortString());
                            placedCamera = true;
                        }
                        if (placedCamera) {
                            break;
                        }
                    }
                }
                if (!placedCamera) {
                    LOGGER.warn("photos : aucune vue degagee sur la porte {}", door.toShortString());
                }
            }
            return false;
        }
        return victoryDone && victoryTicks >= 140;
    }

    /**
     * Les transports, par le vrai client : une fois pose dans l'arche ouest (ou sur le plateau
     * du pied de la tour ouest, le regard en haut), c'est la tique de HavenGates qui le deplace ;
     * la prise est prete quand il est arrive (devant l'arche est ; sur la terrasse).
     */
    private static boolean gateReady(MinecraftServer server, ServerPlayer player, Shot shot, String path) {
        ServerLevel level = (ServerLevel) player.level();
        boolean arch = "arche".equals(path);
        com.emerald.haven.HavenGates.Station from = com.emerald.haven.HavenGates.station(arch ? "arche_ouest" : "tour_ouest_pied");
        com.emerald.haven.HavenGates.Station to = com.emerald.haven.HavenGates.station(arch ? "arche_est" : "tour_ouest_terrasse");
        if (from == null || to == null) {
            return false;
        }
        if (PREPARED.add(shot.name())) {
            BlockPos start = com.emerald.haven.HavenGates.position(server, from);
            player.setGameMode(GameType.ADVENTURE);
            // l'arche : dedans, face au nord ; le portail : sur le plateau, le regard en haut, face a la ville
            player.teleportTo(level, start.getX() + 0.5, start.getY() + (arch ? 0.0 : 0.25), start.getZ() + 0.5,
                    180.0F, arch ? 0.0F : -60.0F);
            LOGGER.info("photos : {} pose dans {} ({})", player.getGameProfile().getName(), from.id(), start.toShortString());
            return false;
        }
        BlockPos goal = com.emerald.haven.HavenGates.position(server, to);
        return player.blockPosition().distManhattan(goal) <= (arch ? 4 : 2);
    }

    /** Devant le comptoir, cote clients, face au ratelier : le Morph Gun pose, a hauteur d'yeux. */
    private static boolean faceRack(MinecraftServer server, ServerPlayer player, BlockPos rack) {
        com.emerald.haven.HavenArrival.Layout rooms = com.emerald.haven.HavenArrival.layout(server);
        if (rooms == null) {
            return false;
        }
        BlockPos origin = com.emerald.haven.HavenState.get(server).origin();
        ServerLevel level = (ServerLevel) player.level();
        BlockPos wanted = rack.south(3);
        BlockPos feet = null;
        for (int r = 0; r <= 3 && feet == null; r++) {
            for (int dx = -r; dx <= r && feet == null; dx++) {
                for (int dz = 0; dz <= r && feet == null; dz++) {
                    for (int dy = -3; dy <= 3 && feet == null; dy++) {
                        BlockPos at = wanted.offset(dx, dy, dz);
                        if (rooms.inHq(origin, at.getX() + 0.5, at.getY(), at.getZ() + 0.5)
                                && com.emerald.haven.HavenArrival.standable(level, at)) {
                            feet = at;
                        }
                    }
                }
            }
        }
        if (feet == null) {
            LOGGER.warn("photos : aucune place debout devant le ratelier {}", rack.toShortString());
            return false;
        }
        double dx = rack.getX() + 0.5 - (feet.getX() + 0.5);
        double dz = rack.getZ() + 0.5 - (feet.getZ() + 0.5);
        double dy = rack.getY() + 0.85 - (feet.getY() + player.getEyeHeight());
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        player.teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, yaw, pitch);
        return true;
    }

    /** Le vol des prises « ailes:vol » : un cercle au-dessus de l'estrade, a cette hauteur et de ce rayon. */
    private static final double ORBIT_HEIGHT = 24.0;
    private static final double ORBIT_RADIUS = 6.0;
    /** Blocs par tique sur le cercle. */
    private static final double ORBIT_SPEED = 0.35;
    private static double orbitAngle;

    /**
     * LES AILES DU JOUEUR (cahier §96). « ailes:dos » : le joueur debout sur l'estrade de la
     * vitrine, vu de dos ; « dos_nuit », « vol_nuit » : a minuit ; « vol » : en vol d'elytre, en rond
     * au-dessus de l'estrade, le regard toujours au nord -- la camera derriere lui voit la trainee
     * se courber a cote, et le terrain reste le meme. Le palier est la hauteur de la prise
     * (« nom@ailes:dos@20 », +20 par defaut) ; l'apparence suit la barre (« ailes:dos/obscures »).
     */
    /** La voiture a faire exploser au debut de la rafale (« dos_explosion »), serveur. */
    @Nullable
    private static com.emerald.jak.vehicle.JakVehicleEntity explosionTarget;
    /** Les prises « coffre_alt » et « inventaire_suppr » (cahier 112) : leur compte, pour le journal. */
    @Nullable
    private static String quickView;

    /** Le butin du coffre des prises « menu_coffre... » : de la pierre en trois piles, des diamants. */
    private static net.minecraft.world.SimpleContainer lootChest() {
        net.minecraft.world.SimpleContainer loot = new net.minecraft.world.SimpleContainer(27);
        Object[][] contents = {
                {0, net.minecraft.world.item.Items.COBBLESTONE, 64}, {2, net.minecraft.world.item.Items.GOLD_INGOT, 12},
                {4, net.minecraft.world.item.Items.COBBLESTONE, 64}, {10, net.minecraft.world.item.Items.DIAMOND, 3},
                {13, net.minecraft.world.item.Items.COBBLESTONE, 37}, {16, net.minecraft.world.item.Items.STRING, 9},
                {19, net.minecraft.world.item.Items.ROTTEN_FLESH, 20}, {21, net.minecraft.world.item.Items.BONE, 7},
                {25, net.minecraft.world.item.Items.IRON_INGOT, 30}};
        for (Object[] entry : contents) {
            loot.setItem((Integer) entry[0], new net.minecraft.world.item.ItemStack(
                    (net.minecraft.world.item.Item) entry[1], (Integer) entry[2]));
        }
        return loot;
    }

    /** Apres le geste du client : ce que le sac et la poubelle tiennent. */
    private static void quickReport(ServerPlayer player) {
        int stone = 0;
        int diamonds = 0;
        List<com.emerald.menu.bag.Bag> bags = com.emerald.menu.bag.Bags.scan(player, 1);
        for (int slot = 0; !bags.isEmpty() && slot < bags.get(0).size(); slot++) {
            net.minecraft.world.item.ItemStack stack = bags.get(0).get(slot);
            if (stack.is(net.minecraft.world.item.Items.COBBLESTONE)) {
                stone += stack.getCount();
            } else if (stack.is(net.minecraft.world.item.Items.DIAMOND)) {
                diamonds += stack.getCount();
            }
        }
        String trash = player.containerMenu instanceof com.emerald.menu.ArcInventoryMenu arc ? arc.trashed().toString() : "-";
        int planks = com.emerald.item.Stash.count(player, net.minecraft.world.item.Items.OAK_PLANKS);
        LOGGER.info("photos : {} -- au sac {} pierres et {} diamants, a la poubelle {}, planches {}, ecran {}", quickView,
                stone, diamonds, trash, planks, player.containerMenu.getClass().getSimpleName());
        quickView = null;
    }

    /** La tique des prises « inventaire_ceinture... » ou la ceinture de Relics est remplacee, ecran ouvert. */
    private static int beltSwapAt;
    /** Ou le panneau des artefacts defile avant le remplacement : « belt », ou le bas (null). */
    @Nullable
    private static String beltView;
    /** Les cases de charme juste avant le remplacement, pour le journal. */
    private static int charmsBefore;
    /** Le client ne prend pas la prise d'ecran avant cette tique (holdsScreen). */
    private static volatile int holdUntil;

    /**
     * LE PLANTAGE DU 29 SEPT., rejoue : la ceinture de cuir de Relics (des cases de CHARME en plus)
     * remplacee par la Warp Drive d'Artifacts pendant que l'inventaire d'Arcencium est ouvert. Vingt
     * tiques avant, les charmes de la ceinture sont la : le panneau defile vers les ceintures, ou
     * jusqu'en bas ; puis le remplacement ; dix tiques apres, le compte des charmes ; la prise enfin.
     */
    private static void beltSteps(ServerPlayer player) {
        if (waited == beltSwapAt - 20 && player.containerMenu instanceof com.emerald.menu.ArcInventoryMenu menu
                && menu.curios() != null) {
            List<com.emerald.menu.curio.CurioRef> refs = menu.curios().refs();
            int row = 99;                                           // le bas : le serveur borne
            for (int i = 0; "belt".equals(beltView) && i < refs.size(); i++) {
                if ("belt".equals(refs.get(i).identifier())) {
                    row = i / com.emerald.menu.curio.CurioPanel.COLS;
                    break;
                }
            }
            menu.clickMenuButton(player, com.emerald.menu.curio.CurioPanel.BUTTON_ROW + row);
            menu.broadcastChanges();
        }
        if (waited == beltSwapAt) {
            charmsBefore = com.emerald.menu.curio.CurioPanel.slotCount(player, "charm");
            java.util.Optional<net.minecraft.world.item.Item> leather = BuiltInRegistries.ITEM.getOptional(
                    ResourceLocation.parse("relics:leather_belt"));
            java.util.Optional<net.minecraft.world.item.Item> warp = BuiltInRegistries.ITEM.getOptional(
                    ResourceLocation.parse("artifacts:warp_drive"));
            int removed = leather.map(item -> com.emerald.item.CuriosStash.unequip(player, item)).orElse(0);
            boolean put = warp.map(item -> com.emerald.item.CuriosStash.equip(player, "belt",
                    new net.minecraft.world.item.ItemStack(item))).orElse(false);
            LOGGER.info("photos : ceinture de cuir retiree ({}), Warp Drive posee ({}), ecran {}", removed, put,
                    player.containerMenu.getClass().getSimpleName());
        }
        if (waited == beltSwapAt + 10) {
            LOGGER.info("photos : cases de charme {} -> {} apres le remplacement, ecran {}", charmsBefore,
                    com.emerald.menu.curio.CurioPanel.slotCount(player, "charm"),
                    player.containerMenu.getClass().getSimpleName());
            beltSwapAt = 0;
        }
    }
    /** Le client a commence une rafale (PhotoClient). */
    private static volatile boolean burstStarted;

    /** Le client commence une rafale : ce qui doit s'y passer part maintenant. */
    public static void burstStarted() {
        burstStarted = true;
    }

    /**
     * UN VEHICULE DE HAVEN, LE JOUEUR AU VOLANT (cahier §98). « vehicule:carc/conducteur » : la
     * vue du conducteur, en premiere personne -- pour le capot ; « /dos » : la camera des
     * vehicules, derriere ; « _nuit » a la fin : a minuit ; « /dos_explosion » : une carb posee
     * a cote explose au debut de la rafale. Le palier de la prise est la sante, en
     * centiemes (« vehicule:cara/dos@40 » : MAL, et sa fumee). Le vehicule est pose sur
     * l'estrade, le nez au nord, et le joueur y monte ; ceux des prises d'avant sont retires.
     */
    private static boolean placeVehicle(ServerLevel level, ServerPlayer player, Shot shot) {
        if (stage == null) {
            placeShowcase(level, player, new Shot(shot.name(), ResourceLocation.fromNamespaceAndPath("vitrine", "face"), 0));
        }
        String path = shot.biome().getPath();
        int cut = path.indexOf('/');
        String model = cut < 0 ? path : path.substring(0, cut);
        String view = cut < 0 ? "conducteur" : path.substring(cut + 1);
        if (!com.emerald.jak.vehicle.JakVehicleEntity.isModel(model)) {
            return false;
        }
        player.stopRiding();
        for (com.emerald.jak.vehicle.JakVehicleEntity old : level.getEntitiesOfClass(
                com.emerald.jak.vehicle.JakVehicleEntity.class, new net.minecraft.world.phys.AABB(stage).inflate(48.0))) {
            old.ejectPassengers();
            old.discard();
        }
        com.emerald.jak.vehicle.JakVehicleEntity car = com.emerald.init.Jak3Registry.JAK_VEHICLE.get().create(level);
        if (car == null) {
            return false;
        }
        car.setModel(model);
        car.moveTo(stage.getX() + 0.5, stage.getY() + com.emerald.jak.vehicle.JakVehicleEntity.bottom(model),
                stage.getZ() + 0.5, 180.0F, 0.0F);
        if (shot.height() > 0) {
            car.setHealth(shot.height() / 100.0F);
        }
        level.addFreshEntity(car);
        explosionTarget = null;
        burstStarted = false;
        if (view.contains("explosion")) {
            com.emerald.jak.vehicle.JakVehicleEntity target = com.emerald.init.Jak3Registry.JAK_VEHICLE.get().create(level);
            if (target != null) {
                target.setModel("carb");
                // a cote, sur l'estrade (quinze blocs sur dix) : posee devant, elle tombait dans le vide
                target.moveTo(stage.getX() + 0.5 - 6.0, stage.getY() + com.emerald.jak.vehicle.JakVehicleEntity.bottom("carb"),
                        stage.getZ() + 0.5 - 1.0, 180.0F, 0.0F);
                level.addFreshEntity(target);
                explosionTarget = target;
            }
        }
        run(level.getServer(), view.endsWith("nuit") ? "time set 18000" : "time set 6000");
        player.setGameMode(GameType.SURVIVAL);
        player.getAbilities().invulnerable = true;
        player.onUpdateAbilities();
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        player.teleportTo(level, car.getX(), car.getY() + 1.0, car.getZ(), 180.0F, 6.0F);
        player.startRiding(car, true);
        handsView = view;
        // au volant, l'interface a l'ecran : l'indice du conducteur dit la zone et l'etat
        pendingGui = view.startsWith("conducteur");
        LOGGER.info("photos : {} (vehicule {}, {})", shot.name(), model, view);
        return true;
    }

    private static boolean placeWings(ServerLevel level, ServerPlayer player, Shot shot) {
        if (stage == null) {
            placeShowcase(level, player, new Shot(shot.name(), ResourceLocation.fromNamespaceAndPath("vitrine", "face"), 0));
        }
        for (net.minecraft.world.entity.Entity old : level.getEntities((net.minecraft.world.entity.Entity) null,
                new net.minecraft.world.phys.AABB(stage).inflate(24), e -> !(e instanceof ServerPlayer))) {
            old.discard();
        }
        String path = shot.biome().getPath();
        int cut = path.indexOf('/');
        String view = cut < 0 ? path : path.substring(0, cut);
        com.emerald.specialization.WingSkin skin = cut < 0 ? null
                : com.emerald.specialization.WingSkin.byId(path.substring(cut + 1));
        if (skin == null) {
            skin = com.emerald.specialization.WingSkin.PRISMATIQUES;
        }
        int wingLevel = shot.height() > 0 ? shot.height() : com.emerald.specialization.Specialization.MAX;
        com.emerald.specialization.Specialization.set(player, wingLevel, skin);
        run(level.getServer(), view.endsWith("nuit") ? "time set 18000" : "time set 6000");
        player.setGameMode(GameType.SURVIVAL);
        player.getAbilities().invulnerable = true;
        player.onUpdateAbilities();
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        if (view.startsWith("vol")) {
            orbitAngle = 0.0;
            player.teleportTo(level, stage.getX() + 0.5 + ORBIT_RADIUS, stage.getY() + ORBIT_HEIGHT,
                    stage.getZ() + 0.5, 180.0F, 0.0F);
        } else {
            player.teleportTo(level, stage.getX() + 0.5, stage.getY(), stage.getZ() - 2.5, 180.0F, 8.0F);
        }
        handsView = view;
        pendingGui = false;
        LOGGER.info("photos : {} (ailes +{} {}, {})", shot.name(), wingLevel, skin.id(), view);
        return true;
    }

    /**
     * Une tique de vol sur le cercle : le vol d'elytre des ailes +20 tenu, la vitesse TANGENTE au
     * cercle, reguliere. (Une vitesse vers le point suivant tremblait : la position que le serveur
     * connait a une tique de retard sur le client, le joueur roulait et la trainee zigzaguait.)
     */
    private static void orbit(ServerPlayer player) {
        if (!com.emerald.specialization.WingsFlight.flying(player)) {
            com.emerald.specialization.WingsFlight.start(player);
        }
        orbitAngle += ORBIT_SPEED / ORBIT_RADIUS;
        player.setDeltaMovement(-Math.sin(orbitAngle) * ORBIT_SPEED, 0.0, Math.cos(orbitAngle) * ORBIT_SPEED);
        player.hurtMarked = true;
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
    }

    /** Le joueur au-dessus du biome, sur le sol, regard vers l'est ; plonge s'il est en hauteur. */
    private static boolean place(MinecraftServer server, ServerLevel level, ServerPlayer player, Shot shot) {
        if (shot.showcase()) {
            return placeShowcase(level, player, shot);
        }
        if (shot.glow()) {
            return placeGlow(level, player, shot);
        }
        if (shot.effect()) {
            return placeEffect(level, player, shot);
        }
        if (shot.aurore()) {
            return placeAurore(level, player, shot);
        }
        if (shot.hands()) {
            return placeHands(level, player, shot);
        }
        if (shot.screen()) {
            return placeScreen(level, player, shot);
        }
        if (shot.wings()) {
            return placeWings(level, player, shot);
        }
        if (shot.vehicle()) {
            return placeVehicle(level, player, shot);
        }
        if (shot.gate()) {
            return placeGate(level, player, shot);
        }
        if (shot.eclipse()) {
            return placeEclipse(level, player, shot);
        }
        if ("lieu".equals(shot.biome().getNamespace())) {
            BlockPos near = player.blockPosition();
            if (!ORIGIN.isEmpty()) {
                String[] xz = ORIGIN.split(",");
                near = new BlockPos(Integer.parseInt(xz[0].trim()), 64, Integer.parseInt(xz[1].trim()));
            }
            return PhotoPlaces.go(level, player, near, shot.biome().getPath(), shot.height());
        }
        if ("faille".equals(shot.biome().getNamespace())) {
            String[] asked = shot.biome().getPath().split("/passe", 2);
            boolean back = "retour".equals(asked[0]);
            if (back) {
                // il se tourne vers la faille de retour, et la prendra pendant la rafale
                List<Vec3> doors = com.emerald.weather.Rifts.placesForAutotest(com.emerald.weather.Rifts.Kind.BACK);
                doors = doors.stream().sorted(java.util.Comparator.comparingDouble(d -> d.distanceToSqr(player.position()))).toList();
                if (doors.isEmpty()) {
                    return false;
                }
                Vec3 to = doors.get(0).subtract(player.position());
                player.teleportTo(level, player.getX(), player.getY(), player.getZ(), (float) Math.toDegrees(Math.atan2(-to.x, to.z)), 0.0F);
            } else if (!asked[0].isEmpty() && !"rien".equals(asked[0])) {
                PhotoPlaces.rifts(level, player, asked[0]);
            }
            pendingSettle = shot.height() > 0 ? shot.height() : 120;
            if (asked.length > 1) {
                // la rafale commence : il marche droit devant lui, dans la faille
                player.setGameMode(GameType.SURVIVAL);
                player.getAbilities().invulnerable = true;
                burstStarted = false;
                double[] at = {player.getX(), player.getZ(), 1};
                Vec3 way = Vec3.directionFromRotation(0.0F, player.getYRot());
                effectStep = t -> {
                    if (!burstStarted || at[2] == 0 || t > 400) {
                        return;
                    }
                    if (Math.hypot(player.getX() - at[0], player.getZ() - at[1]) > 6.0 || Math.abs(player.getDeltaMovement().y) > 0.6) {
                        at[2] = 0;                         // passe
                        LOGGER.info("photos : de l'autre cote, en {}", player.position());
                        return;
                    }
                    at[0] += way.x * 0.30;
                    at[1] += way.z * 0.30;
                    player.teleportTo(level, at[0], back ? player.getY()
                            : com.emerald.game.WorldSetup.surfaceY(level, (int) Math.floor(at[0]), (int) Math.floor(at[1])),
                            at[1], player.getYRot(), player.getXRot());
                };
            }
            return true;
        }
        if (shot.battue()) {
            // LA BOUSSOLE DE LA BATTUE (cahier §113) : la Battue se leve la ou se tient le
            // joueur, la Proie apparait au loin, et l'on prend l'ecran avec l'interface
            if (PREPARED.add("battue")) {
                player.setGameMode(GameType.SURVIVAL);
                player.getAbilities().invulnerable = true;
                com.emerald.weather.WeatherManager.force(level, com.emerald.weather.Weather.BATTUE, 20 * 280);
            }
            float yaw = shot.biome().getPath().endsWith("dos") ? player.getYRot() + 180.0F : player.getYRot();
            player.teleportTo(level, player.getX(), player.getY(), player.getZ(), yaw, 0.0F);
            pendingGui = true;
            return true;
        }
        if (shot.weather()) {
            // « orage » lance la meteo ; un suffixe reprend celle en cours : « _2 » un quart de tour plus
            // loin, « _ciel » face a la piece du ciel, « _chute » un meteore (ou un choc) devant soi ; « _abri », « _grotte »,
            // « _eau » : dans une cabane a fenetres, dans une salle sous la terre, dans un bassin -- la ou le ciel peint se retient ;
            // « _nether » : hors du monde, ou aucune meteo ne doit suivre le joueur ; « _fissure », « _cede », « _gouffre » : la terre qui se
            // fend, l'instant ou elle cede, le trou qu'elle laisse ; « _charge », « _eclair », « _onde » : la foudre a dix pas
            String[] parts = shot.biome().getPath().split("_(?=2$|ciel$|chute$|impact$|choc$|sol$|abri$|grotte$|eau$|nether$|fissure$|cede$|gouffre$|charge$|eclair$|onde$)");
            String view = parts.length > 1 ? parts[1] : "";
            if (view.isEmpty()) {
                player.setGameMode(GameType.SURVIVAL);
                player.getAbilities().invulnerable = true;
                // les horreurs de la prise d'avant, et ce qu'elles ont colle au joueur (des mouches), n'ont rien a faire sur celle-ci
                player.removeAllEffects();
                level.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, player.getBoundingBox().inflate(64.0))
                        .forEach(net.minecraft.world.entity.Entity::discard);
                for (com.emerald.weather.Weather weather : com.emerald.weather.Weather.values()) {
                    if (weather.id().equals(parts[0])) {
                        com.emerald.weather.WeatherManager.force(level, weather, 20 * 280);
                    }
                }
            }
            float yaw = player.getYRot() + ("2".equals(view) ? 90.0F : 0.0F);
            float pitch = view.isEmpty() ? 4.0F : -8.0F;
            // la precedente finit de tomber (cinq secondes), la nouvelle se leve (huit)
            pendingSettle = view.isEmpty() ? 300 : 40;
            if ("ciel".equals(view)) {
                yaw = switch (parts[0]) {
                    case "eclipse" -> 160.0F;
                    case "dechirure" -> 180.0F;
                    case "embellie" -> 90.0F;
                    case "heure_doree" -> 80.0F;
                    case "battue" -> 272.0F;
                    default -> yaw;
                };
                pitch = "dechirure".equals(parts[0]) ? -44.0F : -26.0F;
            }
            if ("eclipse".equals(parts[0])) {
                for (net.minecraft.world.entity.Entity near : level.getEntities(player, player.getBoundingBox().inflate(48.0))) {
                    LOGGER.info("photos : pres de l'eclipse, {} en {}", near.getType(), near.position());
                }
            }
            if ("chute".equals(view)) {
                double rad = Math.toRadians(yaw);
                BlockPos at = BlockPos.containing(player.getX() - Math.sin(rad) * 26.0, 0, player.getZ() + Math.cos(rad) * 26.0);
                com.emerald.weather.WeatherEffects.debugMeteor(level, new BlockPos(at.getX(),
                        com.emerald.game.WorldSetup.surfaceY(level, at.getX(), at.getZ()), at.getZ()),
                        -Math.sin(rad) * 60.0 + Math.cos(rad) * 45.0, Math.cos(rad) * 60.0 + Math.sin(rad) * 45.0);
                pitch = -14.0F;
                pendingSettle = 72;
            }
            if ("choc".equals(view)) {
                // le choc de gravite de la Dechirure : la prise tombe a la fin de son annonce
                com.emerald.weather.GravityShock.debugSoon(level);
                yaw = 180.0F;
                pitch = -26.0F;
                pendingSettle = 54;
            }
            if ("sol".equals(view)) {
                pitch = 16.0F;
            }
            if ("charge".equals(view) || "eclair".equals(view) || "onde".equals(view)) {
                // la foudre a dix pas : son annonce, le coup, et l'onde de l'eclair jaune
                boolean storm = parts[0].equals("orage");
                double rad = Math.toRadians(yaw);
                int bx = (int) Math.floor(player.getX() - Math.sin(rad) * 10.0);
                int bz = (int) Math.floor(player.getZ() + Math.cos(rad) * 10.0);
                BlockPos spot = new BlockPos(bx, com.emerald.game.WorldSetup.surfaceY(level, bx, bz), bz);
                pitch = 6.0F;
                pendingSettle = 44 + ("charge".equals(view) ? 45 : "onde".equals(view) ? 13 : 3);
                effectStep = w -> {
                    if (w == 44) {
                        com.emerald.weather.WeatherEffects.debugStrike(level, spot, storm ? com.emerald.weather.ArcenciumBoltEntity.Variant.ORAGE
                                : "onde".equals(view) ? com.emerald.weather.ArcenciumBoltEntity.Variant.YELLOW : com.emerald.weather.ArcenciumBoltEntity.Variant.RED, "charge".equals(view));
                    }
                };
            }
            if ("fissure".equals(view) || "cede".equals(view)) {
                // le client met quarante tiques a se dire pret : la terre se fend apres, et la prise tombe a l'age voulu ;
                // sur le sol le plus plat des environs, car un talus suffit a cacher la fente
                BlockPos flat = flatGround(level, player.blockPosition());
                yaw = 24.0F;
                double back = Math.toRadians(yaw);
                double px = flat.getX() + 0.5 + Math.sin(back) * 11.4;
                double pz = flat.getZ() + 0.5 - Math.cos(back) * 11.4;
                player.setGameMode(GameType.SPECTATOR);
                player.teleportTo(level, px, flat.getY() + 1.9, pz, yaw, 20.0F);
                pitch = 20.0F;
                pendingSettle = 44 + ("cede".equals(view) ? 40 : 26);
                effectStep = w -> {
                    if (w == 44) {
                        com.emerald.weather.WeatherEffects.debugFissure(level, player, "grande");
                    }
                };
            }
            if ("gouffre".equals(view)) {
                // le trou que la prise d'avant a ouvert, vu de son bord
                double[] last = com.emerald.weather.WeatherEffects.lastFissure();
                yaw = player.getYRot();
                pitch = 34.0F;
                if (last != null) {
                    double px = last[0] - Math.cos(last[2] + 0.35) * 6.2;
                    double pz = last[1] - Math.sin(last[2] + 0.35) * 6.2;
                    yaw = (float) Math.toDegrees(Math.atan2(-(last[0] - px), last[1] - pz));
                    pitch = 42.0F;
                    player.setGameMode(GameType.SPECTATOR);
                    player.teleportTo(level, px, last[3] + 3.2, pz, yaw, pitch);
                }
                pendingSettle = 50;
            }
            if ("nether".equals(view)) {
                player.setGameMode(GameType.SPECTATOR);
                player.teleportTo(level.getServer().getLevel(net.minecraft.world.level.Level.NETHER), 0.5, 70.0, 0.5, yaw, 0.0F);
                pendingSettle = 200;
                return true;
            }
            if ("abri".equals(view) || "grotte".equals(view) || "eau".equals(view)) {
                BlockPos at = player.blockPosition().below("grotte".equals(view) ? 26 : 0);
                java.util.function.Consumer<String> fill = box -> run(level.getServer(), "fill " + box);
                if ("eau".equals(view)) {
                    fill.accept(box(at, -6, -1, -6, 6, 5, 6) + " glass hollow");
                    fill.accept(box(at, -5, 0, -5, 5, 4, 5) + " water");
                } else {
                    fill.accept(box(at, -5, -1, -5, 5, 4, 5) + " oak_planks hollow");
                    if ("abri".equals(view)) {
                        fill.accept(box(at, -5, 1, -3, 5, 2, 3) + " glass replace oak_planks");
                        fill.accept(box(at, -3, 1, -5, 3, 2, 5) + " glass replace oak_planks");
                    }
                    fill.accept(box(at, -4, 3, -4, -4, 3, -4) + " glowstone");
                }
                player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, "eau".equals(view) ? -18.0F : 0.0F);
                pendingSettle = 130;
                return true;
            }
            if ("impact".equals(view)) {
                pitch = 6.0F;
                pendingSettle = 34;
            }
            player.teleportTo(level, player.getX(), player.getY(), player.getZ(), yaw, pitch);
            return true;
        }
        if (shot.casting()) {
            return placeCasting(level, player, shot);
        }
        if (shot.sanctuary()) {
            return placeSanctuary(level, player, shot);
        }
        if (shot.arena()) {
            return placeArena(level, player, shot);
        }
        BlockPos from = player.blockPosition();
        if (!ORIGIN.isEmpty()) {
            String[] xz = ORIGIN.split(",");
            from = new BlockPos(Integer.parseInt(xz[0].trim()), 64, Integer.parseInt(xz[1].trim()));
        }
        ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, shot.biome());
        BlockPos at;
        if (key.equals(com.emerald.world.forest.ArcenciumForest.BIOME)) {
            // au coeur de la foret, un peu plus loin a chaque prise
            at = com.emerald.world.forest.ArcenciumForest.nearest(level, from, 3);
            at = at == null ? null : at.offset(37 * (index % 5) - 74, 0, 53 * (index % 4) - 80);
        } else {
            Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(holder -> holder.is(key), from, 6400, 32, 64);
            at = found == null ? null : found.getFirst();
        }
        if (at == null) {
            return false;
        }
        // les troncons autour se generent d'abord : le client les recevra finis
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                level.getChunk((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz);
            }
        }
        Spot spot = standingSpot(level, at);
        BlockPos feet = spot.feet();
        float pitch = shot.height() > 0 ? (float) Math.min(60.0, 10.0 + shot.height()) : 0.0F;
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, feet.getX() + 0.5, feet.getY() + shot.height(), feet.getZ() + 0.5, spot.yaw(), pitch);
        LOGGER.info("photos : {} ({}) en {} {} {}", shot.name(), shot.biome(), feet.getX(), feet.getY() + shot.height(),
                feet.getZ());
        return true;
    }

    /** Une boite de blocs autour d'un point, telle que la commande « fill » la veut. */
    private static String box(BlockPos at, int x0, int y0, int z0, int x1, int y1, int z1) {
        return (at.getX() + x0) + " " + (at.getY() + y0) + " " + (at.getZ() + z0) + " " + (at.getX() + x1) + " " + (at.getY() + y1) + " " + (at.getZ() + z1);
    }

    /** Une place et la direction du regard. */
    private record Spot(BlockPos feet, float yaw) {
    }

    /** Huit directions : le lacet de Minecraft et le pas en x et z. */
    private static final int[][] DIRECTIONS = {{0, 0, 1}, {-45, 1, 1}, {-90, 1, 0}, {-135, 1, -1},
            {180, 0, -1}, {135, -1, -1}, {90, -1, 0}, {45, -1, 1}};

    /**
     * Une place ou se tenir, sur le VRAI sol, pres du point : pas sur une cime, pas dans un
     * tronc, et le regard vers le cote le plus degage. Les branches de Dynamic Trees
     * comptent comme des blocs pour les cartes de hauteur : la premiere serie posait le
     * joueur sur les arbres, regard vers le ciel ; la deuxieme l'a colle une fois contre un
     * talus, le nez dans la terre.
     */
    private static Spot standingSpot(ServerLevel level, BlockPos at) {
        Spot fallback = null;
        for (int r = 0; r <= 24; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    int x = at.getX() + dx;
                    int z = at.getZ() + dz;
                    int ground = groundY(level, x, z);
                    BlockPos feet = new BlockPos(x, ground + 1, z);
                    if (!free(level, feet) || !free(level, feet.above())
                            || !level.getFluidState(feet.below()).isEmpty()) {
                        continue;             // pas sur l'eau : le joueur y coulait, et la prise montrait des algues
                    }
                    // la direction ou l'oeil voit le plus loin, sur dix blocs
                    int best = -1;
                    float yaw = -90.0F;
                    for (int[] d : DIRECTIONS) {
                        int open = 0;
                        while (open < 10 && free(level, feet.offset(d[1] * (open + 1), 1, d[2] * (open + 1)))) {
                            open++;
                        }
                        if (open > best) {
                            best = open;
                            yaw = d[0];
                        }
                    }
                    if (best >= 6) {
                        return new Spot(feet, yaw);
                    }
                    if (fallback == null) {
                        fallback = new Spot(feet, yaw);
                    }
                }
            }
        }
        return fallback != null ? fallback
                : new Spot(new BlockPos(at.getX(), groundY(level, at.getX(), at.getZ()) + 1, at.getZ()), -90.0F);
    }

    /** Le sol le plus plat, au sec, a quarante blocs a la ronde : le milieu d'un carre de vingt blocs ou rien ne depasse. */
    private static BlockPos flatGround(ServerLevel level, BlockPos from) {
        int half = 25;
        int[][] tall = new int[half * 2 + 1][half * 2 + 1];
        boolean[][] wet = new boolean[half * 2 + 1][half * 2 + 1];
        for (int i = 0; i <= half * 2; i++) {
            for (int j = 0; j <= half * 2; j++) {
                int x = from.getX() + (i - half) * 2;
                int z = from.getZ() + (j - half) * 2;
                tall[i][j] = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                wet[i][j] = !level.getFluidState(new BlockPos(x, tall[i][j] - 1, z)).isEmpty();
            }
        }
        double best = Double.MAX_VALUE;
        BlockPos out = from;
        for (int i = 5; i <= half * 2 - 5; i++) {
            for (int j = 5; j <= half * 2 - 5; j++) {
                double score = 0.02 * (Math.abs(i - half) + Math.abs(j - half));
                for (int a = -5; a <= 5; a++) {
                    for (int b = -5; b <= 5; b++) {
                        score += Math.abs(tall[i + a][j + b] - tall[i][j]) + (wet[i + a][j + b] ? 4.0 : 0.0);
                    }
                }
                if (score < best) {
                    best = score;
                    out = new BlockPos(from.getX() + (i - half) * 2, tall[i][j], from.getZ() + (j - half) * 2);
                }
            }
        }
        LOGGER.info("photos : le sol le plus plat est en {} (ecart {})", out, String.format("%.1f", best));
        return out;
    }

    /** Le sol sous les arbres : on descend a travers l'air, les feuilles, les troncs et les branches. */
    private static int groundY(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x,
                level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
        int floor = Math.max(level.getMinBuildHeight(), pos.getY() - 80);
        while (pos.getY() > floor) {
            BlockState state = level.getBlockState(pos);
            String namespace = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace();
            boolean tree = state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || namespace.startsWith("dynamictrees");
            if (!state.isAir() && !tree && !state.canBeReplaced() && state.isCollisionShapeFullBlock(level, pos)) {
                return pos.getY();
            }
            if (!state.getFluidState().isEmpty()) {
                return pos.getY();
            }
            pos.move(0, -1, 0);
        }
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty());
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ticks = 0;
    }

}
