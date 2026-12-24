package com.emerald.client;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Daylight;
import com.emerald.client.arena.Mood;
import com.emerald.client.arena.Phenomenon;
import com.emerald.client.arena.Roof;
import com.emerald.client.meteo.Aurora;
import com.emerald.client.meteo.Blackout;
import com.emerald.client.meteo.Clearing;
import com.emerald.client.meteo.Gates;
import com.emerald.client.meteo.Golden;
import com.emerald.client.meteo.Hunt;
import com.emerald.client.meteo.Moonfall;
import com.emerald.client.meteo.Night;
import com.emerald.client.meteo.Storm;
import com.emerald.client.meteo.Tear;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.weather.Weather;
import com.mojang.logging.LogUtils;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * LES METEOS DANS LE JEU (cahier §134), avec le moteur des ciels de l'arene (SkyStage) : en dernier, apres le pack de shaders.
 * Chaque meteo a sa scene (client/meteo) ; elle se leve en huit secondes, et s'en va par sa propre fin. Tout s'y calcule depuis
 * l'heure du monde : deux joueurs voient le meme eclair au meme instant, sans que le serveur ait rien a envoyer.
 * L'arene se dessine par-dessus, dans la meme image : son phenomene se voit de tout le pays, tempete ou non.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class WeatherSky {

    private static final Map<Weather, Phenomenon> SCENES = new EnumMap<>(Weather.class);

    static {
        SCENES.put(Weather.EMBELLIE, new Clearing());
        SCENES.put(Weather.BATTUE, new Hunt());
        SCENES.put(Weather.AURORE, new Aurora());
        SCENES.put(Weather.HEURE_DOREE, new Golden());
        SCENES.put(Weather.NUIT, new Night());
        SCENES.put(Weather.METEORES, new Moonfall());
        SCENES.put(Weather.DECHIRURE, new Tear());
        SCENES.put(Weather.ORAGE, new Storm());
        SCENES.put(Weather.ECLIPSE, new Blackout());
    }

    /** Les ciels deja prepares, et ceux que la carte graphique a refuses. */
    private static final Set<Weather> WARM = EnumSet.noneOf(Weather.class);
    private static final Set<Weather> REFUSED = EnumSet.noneOf(Weather.class);

    /** Elle se leve en huit secondes, tombe en cinq. */
    private static final double RISE = 1.0 / 160;
    private static final double DROP = 1.0 / 100;

    /** La meteo dont on voit le ciel : la precedente finit de tomber avant que la suivante se leve. */
    private static Weather shown = Weather.CLEAR;
    private static double grow;
    private static double growWas;
    private static double fall;
    private static double fallWas;
    /** 1 dehors, 0 sous la terre ; a une fenetre, entre les deux. */
    private static double home = 1;
    private static double homeWas = 1;
    /** Depuis combien de tiques l'oeil ne recoit plus rien du ciel : au fond d'une mine, on ne dessine pas un ciel pour rien. */
    private static int buried;
    /** Le sol ou se tient l'oeil. Non un nombre : pas encore lu. */
    private static double ground = Double.NaN;
    /** Les toits autour de l'oeil, et ou en est leur releve. */
    private static final Roof ROOF = new Roof();
    private static BlockPos roofed = BlockPos.ZERO;
    private static int roofRow;
    /** De combien le pack de shaders couche la course du soleil. */
    private static double tilt;

    /** Un coup vu au loin, qu'on n'entend pas encore : le son fait trois cent quarante blocs par seconde. */
    private record Echo(double when, double x, double z, SoundEvent sound, float loud, float pitch, float shake) {
    }

    private static final double SOUND = 340.0;
    private static final List<Echo> ECHOES = new ArrayList<>();
    /** Pendant les prises d'images, le journal dit ce qu'on aurait entendu. */
    private static final boolean TOLD = System.getenv("EMERALDWEAPONS_PHOTOS") != null;
    /** Jusqu'a quelle seconde on a regarde le ciel. */
    private static double watched = -1;

    /** Le passage d'une faille : quand, et de quelle couleur. */
    private static final double BREAK = 0.75e9;
    private static long broken;
    private static float[] brokenTint = {1, 1, 1};
    /** L'image d'avant est a l'abri (SkyStage.keep). */
    private static boolean kept;

    private WeatherSky() {
    }

    /** Vrai si cette meteo a sa scene, et si la carte graphique sait la dessiner : les anciens effets s'effacent devant elle. */
    static boolean paints(Weather weather) {
        return SkyStage.ready() && SCENES.containsKey(weather) && !REFUSED.contains(weather);
    }

    /** Un ciel peint a ses propres nuages : ceux du jeu et de Distant Horizons, plats, lui laissent la place. */
    static boolean clearsClouds() {
        return paints(shown) && grow > 0.15 && fall < 0.85;
    }

    /** Prepare un ciel avant qu'il se leve : compile au dernier moment, il ferait sauter une image. */
    private static void warm(Weather weather) {
        Phenomenon scene = SCENES.get(weather);
        if (scene == null || !SkyStage.ready() || !WARM.add(weather)) {
            return;
        }
        long from = Util.getNanos();
        Canvas c = new Canvas();
        c.begin(0, 80, 0);
        scene.draw(c, 0, 1, 0, 0);
        if (!SkyStage.warm(c.mood.paint, c.mood.fine)) {
            REFUSED.add(weather);
        }
        LogUtils.getLogger().info("meteo : le ciel « {} » est {} ({} ms)", c.mood.paint, REFUSED.contains(weather) ? "refuse par la carte graphique" : "pret",
                (Util.getNanos() - from) / 1_000_000);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        if (WeatherClient.elsewhere()) {
            leave();                                           // ni son ciel, ni ses failles, ni son tonnerre ne sortent du monde
            return;
        }
        growWas = grow;
        fallWas = fall;
        homeWas = home;
        Weather now = WeatherClient.current();
        warm(now);
        int next = WeatherClient.pendingOrdinal();
        if (next >= 0 && next < Weather.values().length) {
            warm(Weather.values()[next]);
        }
        tilt = SunPath.tilt();
        if (shown == now) {
            grow = Math.min(1, grow + RISE);
            fall = Math.max(0, fall - 2 * DROP);
        } else if (SCENES.containsKey(shown) && grow > 0 && fall < 1) {
            fall = Math.min(1, fall + DROP);
        } else {
            shown = now;
            grow = growWas = fall = fallWas = 0;
        }
        BlockPos eye = BlockPos.containing(mc.gameRenderer.getMainCamera().getPosition());
        int sky = mc.level.getBrightness(LightLayer.SKY, eye);
        home += (Mth.clamp((sky - 3) / 9.0, 0, 1) - home) * 0.10;
        buried = sky == 0 ? buried + 1 : 0;
        // la carte des hauteurs « sans feuillage » n'arrive jamais chez le client : elle repondait « le fond du monde », et ni la brume
        // des vallees ni les impacts lointains ne se voyaient en jeu
        double under = Math.min(WeatherFxClient.ground(mc.level, eye.getX(), eye.getZ()), eye.getY());
        ground = Double.isNaN(ground) || Math.abs(under - ground) > 40 ? under : ground + (under - ground) * 0.03;
        if (grow > 0 && buried < 60) {
            roofs(mc.level, eye);
        }
        listen(mc.level, mc.gameRenderer.getMainCamera().getPosition(), mc.level.getGameTime() / 20.0);
    }

    /** Le releve des toits : quatre rangs par tique, tout d'un coup quand on vient d'arriver. */
    private static void roofs(ClientLevel level, BlockPos eye) {
        boolean fresh = ROOF.stamp == 0 || Math.abs(eye.getX() - roofed.getX()) > 12 || Math.abs(eye.getZ() - roofed.getZ()) > 12;
        roofed = eye;
        int half = Roof.SIDE / 2;
        for (int n = fresh ? Roof.SIDE : 4; n > 0; n--) {
            roofRow = roofRow + 1 & Roof.SIDE - 1;
            int z = eye.getZ() + (roofRow - eye.getZ() + half & Roof.SIDE - 1) - half;
            for (int k = 0; k < Roof.SIDE; k++) {
                int x = eye.getX() + k - half;
                int i = Roof.at(x, z);
                ROOF.rain[i] = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                ROOF.solid[i] = (float) WeatherFxClient.ground(level, x, z);
            }
        }
        ROOF.stamp++;
    }

    /** Ce qui entre du dehors, la ou est l'oeil : 1 a l'air libre, 0 au fond d'une mine. */
    static float open() {
        return (float) home;
    }

    // ================================================================ ce qu'on entend de loin

    /** Le tonnerre suit l'eclair, le fracas suit la chute : d'autant plus tard qu'ils sont loin. */
    private static void listen(ClientLevel level, Vec3 eye, double now) {
        if (watched < 0 || now < watched || now - watched > 2.0) {
            watched = now;                                      // on arrive, ou l'horloge a saute : rien a rattraper
            ECHOES.clear();
        }
        if (paints(shown) && grow > 0.45 && fall < 0.4) {
            switch (shown) {
                case ORAGE -> {
                    for (Storm.Flash f : Storm.between(watched, now)) {
                        if (f.kind() == Storm.STRIKE) {
                            thunder(f.born(), f.x(), f.z(), 0.62F, f.seed());
                        } else if (f.kind() == Storm.CRAWL) {
                            thunder(f.born() + 1.1, f.x(), f.z(), 0.42F, f.seed());
                        }
                    }
                }
                case NUIT -> {
                    for (Night.Flash f : Night.between(watched, now)) {
                        if (f.kind() == Night.STRIKE) {
                            double[] at = Night.foot(f);
                            thunder(f.born(), at[0], at[1], 0.52F, f.seed());
                        }
                    }
                }
                case METEORES -> {
                    for (Moonfall.Fall f : Moonfall.between(watched, now)) {
                        if (f.big()) {
                            double far = Math.hypot(f.to()[0], f.to()[2]);
                            ECHOES.add(new Echo(f.born() + f.life() + far / SOUND, f.to()[0], f.to()[2], SoundEvents.GENERIC_EXPLODE.value(),
                                    0.42F, 0.36F, 0.30F));
                        }
                    }
                }
                default -> {
                }
            }
        }
        watched = now;
        ECHOES.removeIf(e -> {
            if (e.when() > now) {
                return false;
            }
            if (home > 0.02 || buried < 60) {
                // pose a soixante blocs, du cote d'ou il vient : au-dela le jeu ne l'entendrait plus
                double far = Math.max(1.0, Math.hypot(e.x(), e.z()));
                float loud = e.loud() * (float) (0.45 + 0.55 * home);
                level.playLocalSound(eye.x + e.x() / far * 60.0, eye.y + 14.0, eye.z + e.z() / far * 60.0, e.sound(), SoundSource.WEATHER,
                        60.0F / (16.0F * (1.0F - loud)), e.pitch(), false);
                WeatherAtmosphere.shakeLocal(e.shake() * (float) home);
                if (TOLD) {
                    LogUtils.getLogger().info("photos : entendu a {} blocs, force {}, abri {}", Math.round(far), loud, home);
                }
            }
            return true;
        });
    }

    private static void thunder(double born, double x, double z, float pitch, long seed) {
        double far = Math.hypot(x, z);
        float loud = (float) Mth.clamp(0.56 - far / 2600.0, 0.14, 0.44);
        ECHOES.add(new Echo(born + far / SOUND, x, z, SoundEvents.LIGHTNING_BOLT_THUNDER, loud,
                pitch * (float) (0.80 + 0.40 * Canvas.hash(21, seed)), loud * 0.35F));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        leave();
        ArenaFar.clouds(false);
    }

    private static void leave() {
        RiftClient.leave();
        FissureRenderer.leave();
        StormArcRenderer.leave();
        kept = false;
        broken = 0;
        shown = Weather.CLEAR;
        grow = growWas = fall = fallWas = 0;
        ECHOES.clear();
        watched = -1;
        ground = Double.NaN;
        ROOF.stamp = 0;
    }

    /** On vient de passer une faille de cette sorte. */
    static void shatter(int kind) {
        if (kept) {
            broken = Util.getNanos();
            brokenTint = Gates.glow(kind);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !SkyStage.ready()) {
            return;
        }
        Phenomenon scene = Minecraft.getInstance().level.dimension() == Level.OVERWORLD && grow > 0 && fall < 1 && buried < 60 && !REFUSED.contains(shown) ? SCENES.get(shown) : null;
        if (scene != null || RiftClient.any() || FissureRenderer.any() || StormArcRenderer.any()) {
            sky(event, scene);
        }
        double gone = broken == 0 ? 1.0 : (Util.getNanos() - broken) / BREAK;
        if (gone < 1.0) {
            SkyStage.shatter((float) gone, brokenTint);
            return;
        }
        broken = 0;
        kept = RiftClient.any() && RiftClient.nearest(event.getCamera().getPosition()) < 9.0;
        if (kept) {
            SkyStage.keep();
        }
    }

    private static void sky(RenderLevelStageEvent event, @Nullable Phenomenon scene) {
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 eye = event.getCamera().getPosition();
        double tick = mc.level.getGameTime() + partial;
        double time = tick / 20.0;
        Canvas c = SkyStage.CANVAS;
        Weather weather = WeatherClient.current();
        double dark = weather == Weather.ECLIPSE ? 0.8 * WeatherClient.intensity() : 0.0;
        Daylight.set(c, mc.level.getSunAngle(partial), Math.max(dark, 0.55 * mc.level.getRainLevel(partial)), 0.6F);
        Daylight.path(c, mc.level.getSunAngle(partial), tilt);
        c.begin(eye.x, eye.y, eye.z);
        c.ground = Double.isNaN(ground) ? eye.y - 2 : ground;
        c.roof = ROOF;
        if (scene != null) {
            c.mood.inside = 1;
            c.mood.home = Mth.lerp(partial, homeWas, home);
            scene.draw(c, time, Mth.lerp(partial, growWas, grow), rage(), Mth.lerp(partial, fallWas, fall));
            fit(c.mood, event, mc, partial);
        }
        FissureRenderer.draw(c, eye, tick);
        StormArcRenderer.draw(c, tick, partial);
        RiftClient.draw(c, eye, tick);
        SkyStage.paint(event, partial, time);
    }

    /** L'air de la scene, accorde a ce que l'oeil voit vraiment. */
    private static void fit(Mood m, RenderLevelStageEvent event, Minecraft mc, float partial) {
        if (event.getCamera().getFluidInCamera() != FogType.NONE) {
            // la tete sous l'eau : ni pluie, ni brume, ni rayons
            m.rain = 0;
            m.mistK = 0;
            m.thick = 0;
            Mood.set(m.shaft, 0, 0, 0);
        }
        if (ArenaFar.planes(partial) == null) {
            // sans Distant Horizons le pays s'arrete net a la distance de rendu : il se fond avant, dans le bas du ciel
            float end = mc.gameRenderer.getRenderDistance();
            m.skyFrom = Math.min(m.skyFrom, end * 0.45F);
            m.skyTo = Math.min(m.skyTo, end * 0.90F);
            m.shutFrom = Math.min(m.shutFrom, end * 0.62F);
            m.shutTo = Math.min(m.shutTo, end * 0.96F);
            m.shut = 1;
        }
    }

    /** Ce qui excite le ciel : avant un choc de gravite, la dechirure se tend ; une horreur approche, et l'eclipse se retire. */
    private static double rage() {
        return switch (shown) {
            case DECHIRURE -> WeatherFxClient.strain();
            case ECLIPSE -> EclipseClient.danger();
            default -> 0.0;
        };
    }
}
