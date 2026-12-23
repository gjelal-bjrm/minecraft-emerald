package com.emerald.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * De quoi dessiner dans le ciel : des lueurs rondes et des rubans, en coordonnees relatives a la camera.
 * Tout est ecrit dans les deux sens : le rendu « lightning » (additif) elimine les faces arriere.
 */
final class SkyDraw {

    /**
     * NOTRE TAMPON, pas celui du jeu : sous Iris, celui-ci ne se vide pas quand on le demande, il
     * remet tout a la fin et choisit l'ordre. Le ciel a besoin du sien : le voile, puis ce qui brille.
     */
    private static final net.minecraft.client.renderer.MultiBufferSource.BufferSource SOURCE =
            net.minecraft.client.renderer.MultiBufferSource.immediate(
                    new com.mojang.blaze3d.vertex.ByteBufferBuilder(786432));

    static net.minecraft.client.renderer.MultiBufferSource.BufferSource source() {
        return SOURCE;
    }

    private SkyDraw() {
    }

    /** Une direction du ciel, en degres : azimut (0 = est, 90 = sud) et elevation. */
    static Vec3 dir(double azimuth, double elevation) {
        double a = Math.toRadians(azimuth);
        double e = Math.toRadians(elevation);
        return new Vec3(Math.cos(e) * Math.cos(a), Math.sin(e), Math.cos(e) * Math.sin(a));
    }

    static void quad(Matrix4f m, VertexConsumer vc, Vec3 a, float[] ca, Vec3 b, float[] cb, Vec3 c, float[] cc,
                     Vec3 d, float[] cd) {
        vertex(m, vc, a, ca);
        vertex(m, vc, b, cb);
        vertex(m, vc, c, cc);
        vertex(m, vc, d, cd);
        vertex(m, vc, d, cd);
        vertex(m, vc, c, cc);
        vertex(m, vc, b, cb);
        vertex(m, vc, a, ca);
    }

    static void vertex(Matrix4f m, VertexConsumer vc, Vec3 p, float[] c) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z)
                .setColor(Mth.clamp(c[0], 0F, 1F), Mth.clamp(c[1], 0F, 1F), Mth.clamp(c[2], 0F, 1F),
                        Mth.clamp(c[3], 0F, 1F));
    }

    static float[] rgba(int rgb, float alpha) {
        return new float[]{(rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, alpha};
    }

    static float[] mix(float[] a, float[] b, float t) {
        return new float[]{Mth.lerp(t, a[0], b[0]), Mth.lerp(t, a[1], b[1]), Mth.lerp(t, a[2], b[2]),
                Mth.lerp(t, a[3], b[3])};
    }

    /** Un disque face au regard, de « inner » a « outer », en degrade ; inner nul : un disque plein. */
    static void disc(Matrix4f m, VertexConsumer vc, Vec3 center, double inner, double outer, float[] in, float[] out) {
        Vec3 look = center.normalize();
        Vec3 right = Math.abs(look.y) > 0.98 ? new Vec3(1, 0, 0) : look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(look).normalize();
        int n = 40;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n;
            double a1 = Math.PI * 2 * (i + 1) / n;
            Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
            Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));
            quad(m, vc, center.add(d0.scale(inner)), in, center.add(d1.scale(inner)), in,
                    center.add(d1.scale(outer)), out, center.add(d0.scale(outer)), out);
        }
    }

    /** Une lueur ronde : pleine au centre, eteinte au bord, sans marche visible. */
    static void glow(Matrix4f m, VertexConsumer vc, Vec3 center, double radius, int rgb, float alpha) {
        disc(m, vc, center, 0.0, radius * 0.35, rgba(rgb, alpha), rgba(rgb, alpha * 0.42F));
        disc(m, vc, center, radius * 0.35, radius * 0.68, rgba(rgb, alpha * 0.42F), rgba(rgb, alpha * 0.10F));
        disc(m, vc, center, radius * 0.68, radius, rgba(rgb, alpha * 0.10F), rgba(rgb, 0.0F));
    }

    /**
     * Un ruban face au regard, plein sur son axe et fondu a ses deux bords. Les largeurs et les
     * couleurs se donnent point par point.
     */
    static void ribbon(Matrix4f m, VertexConsumer vc, Vec3[] path, double[] width, float[][] colour) {
        Vec3[] side = new Vec3[path.length];
        for (int i = 0; i < path.length; i++) {
            Vec3 along = path[Math.min(path.length - 1, i + 1)].subtract(path[Math.max(0, i - 1)]);
            Vec3 s = along.cross(path[i]);
            side[i] = s.lengthSqr() < 1.0E-9 ? new Vec3(0, 1, 0) : s.normalize();
        }
        for (int i = 0; i + 1 < path.length; i++) {
            float[] e0 = {colour[i][0], colour[i][1], colour[i][2], 0.0F};
            float[] e1 = {colour[i + 1][0], colour[i + 1][1], colour[i + 1][2], 0.0F};
            for (int way = -1; way <= 1; way += 2) {
                quad(m, vc, path[i], colour[i], path[i + 1], colour[i + 1],
                        path[i + 1].add(side[i + 1].scale(width[i + 1] * way)), e1,
                        path[i].add(side[i].scale(width[i] * way)), e0);
            }
        }
    }

    /** Un bruit doux entre 0 et 1, en une dimension. */
    static double noise(double x, long seed) {
        long i = Mth.lfloor(x);
        double f = x - i;
        f = f * f * (3 - 2 * f);
        return hash(i, seed) * (1 - f) + hash(i + 1, seed) * f;
    }

    static double hash(long i, long seed) {
        long h = i * 0x9E3779B97F4A7C15L ^ seed * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h & 0xFFFFFF) / (double) 0xFFFFFF;
    }
}
