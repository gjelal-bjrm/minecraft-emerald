package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.weather.Weather;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;


/**
 * L'Aurore : des rideaux de lumiere qui prennent tout le ciel.
 *
 * Deux erreurs successives valent d'etre notees, parce qu'elles se ressemblent
 * de loin et ne se soignent pas pareil.
 *
 * La premiere version la faisait en particules -- trois par tick dans un volume
 * de quatre-vingts blocs de cote, une pour mille metres cubes. Invisible par
 * arithmetique. Et meme en multipliant le nombre, des points epars ne font pas
 * un rideau : il y manque la continuite, qui est ce qu'on reconnait dans une
 * aurore. D'ou la geometrie.
 *
 * La seconde etait un bug de REPERE. Dans RenderLevelStageEvent, la pile de
 * transformations est relative a la CAMERA : un sommet en (x, y, z) atterrit a
 * (camX + x, camY + y, camZ + z). En y passant des coordonnees du monde, on
 * dessinait a peu pres au double de la position du joueur -- des centaines de
 * blocs plus loin, et a l'altitude 62 plutot qu'au-dessus de lui. Il en restait
 * un lisere lointain, ce qui ressemblait a un probleme d'echelle alors que
 * c'etait un probleme de place.
 *
 * Tout est donc en coordonnees RELATIVES A LA CAMERA ici, et rien d'autre. Le
 * monde n'intervient que dans la phase des ondulations, pour que les rideaux
 * derivent au-dessus du paysage au lieu de coller au joueur.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class AuroraRenderer {

    /** Assez pour couvrir le ciel d'un bord a l'autre du champ de vision. */
    private static final int RIBBONS = 5;

    /** Segments par ruban : c'est ce qui rend l'ondulation lisse. */
    private static final int SEGMENTS = 96;

    /** Longueur d'un ruban. Il doit sortir du champ des deux cotes. */
    private static final double LENGTH = 520.0;

    /** Ecart entre deux rubans, perpendiculairement. */
    private static final double SPACING = 72.0;

    /** Hauteur du bord inferieur AU-DESSUS DE LA CAMERA. */
    private static final double BASE = 64.0;

    /** 0 -> 1 : l'aurore s'allume et s'eteint, elle ne claque pas. */
    private static float intensity;

    private AuroraRenderer() {
    }

    /** Pour l'ambiance sonore et lumineuse, qui suit le meme fondu. */
    public static float intensity() {
        return intensity;
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        boolean on = WeatherClient.current() == Weather.AURORE && !WeatherSky.paints(Weather.AURORE);
        intensity = Math.max(0.0F, Math.min(1.0F, intensity + (on ? 0.010F : -0.014F)));
        if (intensity <= 0.01F) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = mc.level.getGameTime() + partial;
        draw(event.getPoseStack(), event.getCamera(), time);
    }

    private static void draw(PoseStack pose, Camera camera, double time) {
        Vec3 eye = camera.getPosition();
        MultiBufferSource.BufferSource buffer = SkyDraw.source();
        // le melange additif des eclairs : la lumiere s'AJOUTE au ciel au lieu
        // de le masquer, ce qui est exactement ce que fait une aurore
        VertexConsumer consumer = buffer.getBuffer(ModRenderTypes.SKY_LIGHT);
        // AUCUNE translation : on est deja dans le repere de la camera
        Matrix4f matrix = pose.last().pose();
        for (int r = 0; r < RIBBONS; r++) {
            drawRibbon(matrix, consumer, eye, time, r);
        }
        buffer.endBatch(ModRenderTypes.SKY_LIGHT);
    }

    /**
     * LE PROFIL D'UN RIDEAU, du bas vers le haut : {hauteur, lumiere}. Le bas s'allumait d'un coup et
     * se coupait au couteau, comme une bande de papier. Un vrai rideau a une lisiere vive mais fondue,
     * puis des rayons qui s'eteignent tres haut.
     */
    private static final float[][] PROFILE = {
            {0.00F, 0.00F}, {0.045F, 0.55F}, {0.10F, 1.00F}, {0.22F, 0.62F}, {0.42F, 0.30F}, {0.70F, 0.10F},
            {1.00F, 0.00F}};

    /** Du vert au bas, du cyan, puis du violet et du rose en haut : l'ordre d'une vraie aurore. */
    private static final int[] RAMP = {0x58FFA0, 0x4CFFB4, 0x46F0D8, 0x58A8FF, 0x8C6CFF, 0xD05CF0, 0xFF6CC8};

    /**
     * Un rideau : une bande verticale qui serpente au-dessus de la tete, pliee en grandes draperies et
     * striee de rayons. Les rideaux sont EVENTES plutot que paralleles : l'ensemble se lit de partout.
     */
    private static void drawRibbon(Matrix4f matrix, VertexConsumer consumer,
                                   Vec3 eye, double time, int index) {
        double centered = index - (RIBBONS - 1) / 2.0;
        double heading = Math.toRadians(20.0 + centered * 27.0);
        double dirX = Math.cos(heading);
        double dirZ = Math.sin(heading);
        double phase = index * 2.1;
        double height = 88.0 + (index % 3) * 26.0;
        double worldAlong = eye.x * dirX + eye.z * dirZ;
        // un rideau vit : il s'allume et s'efface sur une minute, jamais tous ensemble
        float breath = (float) (0.76 + 0.24 * Math.sin(time * 0.006 + phase * 1.9));
        double step = LENGTH / SEGMENTS;
        // on accroche les points au MONDE : sans cela les stries glissent avec le joueur
        double shift = worldAlong - Math.floor(worldAlong / step) * step;

        Vec3[] low = new Vec3[SEGMENTS + 1];
        float[] light = new float[SEGMENTS + 1];
        double[] tall = new double[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            double along = -LENGTH / 2 + i * step - shift;
            double w = worldAlong + along;
            double fold = Math.sin(w * 0.011 + time * 0.0042 + phase) * 26.0
                    + Math.sin(w * 0.034 - time * 0.0065 + phase * 1.4) * 9.0
                    + Math.sin(w * 0.090 + time * 0.0100 + phase) * 2.6;
            double offset = centered * SPACING + fold;
            double lift = Math.sin(w * 0.008 + phase) * 12.0;
            low[i] = new Vec3(along * dirX - offset * dirZ, BASE + lift, along * dirZ + offset * dirX);
            // LES RAYONS : deux bruits qui se croisent, et leur hauteur suit leur lumiere
            double ray = 0.55 * SkyDraw.noise(w * 0.16 + time * 0.010, index)
                    + 0.45 * SkyDraw.noise(w * 0.41 - time * 0.016, index + 40);
            double patch = SkyDraw.noise(w * 0.013 - time * 0.0022, index + 90);
            float edge = (float) Math.pow(Math.sin(Math.PI * i / SEGMENTS), 0.7);
            light[i] = (float) ((0.22 + 1.05 * ray * ray) * (0.52 + 0.78 * patch)) * edge * breath * intensity;
            tall[i] = height * (0.65 + 0.70 * ray);
        }
        for (int i = 0; i < SEGMENTS; i++) {
            for (int k = 0; k + 1 < PROFILE.length; k++) {
                SkyDraw.quad(matrix, consumer,
                        low[i].add(0, PROFILE[k][0] * tall[i], 0), tone(k, light[i]),
                        low[i + 1].add(0, PROFILE[k][0] * tall[i + 1], 0), tone(k, light[i + 1]),
                        low[i + 1].add(0, PROFILE[k + 1][0] * tall[i + 1], 0), tone(k + 1, light[i + 1]),
                        low[i].add(0, PROFILE[k + 1][0] * tall[i], 0), tone(k + 1, light[i]));
            }
        }
    }

    private static float[] tone(int level, float light) {
        return SkyDraw.rgba(RAMP[level], Math.min(1.0F, PROFILE[level][1] * light * 1.7F));
    }
}
