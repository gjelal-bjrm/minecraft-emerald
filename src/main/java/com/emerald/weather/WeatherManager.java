package com.emerald.weather;

import com.emerald.game.GamePhase;
import com.emerald.game.GameManager;
import com.emerald.game.GameState;
import com.emerald.item.ModItems;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.network.WeatherSyncPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Le cycle meteorologique du Mode Arcencium.
 *
 * La meteo est GLOBALE -- elle touche toute la zone en meme temps -- et
 * PROGRESSIVE : le tirage suit la phase de la partie, si bien que les douces
 * ouvrent le jeu et que l'Assaut ne connait plus que les tempetes. Toute
 * meteo agressive s'annonce quinze secondes a l'avance et se termine par
 * l'Embellie, une accalmie ou plus rien n'apparait.
 *
 * L'etat est volatil comme celui des sieges : une tempete interrompue par un
 * arret du serveur disparait, sans rien laisser derriere elle a nettoyer.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class WeatherManager {

    /**
     * Le preavis avant toute meteo tiree au sort : DIX A QUINZE SECONDES.
     *
     * Une duree variable, et non quinze secondes pile : un preavis constant se
     * compte, et se compter enleve le peu d'inquietude que le presage installe.
     */
    private static final int WARNING_MIN = 10 * 20;
    private static final int WARNING_SPAN = 5 * 20;

    private static Weather current = Weather.CLEAR;
    private static int remaining;
    private static long startedAt;
    @Nullable
    private static Weather pending;
    private static int warningTicks;
    private static int gapTicks = 200;
    private static Weather lastRolled = Weather.CLEAR;
    /**
     * LE CYCLE D'OUVERTURE, demande par le joueur le 24 septembre : « quand
     * on debute une partie, en mode defi ou en mode normal, on commence par
     * l'Aurore, apres la Battue, apres l'Heure Doree, et apres une meteo plus
     * agressive, la Nuit d'Arcencium ». Les quatre tombent dans cet ordre,
     * une fois par partie ; le tirage au sort ne reprend qu'apres.
     *
     * L'ordre apprend le mode dans le bon sens : la mine (l'Aurore montre les
     * filons), la chasse (la Battue detoure les betes), la forge (l'Heure
     * Doree ouvre l'atelier a qui a de quoi forger), puis le premier vrai
     * danger. Avec les ecarts d'aujourd'hui, la Nuit tombe vers la trentieme
     * minute, juste apres l'ouverture de la Montee ou elle etait deja prevue.
     * Le pas du cycle est sauvegarde avec la partie (GameState.opening) : une
     * partie reprise ne rejoue pas l'ouverture.
     */
    private static final List<Weather> OPENING = List.of(
            Weather.AURORE, Weather.BATTUE, Weather.HEURE_DOREE, Weather.NUIT);
    private static long savedDayTime = -1;
    /** L'heure posee par la meteo en cours : les ciels qui doivent durer la gardent (holdSky). */
    private static long clockAt = -1;

    private WeatherManager() {
    }

    public static Weather current() {
        return current;
    }

    /** Ce qu'il reste de la meteo en cours, en tiques ; zero hors meteo. */
    public static int remainingTicks() {
        return current.real() ? remaining : 0;
    }

    public static boolean isEmbellie() {
        return current == Weather.EMBELLIE;
    }

    // ------------------------------------------------------------- le tick

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !level.dimension().equals(Level.OVERWORLD)) {
            return;
        }
        // Mode eteint : on ne PLANIFIE rien, mais une meteo forcee a la commande
        // vit normalement, et les fissures aussi. Sans cela, le joueur qui teste
        // en exploration libre voyait la meteo annoncee sans aucun de ses effets
        // serveur -- ni foudre, ni secousse, ni fissure.
        boolean off = com.emerald.game.ModeSwitch.off();
        WeatherEffects.tickFissures(level);      // avec ou sans tempete
        Rifts.tick(level);                       // de meme : un vol se finit, une faille de retour attend
        // PENDANT LE COMBAT DU BOSS, LE CIEL EST A LUI (cahier §133) : la meteo en cours cede la place, aucune autre ne vient
        boolean duel = com.emerald.game.ArenaHazards.fighting();
        if (duel && !off && (current.real() || pending != null)) {
            stop(level);
        }
        if (current.real()) {
            WeatherEffects.tick(level, current);
            if (--remaining <= 0) {
                end(level, true);
            }
        } else if (off || duel) {
            // rien a planifier hors du mode, ni sous le ciel du boss
        } else if (pending != null) {
            // PLUS DE COMPTE A REBOURS NOMME.
            //
            // Le presage est parti une fois, au tirage (voir plus bas) ; le
            // repeter chaque seconde avec le nom de la meteo et le nombre de
            // secondes restantes revenait a publier l'horaire des trains.
            if (--warningTicks <= 0) {
                Weather next = pending;
                pending = null;
                begin(level, next, next.rollDuration(level.random));
            }
        } else if (current == Weather.EMBELLIE) {
            // le matin de l'Embellie s'attarde : un quart de vitesse
            long calm = Math.max(0L, level.getGameTime() - startedAt);
            level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 700L + calm / 4L);
            if (level.getGameTime() % 20 == 0) {
                StormRules.calm(level);
            }
            if (--remaining <= 0) {
                restoreClock(level);
                current = Weather.CLEAR;
                scheduleGap(level);
            }
        } else if (GameState.get(level).status() == GameState.Status.RUNNING
                && !GameState.get(level).paused()) {
            // EN PAUSE, ON NE TIRE PLUS DE METEO. Revenir dans une Nuit
            // d'Arcencium qu'on n'a pas vue arriver serait la punition exacte
            // qu'on cherchait a eviter en s'arretant.
            if (--gapTicks <= 0) {
                Weather next = roll(level);
                if (next != null) {
                    pending = next;
                    warningTicks = WARNING_MIN + level.random.nextInt(WARNING_SPAN + 1);
                    level.playSound(null, level.getSharedSpawnPos(),
                            SoundEvents.BELL_RESONATE, SoundSource.WEATHER, 0.8F, 0.7F);
                    // LE PRESAGE, une seule fois, dans la couleur de la meteo :
                    // de quoi lever les yeux sans savoir encore vers quoi.
                    Component omen = Component.translatable(next.omenKey())
                            .withStyle(style -> style.withColor(next.color).withItalic(true));
                    for (ServerPlayer player : level.players()) {
                        player.sendSystemMessage(omen);
                    }
                } else {
                    scheduleGap(level);
                }
            }
        }
        if (level.getGameTime() % 20 == 0) {
            sync(level);
        }
    }

    @Nullable
    private static Weather roll(ServerLevel level) {
        GameState state = GameState.get(level);
        // LE CYCLE D'OUVERTURE passe avant la phase : la Nuit y tombe meme si
        // la partie va plus vite que prevu et que la Montee n'est pas ouverte.
        if (state.opening() < OPENING.size()) {
            Weather next = OPENING.get(state.opening());
            state.advanceOpening();
            state.countWeather(next);
            lastRolled = next;
            org.slf4j.LoggerFactory.getLogger("emeraldweapons").info(
                    "Cycle d'ouverture {}/{} : {}", state.opening(), OPENING.size(), next.id());
            return next;
        }
        GamePhase phase = state.phase(level);
        List<Weather> pool = Weather.poolFor(phase);
        if (pool.isEmpty()) {
            return null;
        }
        Weather next = pick(pool, lastRolled, state::weatherCount, level.random);
        state.countWeather(next);
        lastRolled = next;
        return next;
    }

    /**
     * LE TIRAGE FAVORISE CE QU'ON N'A PAS ENCORE VU (cahier §115). A chances egales, une partie sur
     * quatre se finissait sans un Orage, ou sans Meteores, ou sans Dechirure (vingt mille parties
     * simulees). Une meteo jamais vue pese huit fois plus qu'une vue une fois, puis le poids baisse a
     * mesure. Jamais deux fois la meme de suite : la variete est le contrat du mode.
     */
    static Weather pick(List<Weather> pool, Weather last, java.util.function.ToIntFunction<Weather> seen,
                        net.minecraft.util.RandomSource random) {
        double total = 0.0;
        for (Weather w : pool) {
            total += weight(w, last, seen, pool.size());
        }
        double at = random.nextDouble() * total;
        for (Weather w : pool) {
            at -= weight(w, last, seen, pool.size());
            if (at < 0.0) {
                return w;
            }
        }
        return pool.get(pool.size() - 1);
    }

    private static double weight(Weather w, Weather last, java.util.function.ToIntFunction<Weather> seen, int size) {
        if (w == last && size > 1) {
            return 0.0;
        }
        int count = seen.applyAsInt(w);
        return count == 0 ? 8.0 : 1.0 / count;
    }

    /** Pour le banc : le tirage nu, sans partie. */
    public static Weather pickForAutotest(List<Weather> pool, Weather last,
                                          java.util.function.ToIntFunction<Weather> seen,
                                          net.minecraft.util.RandomSource random) {
        return pick(pool, last, seen, random);
    }

    private static void scheduleGap(ServerLevel level) {
        GamePhase phase = GameState.get(level).phase(level);
        gapTicks = switch (phase) {
            // l'orage permanent de l'Assaut : presque pas de repit entre deux tirages
            case ASSAUT -> 400 + level.random.nextInt(400);
            case PRESSION -> 1800 + level.random.nextInt(1800);
            default -> 2400 + level.random.nextInt(2400);
        };
    }

    // -------------------------------------------------------- debut et fin

    /** L'heure que force une meteo, ou -1 : la Nuit a minuit, les Meteores au crepuscule. */
    private static long clockFor(Weather weather) {
        return switch (weather) {
            case NUIT -> 18000L;
            // L'ECLIPSE : minuit d'une nuit SANS LUNE. La phase de la lune suit le jour
            // (jour 4 d'un cycle de 8 : la nouvelle lune) ; l'heure d'avant revient a la fin.
            case ECLIPSE -> 4L * 24000L + 18000L;
            case METEORES -> 13200L;
            // L'HEURE DOREE : le soleil rasant, juste avant qu'il se couche.
            // Rien a peindre -- le jeu et le pack de shaders s'en chargent, et
            // c'est la seule facon d'obtenir une lumiere doree qu'on ne puisse
            // pas rater.
            case HEURE_DOREE -> 11800L;
            // LA BATTUE : l'aube profonde. La lune encore la, la premiere lueur
            // a l'est, une lumiere bleue et froide -- l'oppose exact de l'Heure
            // Doree. Une battue se fait a l'aube ; c'est sa definition.
            case BATTUE -> 23450L;
            // L'AURORE A BESOIN DE LA NUIT : ses rideaux se jouaient en plein jour, sur un ciel bleu,
            // comme du papier peint. Une nuit etoilee ; le froid en chasse les monstres (onFinalizeSpawn).
            case AURORE -> 17600L;
            // L'ORAGE ET LA DECHIRURE : le jour qui s'en va. L'orage sous un soleil de midi donnait
            // une brume rose pale ; il lui faut l'obscurite.
            case ORAGE -> 12700L;
            case DECHIRURE -> 12900L;
            // L'EMBELLIE : le matin. Le soleil bas en face de l'arc-en-ciel, et ce qui craint le jour brule.
            case EMBELLIE -> 700L;
            default -> -1L;
        };
    }

    private static void begin(ServerLevel level, Weather weather, int duration) {
        org.slf4j.LoggerFactory.getLogger("emeraldweapons").info(
                "Meteo : {} pour {} s", weather.id(), duration / 20);
        current = weather;
        remaining = duration;
        startedAt = level.getGameTime();
        long clock = clockFor(weather);
        if (clock >= 0) {
            // l'horloge bascule : la Nuit a minuit, ce qui declenche naturellement
            // les apparitions nocturnes ; les Meteores au crepuscule, un ciel
            // rouge et une lumiere basse -- l'apocalypse ne se joue pas a midi.
            // On la rendra a la fin.
            savedDayTime = level.getDayTime();
            level.setDayTime(clock);
        }
        clockAt = clock;
        if (weather == Weather.NUIT) {
            level.setWeatherParameters(0, duration, true, true);
        }
        if (weather == Weather.ORAGE) {
            // le ciel se couvre pour de vrai : la pluie et le tonnerre du jeu de
            // base donnent l'obscurite et la pluie grise -- ses eclairs blancs,
            // eux, sont bloques (voir onEntityJoin) : seuls les notres frappent
            level.setWeatherParameters(0, duration, true, true);
        }
        WeatherEffects.begin(level, weather);
        GameManager.announce(level,
                Component.translatable(weather.translationKey())
                        .withStyle(style -> style.withColor(weather.color)),
                Component.translatable(weather.subtitleKey()).withStyle(ChatFormatting.GRAY));
        sync(level);
    }

    /** L'horloge reprend la ou elle serait sans la meteo. */
    private static void restoreClock(ServerLevel level) {
        if (savedDayTime >= 0) {
            level.setDayTime(savedDayTime + (level.getGameTime() - startedAt));
            savedDayTime = -1;
        }
        clockAt = -1;
    }

    /** Un ciel qui dure : l'heure posee au debut n'avance qu'au huitieme de sa vitesse. */
    static void holdSky(ServerLevel level) {
        if (clockAt >= 0) {
            level.setDayTime(clockAt + Math.max(0L, level.getGameTime() - startedAt) / 8L);
        }
    }

    private static void end(ServerLevel level, boolean natural) {
        Weather ended = current;
        WeatherEffects.end(level, ended);
        restoreClock(level);
        if (ended == Weather.NUIT) {
            level.setWeatherParameters(12000, 0, false, false);
        }
        if (ended == Weather.ORAGE) {
            level.setWeatherParameters(12000, 0, false, false);
        }
        if (natural && ended.aggressive) {
            begin(level, Weather.EMBELLIE, Weather.EMBELLIE.rollDuration(level.random));
        } else {
            current = Weather.CLEAR;
            scheduleGap(level);
        }
        sync(level);
    }

    // ------------------------------------------------------------ commandes

    /** Declenche immediatement, sans preavis : c'est l'outil de test. */
    public static void force(ServerLevel level, Weather weather, int durationTicks) {
        pending = null;
        if (current.real()) {
            end(level, false);
        }
        restoreClock(level);                   // une Embellie interrompue rend l'heure, elle aussi
        current = Weather.CLEAR;
        begin(level, weather,
                durationTicks > 0 ? durationTicks : weather.rollDuration(level.random));
    }

    /** La tique de monde ou la meteo en cours a commence. */
    public static long startedAt() {
        return startedAt;
    }

    /**
     * Force le TIRAGE a la tique suivante, sans dire laquelle : c'est le vrai
     * chemin (roll, presage, attente), joue tout de suite. Pour les essais --
     * sans cela, verifier « la premiere est l'Aurore » demandait d'attendre
     * les deux a quatre minutes de l'ecart normal.
     */
    /** Pour le banc (game/ArcenciumAutotest) : le tirage tel que la tique le ferait. */
    @Nullable
    public static Weather drawForAutotest(ServerLevel level) {
        return roll(level);
    }

    public static void rollNow() {
        gapTicks = 1;
    }

    /** Une partie neuve : l'ecart d'ouverture. Le cycle, lui, vit dans GameState. Appele par GameManager. */
    public static void resetSchedule() {
        lastRolled = Weather.CLEAR;
        // SOIXANTE SECONDES, ET C'EST MESURE. Sur un serveur neuf l'ecart vaut
        // deux cents tiques : l'Aurore d'ouverture tombait DIX SECONDES apres
        // le debut, pendant que les trois sanctuaires se dressent encore. Une
        // partie reprise, elle, attendait deux a quatre minutes. Un chiffre
        // fixe, plus long que le chantier (une trentaine de secondes avec le
        // prechargement des chunks), rend l'ouverture identique a chaque partie.
        gapTicks = 1200;
    }

    public static void stop(ServerLevel level) {
        pending = null;
        if (current.real()) {
            end(level, false);
        } else {
            restoreClock(level);
            current = Weather.CLEAR;
            scheduleGap(level);
        }
        sync(level);
    }

    // --------------------------------------------------------------- reseau

    private static void sync(ServerLevel level) {
        WeatherSyncPayload payload = new WeatherSyncPayload(
                current.ordinal(), remaining,
                pending == null ? -1 : pending.ordinal(), warningTicks);
        // a tous, ou qu'ils soient : la forge de Haven doit savoir qu'une Heure Doree est finie dans le monde
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    // ----------------------------------------------------------- evenements

    /** Miner une cicatrice d'eclair vert dans les temps paie en Arcencium. */
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !level.dimension().equals(Level.OVERWORLD)) {
            return;         // une cicatrice n'existe que la ou la meteo se joue
        }
        // L'AURORE PAIE LA MINE : un morceau de plus par filon casse pendant
        // qu'elle dure. C'est ce qui fait d'elle une fenetre qu'on attend, et
        // non un simple decor -- le joueur ne voyait « rien de bien, rien de mal ».
        boolean aurore = current() == Weather.AURORE && !event.getPlayer().isCreative();
        // LE DIAMANT D'ABORD : sans pioche de diamant, pas d'Arcencium.
        //
        // Un filon de diamant casse pendant l'Aurore rend UN OU DEUX diamants
        // de plus, et UNE FOIS SUR DEUX un morceau d'Arcencium brut avec. La
        // veine d'Arcencium qu'on voit briller a quarante blocs devient alors
        // atteignable dans la meme fenetre : la meteo ne montre plus une porte
        // fermee, elle donne la clef et la porte.
        if (aurore && event.getState().is(net.neoforged.neoforge.common.Tags.Blocks.ORES_DIAMOND)) {
            net.minecraft.world.level.block.Block.popResource(level, event.getPos(),
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,
                            1 + level.random.nextInt(2)));
            if (level.random.nextBoolean()) {
                net.minecraft.world.level.block.Block.popResource(level, event.getPos(),
                        new net.minecraft.world.item.ItemStack(ModItems.RAW_ARCENCIUM.get(), 1));
            }
            if (event.getPlayer() instanceof ServerPlayer digger
                    && WeatherEffects.firstVeinOfAurore(digger)) {
                digger.displayClientMessage(Component.translatable(
                                "weather.emeraldweapons.aurore.diamond")
                        .withStyle(style -> style.withColor(Weather.AURORE.color)), true);
            }
        }
        // (la pioche en fer n'en tire que des eclats, doubles par l'Aurore dans ArcenciumShards)
        if (aurore && event.getState().is(com.emerald.block.ModBlocks.ARCENCIUM_ORE.get())
                && event.getPlayer().hasCorrectToolForDrops(event.getState())) {
            net.minecraft.world.level.block.Block.popResource(level, event.getPos(),
                    new net.minecraft.world.item.ItemStack(ModItems.RAW_ARCENCIUM.get(),
                            1 + level.random.nextInt(2)));
            // UN BONUS QU'ON NE VOIT PAS N'EST PAS UN BONUS.
            //
            // Le supplement tombe au sol au milieu du reste du filon : rien ne
            // dit qu'il vient de l'Aurore, et le joueur ne peut pas savoir
            // qu'il a interet a miner MAINTENANT. On le lui dit une fois, a son
            // premier filon, sur la barre d'action -- assez pour comprendre,
            // trop discret pour lasser.
            if (event.getPlayer() instanceof ServerPlayer miner
                    && WeatherEffects.firstVeinOfAurore(miner)) {
                miner.displayClientMessage(Component.translatable(
                                "weather.emeraldweapons.aurore.double")
                        .withStyle(style -> style.withColor(Weather.AURORE.color)), true);
            }
        }
        if (WeatherEffects.claimScar(level, event.getPos())) {
            net.minecraft.world.level.block.Block.popResource(level, event.getPos(),
                    new net.minecraft.world.item.ItemStack(ModItems.RAW_ARCENCIUM.get(),
                            2 + level.random.nextInt(3)));
            level.playSound(null, event.getPos(), SoundEvents.AMETHYST_BLOCK_BREAK,
                    SoundSource.BLOCKS, 1.0F, 1.5F);
        }
    }

    /** Un eclat de Dechirure qui revient hors tempete retrouve sa gravite. */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        WeatherEffects.rescueShard(event.getEntity());
        // l'Orage couvre le ciel avec le tonnerre du jeu de base, mais ses
        // eclairs blancs n'ont rien a y faire : seuls les notres frappent.
        // Ceux d'un trident (ils ont une cause) restent permis.
        if (current == Weather.ORAGE && event.getEntity() instanceof LightningBolt bolt
                && bolt.getCause() == null) {
            event.setCanceled(true);
        }
    }

    /**
     * L'arret du serveur remet tout a zero.
     *
     * En solo, la machine virtuelle survit au retour au menu : sans ce
     * nettoyage, une Nuit en cours continuait de s'ecouler dans le monde
     * SUIVANT, dont l'horloge se voyait alors rendre celle du precedent. On
     * restitue d'abord le temps du monde qu'on quitte -- il est encore
     * ouvert -- puis on oublie tout.
     */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ServerLevel level = event.getServer().overworld();
        restoreClock(level);
        if (current == Weather.NUIT || current == Weather.ORAGE) {
            level.setWeatherParameters(12000, 0, false, false);
        }
        if (current.real()) {
            WeatherEffects.end(level, current);
        }
        current = Weather.CLEAR;
        pending = null;
        remaining = 0;
        warningTicks = 0;
        gapTicks = 200;
        lastRolled = Weather.CLEAR;
        savedDayTime = -1;
        startedAt = 0L;
        WeatherEffects.clearAll();
    }

    /**
     * L'Embellie tient sa promesse : rien n'apparait. Seules les apparitions
     * NATURELLES sont coupees -- les sieges passent par EVENT et continuent.
     */
    @SubscribeEvent
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        // L'AURORE AUSSI, EN SURFACE : on lui a donne la nuit pour ses rideaux, pas pour ses zombies.
        // Le Grand Froid chasse tout du dehors ; les grottes, elles, gardent leurs monstres, et la
        // Traque ses silhouettes.
        boolean cold = current == Weather.AURORE && !com.emerald.game.Prowl.posing()
                && event.getLevel().canSeeSky(event.getEntity().blockPosition());
        if ((isEmbellie() || cold)
                && event.getSpawnType() == MobSpawnType.NATURAL
                && event.getEntity() instanceof Enemy
                && event.getEntity().level().dimension().equals(Level.OVERWORLD)) {
            event.setSpawnCancelled(true);
        }
    }
}
