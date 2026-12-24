package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.network.WeatherSyncPayload;
import com.emerald.block.ModBlocks;
import com.emerald.particles.ModParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import com.emerald.weather.ClientWeatherHolder;
import com.emerald.weather.Weather;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import java.awt.Color;

/**
 * Ce que la meteo FAIT VOIR : brouillard, teinte du ciel, ambiance.
 *
 * L'intensite est lissee cote client plutot que envoyee par le serveur : une
 * meteo qui s'installe en trois secondes se sent, une qui claque d'un coup se
 * remarque comme un bogue.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class WeatherClient {

    private static int weather;
    private static int remaining;
    private static int pending = -1;
    private static int warning;

    /** 0 -> 1 en douceur quand une meteo a brouillard s'installe. */
    private static float intensity;

    private WeatherClient() {
    }

    public static void accept(WeatherSyncPayload payload) {
        weather = payload.weather();
        remaining = payload.remaining();
        pending = payload.pending();
        warning = payload.warning();
        ClientWeatherHolder.current = current().ordinal();
    }

    /** La meteo du monde, ou que soit le joueur : pour ce qui se CALCULE (les chances de la forge). */
    static Weather ofWorld() {
        return Weather.values()[Math.floorMod(weather, Weather.values().length)];
    }

    /**
     * La meteo qu'on a au-dessus de la tete. Elle ne se joue que dans le monde : passe a Haven ou dans le Nether pendant une
     * tempete, le joueur l'emportait avec lui -- voile, bruits, noir de l'Eclipse -- et plus rien ne l'arretait.
     */
    public static Weather current() {
        return elsewhere() ? Weather.CLEAR : ofWorld();
    }

    static boolean elsewhere() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.dimension() != Level.OVERWORLD;
    }

    public static int remainingTicks() {
        return remaining;
    }

    public static int pendingOrdinal() {
        return elsewhere() ? -1 : pending;
    }

    public static int warningTicks() {
        return warning;
    }

    // ------------------------------------------------------------ transition

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Weather w = current();
        ClientWeatherHolder.current = w.ordinal();
        // LE BATTUE N'EST PLUS UN BROUILLARD : il ne compte plus parmi eux.
        boolean foggy = w == Weather.NUIT
                || w == Weather.ORAGE || w == Weather.DECHIRURE
                || w == Weather.METEORES || w == Weather.AURORE || w == Weather.ECLIPSE;
        intensity = clamp(intensity + (foggy ? 0.015F : -0.015F));
        // le tremblement de fond des tempetes : imperceptible a l'arret, mais
        // c'est lui qui empeche l'image d'etre tout a fait stable, et donc
        // tout a fait rassurante
        WeatherAtmosphere.setRumble(switch (w) {
            case ORAGE -> 0.055F * intensity;
            case METEORES -> 0.035F * intensity;
            case DECHIRURE -> 0.025F * intensity + 0.30F * WeatherFxClient.strain();
            default -> 0.0F;
        });
        ambience(w);
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    /** L'intensite de la meteo en cours, 0 -> 1 : le voile de ciel monte avec elle. */
    public static float intensity() {
        return intensity;
    }

    /**
     * Le voile de ciel d'une meteo : {rouge, vert, bleu, opacite, zenith,
     * distance}, ou null s'il n'y en a pas (voir SkyVeilRenderer). Le zenith
     * dit combien le voile s'amincit en haut : une brume laisse passer un peu
     * de lumiere, un ciel de cendres ou d'orage non. La distance est celle du
     * mur de brouillard, en blocs : la brume est proche, l'aurore lointaine.
     */
    public static float[] veilFor(Weather w, double time) {
        return switch (w) {
            // l'Aurore n'a plus de voile : elle a la nuit (WeatherManager.clockFor), et ses etoiles
            case NUIT -> {
                float k = WeatherAtmosphere.flash() * 0.5F;
                yield new float[]{0.04F + 0.22F * k, 0.02F + 0.16F * k, 0.10F + 0.34F * k, 0.62F, 1.0F, 150.0F};
            }
            case METEORES -> new float[]{0.30F, 0.10F, 0.05F, 0.88F, 1.0F, 150.0F};
            case DECHIRURE -> new float[]{0.16F, 0.05F, 0.25F, 0.88F, 1.0F, 150.0F};
            case ORAGE -> {
                // les eclairs de chaleur allument le voile lui-meme
                float k = WeatherAtmosphere.flash() * 0.8F;
                yield new float[]{0.10F + 0.34F * k, 0.05F + 0.24F * k, 0.19F + 0.48F * k,
                        0.86F, 1.0F, 150.0F};
            }
            default -> null;
        };
    }

    // ------------------------------------------------------------ brouillard

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (intensity <= 0.02F
                || event.getCamera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        float[] target = fogColorFor(current(), event.getCamera().getEntity().level().getGameTime());
        if (target == null) {
            return;
        }
        event.setRed(lerp(event.getRed(), target[0], intensity));
        event.setGreen(lerp(event.getGreen(), target[1], intensity));
        event.setBlue(lerp(event.getBlue(), target[2], intensity));
    }

    private static float[] fogColorFor(Weather w, long time) {
        return switch (w) {
            // un indigo leger : il assombrit juste assez pour que les rideaux
            // ressortent, y compris en plein jour ou un melange additif se
            // noierait dans un ciel clair
            case AURORE -> new float[]{0.07F, 0.10F, 0.20F};
            case NUIT -> new float[]{0.03F, 0.02F, 0.08F};
            case ECLIPSE -> new float[]{0.012F, 0.004F, 0.010F};
            case ORAGE -> {
                // les eclairs de chaleur allument l'horizon : la brume s'eclaircit avec l'eclat
                float k = WeatherAtmosphere.flash() * 0.8F;
                yield new float[]{0.10F + 0.34F * k, 0.05F + 0.24F * k, 0.18F + 0.45F * k};
            }
            case DECHIRURE -> new float[]{0.18F, 0.08F, 0.28F};
            case METEORES -> new float[]{0.32F, 0.16F, 0.10F};
            default -> null;
        };
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (intensity <= 0.02F
                || event.getCamera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        // NOTRE BROUILLARD ETOUFFAIT DISTANT HORIZONS.
        //
        // Mesure : DH affiche 4 096 blocs, et l'on coupait a 56-210 -- deux a
        // sept pour cent de ce qu'il sait montrer. Le joueur voyait « pas si
        // loin que ca malgre Distant Horizons », et il avait raison : ce
        // n'etait pas DH, c'etait nous.
        //
        // Une seule meteo est VRAIMENT un brouillard, et c'est son nom qui le
        // dit : la Brume Prismatique. Elle garde sa vue courte, c'est tout son
        // propos. Les autres teintent le ciel et assombrissent -- elles n'ont
        // aucune raison de fermer l'horizon, et leurs distances passent donc a
        // l'echelle du terrain lointain.
        float far = switch (current()) {
            case ORAGE -> 420.0F;
            case NUIT -> 520.0F;           // il fait NOIR, il n'y a pas de brouillard
            case DECHIRURE -> 620.0F;
            case METEORES -> 780.0F;       // une brume de cendre, legere
            case AURORE -> 1400.0F;        // a peine une brume : on voit loin
            default -> -1.0F;
        };
        if (far < 0.0F) {
            return;
        }
        event.setFarPlaneDistance(lerp(event.getFarPlaneDistance(), far, intensity));
        // sans l'annulation, les distances posees ici sont ignorees
        event.setCanceled(true);
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    /**
     * La pluie d'Arcencium : des filets de couleur dans l'averse.
     *
     * La pluie du jeu est dessinee en blanc pur sur sa propre texture, sans
     * aucun point d'entree pour la teinter -- la repeindre voudrait dire
     * remplacer l'image pour TOUTES les pluies du monde, y compris celles qui
     * n'ont rien a voir avec la Nuit. On superpose donc nos propres gouttes :
     * l'averse grise reste dessous et donne le bruit, la couleur passe devant.
     *
     * La teinte suit la HAUTEUR de la goutte, pas le hasard : chaque filet
     * garde donc sa couleur en tombant au lieu de scintiller.
     */
    private static void prismaticRain(ClientLevel level, LocalPlayer player,
                                      RandomSource random) {
        // Trente-quatre gouttes par tick, dans quarante blocs, et AUCUNE A MOINS DE QUATRE DU REGARD :
        // collees a l'oeil, elles devenaient des batons de neon. Plus fines et plus rapides aussi.
        // La goutte se brise en eclats au sol d'elle-meme (voir PrismDrop).
        // sous le ciel peint, la pluie du moteur porte deja ses couleurs : moins de gouttes ici, pour leurs eclats au sol
        int drops = WeatherSky.paints(Weather.NUIT) ? 13 : 34;
        for (int i = 0; i < drops; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double dist = 4.0 + 17.0 * Math.sqrt(random.nextDouble());
            double x = player.getX() + Math.cos(angle) * dist;
            double y = player.getY() + 5 + random.nextDouble() * 13;
            double z = player.getZ() + Math.sin(angle) * dist;
            if (rains(level, x, y, z)) {
                level.addParticle(ModParticles.PRISM_DROP.get(), x, y, z, random.nextInt(5), 0.0, 0.0);
            }
        }
    }

    // -------------------------------------------------------------- ambiance

    /** L'angle du vent de l'Orage : il tourne lentement, la pluie le suit. */
    private static double wind;
    /** La rafale en cours et celle qu'elle rejoint, 0 -> 1, et le temps avant la suivante. */
    private static double gust;
    private static double gustTarget = 0.3;
    private static int gustTimer;
    private static double ground(ClientLevel level, double x, double z) {
        return WeatherFxClient.ground(level, x, z);      // le sol, pas la cime des arbres
    }

    /** Vrai la ou la pluie du jeu tomberait : ni sous un toit, ni sous un arbre, ni sous la terre. */
    private static boolean rains(ClientLevel level, double x, double y, double z) {
        return y >= level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
    }

    /** Un son du dehors : a mesure qu'on s'enfonce sous la terre, il s'etouffe. */
    private static void outside(ClientLevel level, double x, double y, double z, net.minecraft.sounds.SoundEvent sound,
                                net.minecraft.sounds.SoundSource source, float volume, float pitch) {
        float loud = volume * (0.06F + 0.94F * WeatherSky.open());
        if (loud > 0.02F) {
            level.playLocalSound(x, y, z, sound, source, loud, pitch, false);
        }
    }

    /**
     * L'ambiance de chaque meteo : ses particules, ses sons.
     *
     * CHAQUE METEO A SON VOCABULAIRE, et n'emprunte a aucune autre. C'etait
     * le reproche, et il etait juste : la mote de Prisme, la tige d'End et la
     * poussiere de redstone servaient a tout, et tout finissait par se
     * ressembler. Voir WeatherParticles pour ce que chaque particule fait.
     */
    private static void ambience(Weather w) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null || mc.isPaused()) {
            return;
        }
        RandomSource random = level.random;
        long time = level.getGameTime();
        SkyScenes.tick(level, player, w);
        switch (w) {
            case BATTUE -> battue(level, player, random, time);
            case HEURE_DOREE -> heureDoree(level, player, random, time);
            case EMBELLIE -> embellie(level, player, random, time);
            case AURORE -> aurore(level, player, random, time);
            case NUIT -> nuit(level, player, random, time);
            case METEORES -> meteores(level, player, random, time);
            case DECHIRURE -> dechirure(level, player, random, time);
            case ORAGE -> orage(level, player, random, time);
            case ECLIPSE -> {
                EclipseClient.tick(level, player, random, time);
                eclipse(level, player, random);
            }
            default -> {
            }
        }
    }


    /** Une gamme qui ne peut pas sonner faux : cinq notes. */
    private static final float[] PENTATONIC = {0.5F, 0.561F, 0.667F, 0.749F, 0.891F, 1.0F, 1.122F, 1.335F};
    private static int melody;

    /** Une note douce, quelque part autour du joueur. */
    private static void note(ClientLevel level, LocalPlayer player, RandomSource random,
                             net.minecraft.sounds.SoundEvent sound, float volume, float octave) {
        // la melodie marche : la note suivante est voisine de la derniere
        melody = Math.floorMod(melody + random.nextInt(5) - 2, PENTATONIC.length);
        double a = random.nextDouble() * Math.PI * 2;
        outside(level, player.getX() + Math.cos(a) * 6, player.getY() + 3, player.getZ() + Math.sin(a) * 6,
                sound, net.minecraft.sounds.SoundSource.AMBIENT, volume, PENTATONIC[melody] * octave);
    }

    /** Un point du sol autour du joueur, dans un anneau. */
    private static double[] around(LocalPlayer player, RandomSource random, double min, double max) {
        double a = random.nextDouble() * Math.PI * 2;
        double d = min + (max - min) * Math.sqrt(random.nextDouble());
        return new double[]{player.getX() + Math.cos(a) * d, player.getZ() + Math.sin(a) * d};
    }

    /**
     * L'Heure Doree : l'air devient visible. Des grains de lumiere flottent dans le soleil rasant, des
     * feuilles dorees tombent, et quelques notes de harpe passent. Le soleil, lui, fait le reste.
     */
    private static void heureDoree(ClientLevel level, LocalPlayer player, RandomSource random, long time) {
        for (int i = 0; i < 3 && !WeatherSky.paints(Weather.HEURE_DOREE); i++) {      // sinon : Drift.gold
            double[] p = around(player, random, 2.0, 22.0);
            level.addParticle(ModParticles.GOLD_MOTE.get(), p[0], ground(level, p[0], p[1]) + 0.3 + random.nextDouble() * 6,
                    p[1], (random.nextDouble() - 0.5) * 0.02, 0, (random.nextDouble() - 0.5) * 0.02);
        }
        if (time % 4 == 0) {
            double[] p = around(player, random, 3.0, 24.0);
            level.addParticle(ModParticles.GOLD_LEAF.get(), p[0], ground(level, p[0], p[1]) + 7 + random.nextDouble() * 8,
                    p[1], 0.03, 0, 0.015);
        }
        if (time % 34 == 0 && random.nextInt(3) != 0) {
            note(level, player, random, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HARP.value(), 0.16F, 1.0F);
        }
    }

    /**
     * L'Embellie : le matin d'apres. L'arc-en-ciel est dans SkyScenes ; ici, la lumiere qui flotte, les
     * dernieres gouttes qui brillent, et des notes claires.
     */
    private static void embellie(ClientLevel level, LocalPlayer player, RandomSource random, long time) {
        if (time % 2 == 0 && !WeatherSky.paints(Weather.EMBELLIE)) {
            double[] p = around(player, random, 2.0, 22.0);
            level.addParticle(ModParticles.GOLD_MOTE.get(), p[0], ground(level, p[0], p[1]) + 0.3 + random.nextDouble() * 5,
                    p[1], 0, 0, 0);
        }
        if (time % 3 == 0) {
            double[] p = around(player, random, 2.0, 18.0);
            level.addParticle(ModParticles.FROST_GLINT.get(), p[0], ground(level, p[0], p[1]) + 0.1 + random.nextDouble() * 0.5,
                    p[1], 0, 0.012, 0);
        }
        if (time % 26 == 0 && random.nextInt(4) != 0) {
            note(level, player, random, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 0.12F, 1.0F);
        }
        if (time % 90 == 0) {
            double[] p = around(player, random, 8.0, 18.0);
            outside(level, p[0], player.getY() + 6, p[1], net.minecraft.sounds.SoundEvents.PARROT_AMBIENT,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.5F, 1.5F + random.nextFloat() * 0.4F);
        }
    }

    /**
     * La Battue : l'aube d'une chasse. Des nappes de brume, basses et espacees -- dans les creux, jamais
     * devant les yeux --, et des plumes noires qui tombent du vol de corbeaux.
     */
    private static void battue(ClientLevel level, LocalPlayer player, RandomSource random, long time) {
        if (time % 3 == 0 && !WeatherSky.paints(Weather.BATTUE)) {      // le ciel peint a sa propre brume
            double[] p = around(player, random, 9.0, 34.0);
            level.addParticle(ModParticles.MIST_SHEET.get(), p[0], ground(level, p[0], p[1]) + 0.5, p[1],
                    0.008, 0, 0.004);
        }
        if (time % 9 == 0) {
            double[] p = around(player, random, 2.0, 16.0);
            double y = player.getY() + 9 + random.nextDouble() * 5;
            if (y > ground(level, p[0], p[1])) {
                level.addParticle(ModParticles.BLACK_FEATHER.get(), p[0], y, p[1], 0, 0, 0);
            }
        }
    }

    /**
     * La Nuit d'Arcencium : la pluie de cristal, les geants de l'horizon (SkyScenes), et sous le tonnerre
     * une note de metal, tres grave, qui revient sans regularite.
     */
    private static void nuit(ClientLevel level, LocalPlayer player, RandomSource random, long time) {
        prismaticRain(level, player, random);
        if (time % 150 == 0) {
            outside(level, player.getX(), player.getY(), player.getZ(),
                    net.minecraft.sounds.SoundEvents.RESPAWN_ANCHOR_AMBIENT,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.8F, 0.5F);
        }
        if (time % 60 == 0 && random.nextInt(3) == 0) {
            double[] p = around(player, random, 10.0, 24.0);
            outside(level, p[0], player.getY() + 8, p[1], net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_RESONATE,
                    net.minecraft.sounds.SoundSource.AMBIENT, 1.6F, 0.5F);
        }
    }

    /** L'Eclipse : une cendre rouge sombre qui REMONTE vers le soleil noir. */
    private static void eclipse(ClientLevel level, LocalPlayer player, RandomSource random) {
        for (int i = 0; i < 2 && !WeatherSky.paints(Weather.ECLIPSE); i++) {      // sinon : Drift.blood
            double[] p = around(player, random, 1.5, 16.0);
            level.addParticle(ModParticles.BLOOD_ASH.get(), p[0], ground(level, p[0], p[1]) + 0.1, p[1], 0, 0, 0);
        }
    }

    /**
     * L'Aurore : les rideaux sont de la geometrie (AuroraRenderer). Au sol,
     * des LUCIOLES DE CRISTAL montent des filons d'Arcencium -- l'aurore
     * repond aux veines qui chantent, et c'est ainsi qu'on les trouve.
     */
    private static void aurore(ClientLevel level, LocalPlayer player, RandomSource random, long time) {
        if (time % 5 == 0) {
            BlockPos centre = player.blockPosition();
            int found = 0;
            for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-7, -5, -7), centre.offset(7, 5, 7))) {
                if (!level.getBlockState(pos).is(ModBlocks.ARCENCIUM_ORE.get())) {
                    continue;
                }
                if (random.nextInt(3) == 0) {
                    level.addParticle(ModParticles.CRYSTAL_FIREFLY.get(),
                            pos.getX() + random.nextDouble(), pos.getY() + 1.1 + random.nextDouble() * 0.6,
                            pos.getZ() + random.nextDouble(), 0, 0, 0);
                }
                if (++found >= 12) {
                    break;
                }
            }
        }
        // et quelques-unes, libres, pour que l'aurore vive meme loin des filons
        if (time % 6 == 0) {
            double x = player.getX() + (random.nextDouble() - 0.5) * 28;
            double z = player.getZ() + (random.nextDouble() - 0.5) * 28;
            level.addParticle(ModParticles.CRYSTAL_FIREFLY.get(),
                    x, ground(level, x, z) + 0.5 + random.nextDouble() * 3.5, z, 0, 0, 0);
        }
        // LE GRAND FROID SE VOIT : du givre en suspension, qui etincelle sous les rideaux
        for (int i = 0; i < 4 && !WeatherSky.paints(Weather.AURORE); i++) {      // sinon : Drift.frost
            double[] p = around(player, random, 1.5, 20.0);
            double floor = ground(level, p[0], p[1]);
            if (player.getY() > floor - 6) {
                level.addParticle(ModParticles.FROST_GLINT.get(), p[0], floor + 0.4 + random.nextDouble() * 9, p[1],
                        (random.nextDouble() - 0.5) * 0.01, 0, (random.nextDouble() - 0.5) * 0.01);
            }
        }
        if (time % 38 == 0 && random.nextInt(3) != 0) {
            note(level, player, random, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 0.45F, 1.0F);
        }
    }

    /**
     * Les Meteores : de la CENDRE qui tombe, lente et balancee, et des braises
     * qui montent d'un sol qui brule quelque part. Un grondement lointain, de
     * loin en loin : le ciel n'est pas vide, il travaille.
     */
    private static void meteores(ClientLevel level, LocalPlayer player, RandomSource random, long time) {
        boolean painted = WeatherSky.paints(Weather.METEORES);      // sinon : Drift.embers
        for (int i = 0; i < 3 && !painted; i++) {
            double x = player.getX() + (random.nextDouble() - 0.5) * 30;
            double y = player.getY() + 8 + random.nextDouble() * 9;
            double z = player.getZ() + (random.nextDouble() - 0.5) * 30;
            if (rains(level, x, y, z)) {
                level.addParticle(ModParticles.ASH_FLAKE.get(), x, y, z, 0, 0, 0);
            }
        }
        if (!painted && random.nextInt(2) == 0) {
            double x = player.getX() + (random.nextDouble() - 0.5) * 20;
            double z = player.getZ() + (random.nextDouble() - 0.5) * 20;
            level.addParticle(ModParticles.METEOR_EMBER.get(),
                    x, ground(level, x, z) + 0.2, z, 0.0, 0.03 + random.nextDouble() * 0.02, 0.0);
        }
        if (time % 140 == 0) {
            outside(level, player.getX(), player.getY(), player.getZ(),
                    net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_THUNDER,
                    net.minecraft.sounds.SoundSource.WEATHER, 0.30F, 0.45F);
        }
        if (time % 46 == 0) {                       // le ciel brule : on l'entend
            outside(level, player.getX(), player.getY() + 10, player.getZ(),
                    net.minecraft.sounds.SoundEvents.FIRE_AMBIENT,
                    net.minecraft.sounds.SoundSource.WEATHER, 1.2F, 0.4F + random.nextFloat() * 0.15F);
        }
    }

    /**
     * La Dechirure : tout MONTE. La terre decolle en eclats qui tournent,
     * l'herbe s'arrache et s'eleve. On ne voit pas sa propre legerete tant
     * qu'on ne saute pas ; on voit le sol partir.
     */
    private static void dechirure(ClientLevel level, LocalPlayer player, RandomSource random, long time) {
        // de la poussiere de terre et quelques brins : les gros morceaux sont de vrais blocs (WeatherFxClient)
        for (int i = 0; i < 4; i++) {
            double[] p = around(player, random, 1.5, 18.0);
            level.addParticle(ModParticles.FLOAT_DEBRIS.get(), p[0], ground(level, p[0], p[1]) + 0.15, p[1], 0, 0, 0);
        }
        if (time % 3 == 0) {
            double[] p = around(player, random, 1.5, 14.0);
            level.addParticle(ModParticles.FLOAT_BLADE.get(), p[0], ground(level, p[0], p[1]) + 0.2, p[1], 0, 0, 0);
        }
        if (time % 420 == 200) {                    // le ciel se plaint
            outside(level, player.getX(), player.getY() + 20, player.getZ(),
                    net.minecraft.sounds.SoundEvents.ENDER_DRAGON_GROWL,
                    net.minecraft.sounds.SoundSource.WEATHER, 0.9F, 0.3F);
        }
        if (time % 70 == 0) {
            outside(level, player.getX(), player.getY(), player.getZ(),
                    net.minecraft.sounds.SoundEvents.PORTAL_AMBIENT,
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.5F, 0.45F);
        }
    }

    /**
     * L'Orage : une pluie OBLIQUE poussee par un vent qui tourne, des
     * etincelles qui gresillent sur tout ce qui est en metal, et les arcs qui
     * courent au sol (StormArcRenderer, qui se declenche tout seul).
     *
     * Le vent tourne lentement : une pluie toujours penchee du meme cote
     * finit par se lire comme un decor fixe. Celle-ci vire au fil des
     * minutes, et l'orage semble bouger autour du joueur.
     */
    /**
     * L'Orage, cote ambiance : ce qu'un orage FAIT quand rien ne tombe.
     *
     * Le ciel est couvert par le serveur (pluie et tonnerre du jeu de base :
     * l'obscurite, la pluie grise, son bruit). Par-dessus, trois choses que
     * le jeu de base n'a pas :
     *   - des RAFALES : le vent ne souffle pas, il souffle par a-coups. La
     *     pluie s'epaissit et se couche dans la rafale, et on l'entend venir ;
     *   - des ECLAIRS DE CHALEUR : le ciel clignote sans que rien ne tombe, la
     *     brume s'allume a l'horizon (voir fogColorFor), et le tonnerre roule
     *     loin, un peu apres -- c'est le son d'un orage, pas ses coups ;
     *   - le METAL qui gresille, et les arcs au sol (voir StormArcRenderer).
     */
    private static void orage(ClientLevel level, LocalPlayer player, RandomSource random, long time) {
        wind += 0.0015;
        // une cible de rafale qui change toutes les trois a onze secondes, une
        // valeur qui la rejoint en douceur ; une rafale sur trois est forte
        if (--gustTimer <= 0) {
            boolean strong = random.nextInt(3) == 0;
            gustTarget = strong ? 0.75 + random.nextDouble() * 0.25
                    : 0.12 + random.nextDouble() * 0.35;
            gustTimer = 60 + random.nextInt(160);
            if (strong) {
                // elle arrive d'ou vient le vent
                outside(level, player.getX() - Math.cos(wind) * 8, player.getY() + 3,
                        player.getZ() - Math.sin(wind) * 8,
                        net.minecraft.sounds.SoundEvents.BREEZE_WHIRL,
                        net.minecraft.sounds.SoundSource.WEATHER, 0.9F,
                        0.55F + random.nextFloat() * 0.2F);
            }
        }
        gust += (gustTarget - gust) * 0.04;
        double mag = 0.10 + 0.32 * gust;
        double wx = Math.cos(wind) * mag;
        double wz = Math.sin(wind) * mag;
        // sous le ciel peint, la pluie du moteur les remplace (rain.fsh) : elle s'arrete aux toits, et n'a pas de carres
        int drops = WeatherSky.paints(Weather.ORAGE) ? 0 : 6 + (int) (16 * gust);
        for (int i = 0; i < drops; i++) {
            // semees un peu au vent, pour qu'elles traversent le regard
            double x = player.getX() + (random.nextDouble() - 0.5) * 22 - wx * 14;
            double y = player.getY() + 5 + random.nextDouble() * 7;
            double z = player.getZ() + (random.nextDouble() - 0.5) * 22 - wz * 14;
            if (rains(level, x, y, z)) {
                level.addParticle(ModParticles.WIND_RAIN.get(), x, y, z, wx, 0.0, wz);
            }
        }
        if (gust > 0.6 && time % 45 == 0) {
            outside(level, player.getX(), player.getY(), player.getZ(),
                    net.minecraft.sounds.SoundEvents.BREEZE_IDLE_AIR,
                    net.minecraft.sounds.SoundSource.WEATHER, (float) (0.5 * gust), 0.5F);
        }
        // le metal gresille : on cherche ce qui conduit, autour du joueur
        if (time % 3 == 0) {
            BlockPos centre = player.blockPosition();
            int found = 0;
            for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-7, -3, -7), centre.offset(7, 4, 7))) {
                // l'orage charge ce qu'il touche : les rails d'une mine, eux, ne gresillent pas
                if (!conducts(level.getBlockState(pos)) || level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos.above()) == 0) {
                    continue;
                }
                level.addParticle(ModParticles.STATIC_SPARK.get(),
                        pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(),
                        pos.getZ() + random.nextDouble(), 0, 0, 0);
                if (++found >= 10) {
                    break;
                }
            }
        }
        // les eclairs de chaleur et leur tonnerre lointain : SkyScenes les dessine, en geants
        if (time % 90 == 0) {
            outside(level, player.getX(), player.getY(), player.getZ(),
                    net.minecraft.sounds.SoundEvents.AMBIENT_CAVE.value(),
                    net.minecraft.sounds.SoundSource.AMBIENT, 0.7F, 0.35F);
        }
    }

    /** Ce sur quoi l'electricite s'accroche : le metal, et ce qui y ressemble. */
    private static boolean conducts(BlockState state) {
        return state.is(Blocks.IRON_BLOCK) || state.is(Blocks.IRON_BARS) || state.is(Blocks.CHAIN)
                || state.is(Blocks.CAULDRON) || state.is(Blocks.HOPPER) || state.is(Blocks.LIGHTNING_ROD)
                || state.is(Blocks.IRON_DOOR) || state.is(Blocks.IRON_TRAPDOOR)
                || state.is(BlockTags.ANVIL) || state.is(BlockTags.RAILS);
    }
}
