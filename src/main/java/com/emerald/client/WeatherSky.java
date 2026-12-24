package com.emerald.client;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Daylight;
import com.emerald.client.arena.Phenomenon;
import com.emerald.client.meteo.Gates;
import com.emerald.client.meteo.Tear;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.weather.Weather;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;

/**
 * LES METEOS DANS LE JEU (cahier §134), avec le moteur des ciels de l'arene (SkyStage) : en dernier, apres le pack de shaders.
 * Chaque meteo a sa scene (client/meteo) ; elle se leve en huit secondes, et s'en va par sa propre fin.
 * L'arene se dessine par-dessus, dans la meme image : son phenomene se voit de tout le pays, tempete ou non.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class WeatherSky {

    private static final Map<Weather, Phenomenon> SCENES = new EnumMap<>(Weather.class);

    static {
        SCENES.put(Weather.DECHIRURE, new Tear());
    }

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
    private static double ground = 64;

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
        return SkyStage.ready() && SCENES.containsKey(weather);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        growWas = grow;
        fallWas = fall;
        homeWas = home;
        Weather now = WeatherClient.current();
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
        int under = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, eye.getX(), eye.getZ());
        ground += (Math.min(under, eye.getY()) - ground) * 0.03;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        RiftClient.leave();
        kept = false;
        broken = 0;
        shown = Weather.CLEAR;
        grow = growWas = fall = fallWas = 0;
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
        Phenomenon scene = Minecraft.getInstance().level.dimension() == Level.OVERWORLD && grow > 0 && fall < 1 && buried < 60 ? SCENES.get(shown) : null;
        if (scene != null || RiftClient.any()) {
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
        c.begin(eye.x, eye.y, eye.z);
        c.ground = ground;
        if (scene != null) {
            c.mood.inside = 1;
            c.mood.home = Mth.lerp(partial, homeWas, home);
            scene.draw(c, time, Mth.lerp(partial, growWas, grow), rage(partial), Mth.lerp(partial, fallWas, fall));
        }
        RiftClient.draw(c, eye, tick);
        SkyStage.paint(event, partial, time);
    }

    /** Ce qui excite le ciel : avant un choc de gravite, la dechirure se tend. */
    private static double rage(float partial) {
        return shown == Weather.DECHIRURE ? WeatherFxClient.strain() : 0.0;
    }
}
