package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.weather.Weather;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Le voile de ciel : ce qui COUVRE le ciel pendant une meteo.
 *
 * Les brumes des meteos passaient par les evenements de brouillard
 * (ComputeFogColor, RenderFog). Deux limites, vues en jeu : le brouillard
 * vanilla ne touche pas le ciel -- on avait « du brouillard au sol et nulle
 * part ailleurs » --, et un pack de shaders recalcule le brouillard a sa
 * maniere et ignore les notres : sous Complementary, une Pluie de Meteores
 * se jouait sous un beau ciel bleu.
 *
 * On dessine donc le ciel couvert NOUS-MEMES : une coupole autour de la
 * camera, en geometrie ordinaire avec test et ecriture de profondeur, a la
 * FIN du rendu du monde. Ce qui est plus proche que son rayon reste visible ;
 * le ciel et le terrain plus lointains disparaissent derriere elle -- le
 * voile est le mur de brouillard lui-meme, a la distance que chaque meteo
 * choisit (voir WeatherClient.veilFor). Son opacite monte avec l'intensite.
 *
 * Pourquoi a la fin et pas juste apres le ciel : sous Iris, tout ce qui se
 * dessine pendant la phase « ciel » passe par le programme de ciel du pack,
 * qui calcule sa propre couleur et ignore la notre -- la coupole devenait
 * du ciel bleu. Apres la meteo, la phase est retombee, et la coupole est un
 * objet comme un autre, a une distance que le pack embrume a peine.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class SkyVeilRenderer {

    /** Tranches en azimut et en elevation. */
    private static final int AZIMUTHS = 48;
    private static final int BANDS = 32;
    /** La coupole descend sous l'horizon : depuis une hauteur, le ciel se voit aussi en bas. */
    private static final double ELEVATION_MIN = Math.toRadians(-28.0);
    private static final double ELEVATION_MAX = Math.toRadians(90.0);

    private SkyVeilRenderer() {
    }

    // APRES LE TERRAIN, AVANT LES PARTICULES : le voile ecrit la profondeur, elles aussi. Dessine apres
    // elles, il s'arretait a leurs bords fondus : fumee et cendre avaient un lisere de ciel bleu.
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRIPWIRE_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        veil(event, mc, partial);
        // LES PIECES DU CIEL, apres le voile et devant lui (il ecrit la profondeur)
        SkyScenes.draw(event.getPoseStack().last().pose(), mc.level,
                Math.min(135.0, mc.gameRenderer.getRenderDistance() * 0.8), partial);
    }

    private static void veil(RenderLevelStageEvent event, Minecraft mc, float partial) {
        float intensity = WeatherClient.intensity();
        if (intensity <= 0.02F) {
            return;
        }
        Weather w = WeatherClient.current();
        if (w == Weather.ECLIPSE) {
            // PLUS DE COUPOLES POUR L'ECLIPSE (cahier §108) : elles faisaient un cercle au sol et un
            // quadrille au loin. Son noir est l'Obscurite, dosee par EclipseClient.darkness.
            return;
        }
        float[] veil = WeatherSky.paints(w) ? null : WeatherClient.veilFor(w, mc.level.getGameTime() + partial);
        if (veil == null) {
            return;
        }
        float alpha = veil[3] * intensity;
        if (alpha <= 0.01F) {
            return;
        }
        // le rayon est la distance du voile : plus pres que le terrain lointain,
        // qui disparait derriere lui comme dans un brouillard
        double radius = Math.min(veil[5], mc.gameRenderer.getRenderDistance() * 0.9);
        // LA CLARTE DU CIEL. getStarBrightness vaut zero en plein jour et un en
        // pleine nuit : le voile suit, avec un plancher pour qu'il reste lisible.
        // Sans cela, la Brume Prismatique devenait des taches blanches
        // lumineuses la nuit, surtout sous un shader qui assombrit tout le reste.
        float night = mc.level.getStarBrightness(partial);
        float lit = 0.16F + 0.84F * (1.0F - Math.min(1.0F, Math.max(0.0F, night)));
        if (w == Weather.ORAGE) {
            lit = Math.max(lit, WeatherAtmosphere.flash());   // l'eclair allume la nuit aussi
        }
        draw(event.getPoseStack(), veil[0] * lit, veil[1] * lit, veil[2] * lit,
                alpha, veil[4], radius);
    }

    /**
     * La coupole, en bandes d'elevation. L'opacite peut s'amincir vers le
     * zenith (zenith < 1) : une brume laisse passer un peu de lumiere en haut,
     * un ciel de cendres non.
     */
    private static void draw(PoseStack pose, float r, float g, float b, float alpha, float zenith,
                             double radius) {
        MultiBufferSource.BufferSource buffer = SkyDraw.source();
        Matrix4f matrix = pose.last().pose();
        VertexConsumer vc = buffer.getBuffer(ModRenderTypes.SKY_VEIL);
        for (int band = 0; band < BANDS; band++) {
            double e0 = ELEVATION_MIN + (ELEVATION_MAX - ELEVATION_MIN) * band / BANDS;
            double e1 = ELEVATION_MIN + (ELEVATION_MAX - ELEVATION_MIN) * (band + 1) / BANDS;
            float a0 = alpha * fade(e0, zenith);
            float a1 = alpha * fade(e1, zenith);
            float d0 = depth(e0);
            float d1 = depth(e1);
            for (int i = 0; i < AZIMUTHS; i++) {
                double az0 = Math.PI * 2.0 * i / AZIMUTHS;
                double az1 = Math.PI * 2.0 * (i + 1) / AZIMUTHS;
                // dans les deux sens : ce rendu elimine les faces arriere, une seule des deux se voit
                vertex(matrix, vc, e0, az0, radius, r * d0, g * d0, b * d0, a0);
                vertex(matrix, vc, e0, az1, radius, r * d0, g * d0, b * d0, a0);
                vertex(matrix, vc, e1, az1, radius, r * d1, g * d1, b * d1, a1);
                vertex(matrix, vc, e1, az0, radius, r * d1, g * d1, b * d1, a1);
                vertex(matrix, vc, e1, az0, radius, r * d1, g * d1, b * d1, a1);
                vertex(matrix, vc, e1, az1, radius, r * d1, g * d1, b * d1, a1);
                vertex(matrix, vc, e0, az1, radius, r * d0, g * d0, b * d0, a0);
                vertex(matrix, vc, e0, az0, radius, r * d0, g * d0, b * d0, a0);
            }
        }
        buffer.endBatch(ModRenderTypes.SKY_VEIL);
    }

    /** Un ciel qui PESE : la lumiere rase l'horizon, et le haut s'enfonce. */
    private static float depth(double elevation) {
        double t = Math.min(1.0, Math.max(0.0, elevation / Math.toRadians(62.0)));
        return (float) (1.35 - 0.95 * Math.pow(t, 0.65));
    }

    private static float fade(double elevation, float zenith) {
        double t = (elevation - ELEVATION_MIN) / (ELEVATION_MAX - ELEVATION_MIN);
        // SOUS L'HORIZON, LE VOILE S'EFFACE : la coupole coupait le sol en un cercle pale autour du joueur
        double foot = Math.min(1.0, Math.max(0.0, (elevation - Math.toRadians(-9.0)) / Math.toRadians(12.0)));
        return (float) ((1.0 - (1.0 - zenith) * t) * foot * foot * (3.0 - 2.0 * foot));
    }

    private static void vertex(Matrix4f matrix, VertexConsumer vc, double elevation, double azimuth,
                               double radius, float r, float g, float b, float a) {
        float x = (float) (Math.cos(elevation) * Math.cos(azimuth) * radius);
        float y = (float) (Math.sin(elevation) * radius);
        float z = (float) (Math.cos(elevation) * Math.sin(azimuth) * radius);
        vc.addVertex(matrix, x, y, z).setColor(r, g, b, a);
    }
}
