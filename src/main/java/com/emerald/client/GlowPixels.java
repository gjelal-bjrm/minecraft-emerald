package com.emerald.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * La lumiere en PIXELS (cahier §116) : poses dans le repere de la piece, au grain de son dessin. Rien n'est agrandi, rien n'est flou : la lueur a le grain du jeu.
 */
final class GlowPixels {

    private final PoseStack.Pose pose;
    private final VertexConsumer out;

    /** @param on vrai pour la lumiere posee SUR la piece, faux pour celle qui l'entoure */
    GlowPixels(PoseStack.Pose pose, MultiBufferSource buffer, boolean on) {
        this.pose = pose;
        this.out = buffer.getBuffer(on ? ModRenderTypes.GLOW_ON : ModRenderTypes.GLOW_AROUND);
    }

    /** Un carre : son centre et ses deux demi-cotes. */
    void quad(float x, float y, float z, float ux, float uy, float uz, float vx, float vy, float vz,
              float nx, float ny, float nz, int rgb, float alpha) {
        if (alpha < 0.03F) {
            return;
        }
        int a = (int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255);
        vertex(x - ux - vx, y - uy - vy, z - uz - vz, nx, ny, nz, rgb, a);
        vertex(x + ux - vx, y + uy - vy, z + uz - vz, nx, ny, nz, rgb, a);
        vertex(x + ux + vx, y + uy + vy, z + uz + vz, nx, ny, nz, rgb, a);
        vertex(x - ux + vx, y - uy + vy, z - uz + vz, nx, ny, nz, rgb, a);
    }

    private void vertex(float x, float y, float z, float nx, float ny, float nz, int rgb, int a) {
        this.out.addVertex(this.pose, x, y, z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, a)
                .setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(this.pose, nx, ny, nz);
    }

    /**
     * L'EFFET DES RARETES 7 ET 8 : un ruban de lumiere qui s'enroule autour de la piece et tourne. Une vague
     * claire le parcourt de bas en haut et l'elargit au passage. Legendaire (7) : un ruban orange.
     * Phenomenal (8) : deux, rouges, qui se croisent.
     *
     * @param from   le pied de l'axe ; axis : du pied au sommet (sa longueur compte)
     * @param radius le rayon ; wide : la demi-largeur du ruban au repos
     */
    void spiral(Vector3f from, Vector3f axis, float radius, float wide, float turns, int rank, float time) {
        int rgb = rank >= 8 ? 0xFF1C40 : 0xFF6A08;
        Vector3f up = new Vector3f(axis).normalize();
        Vector3f side = Math.abs(up.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 0, 1);
        Vector3f front = new Vector3f(up).cross(side).normalize();
        int strands = rank >= 8 ? 2 : 1;
        int n = Math.round(turns * 16);
        float head = time / 30.0F % 1.5F;
        for (int strand = 0; strand < strands; strand++) {
            float way = strand == 0 ? 1.0F : -1.0F;             // les deux rubans se croisent
            for (int i = 0; i < n; i++) {
                float s = (i + 0.5F) / n;
                float behind = head - s;
                float wave = behind < 0.0F ? Math.max(0.0F, 1.0F + behind * 12.0F) : Math.max(0.0F, 1.0F - behind * 2.4F);
                float ends = Math.min(1.0F, Math.min(s, 1.0F - s) * 7.0F);
                Vector3f a = around(from, axis, side, front, radius, (s - 0.5F / n), turns, way, time);
                Vector3f b = around(from, axis, side, front, radius, (s + 0.5F / n), turns, way, time);
                Vector3f c = new Vector3f(a).add(b).mul(0.5F);
                Vector3f u = new Vector3f(b).sub(a).mul(0.52F);
                float h = wide * (0.55F + 1.0F * wave) * (0.35F + 0.65F * ends);
                Vector3f normal = new Vector3f(c).sub(from).normalize();
                quad(c.x, c.y, c.z, u.x, u.y, u.z, up.x * h, up.y * h, up.z * h, normal.x, normal.y, normal.z,
                        mix(rgb, 0xFFF0C8, wave * wave * 0.45F), 1.0F);
            }
        }
    }

    private static Vector3f around(Vector3f from, Vector3f axis, Vector3f side, Vector3f front, float radius,
                                   float s, float turns, float way, float time) {
        float angle = (s * turns * Mth.TWO_PI - time * 0.07F) * way + (way < 0.0F ? Mth.PI : 0.0F);
        return new Vector3f(from).add(axis.x * s, axis.y * s, axis.z * s)
                .add(new Vector3f(side).mul(Mth.cos(angle) * radius))
                .add(new Vector3f(front).mul(Mth.sin(angle) * radius));
    }

    static int mix(int a, int b, float t) {
        int r = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255);
        int g = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255);
        int l = (int) Mth.lerp(t, a & 255, b & 255);
        return r << 16 | g << 8 | l;
    }

    /** Un tirage fixe par case, de zero a un. */
    static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0F;
    }

    /** Un bruit doux, de zero a un : ce qui fait vaciller les flammes. */
    static float noise(float x, float y) {
        int ix = Mth.floor(x);
        int iy = Mth.floor(y);
        float fx = x - ix;
        float fy = y - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        return Mth.lerp(fy, Mth.lerp(fx, hash(ix, iy), hash(ix + 1, iy)),
                Mth.lerp(fx, hash(ix, iy + 1), hash(ix + 1, iy + 1)));
    }
}
