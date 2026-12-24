package com.emerald.client;

import com.emerald.fx.WeaponFx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Le crayon des effets d'armes (cahier §120) : des dessins de tools/weapon_fx.py et des cristaux, poses dans
 * le monde. Une couleur par quad : sous un shader, un quad de deux couleurs se coupe en triangles.
 */
final class FxPen {

    /** Les cases de la planche textures/fx/weapons.png (1024 x 512). */
    enum Sprite {
        SIGIL(0, 0, 256, 256, true), STAR(256, 0, 256, 256, true), RING(512, 0, 256, 256, true), SLASH(768, 0, 256, 256),
        EDGE(0, 256, 256, 256), CRACK(256, 256, 256, 256), FLARE(512, 256, 64, 64, true), GLOW(576, 256, 64, 64, true),
        CURTAIN(640, 256, 64, 64, true), STREAK(704, 256, 64, 16, true), PETAL(704, 272, 64, 48, true),
        /** Un trait aux bords fondus ; un trait plein. */
        SOFT(770, 256, 4, 32, true), SOLID(786, 258, 4, 4);

        final float u0;
        final float v0;
        final float u1;
        final float v1;

        /** De la lumiere, qui s'ajoute a ce qu'il y a derriere. */
        final boolean light;

        Sprite(int x, int y, int w, int h) {
            this(x, y, w, h, false);
        }

        Sprite(int x, int y, int w, int h, boolean light) {
            this.light = light;
            this.u0 = (x + 0.1F) / 1024.0F;
            this.v0 = (y + 0.1F) / 512.0F;
            this.u1 = (x + w - 0.1F) / 1024.0F;
            this.v1 = (y + h - 0.1F) / 512.0F;
        }
    }

    static final Vec3 UP = new Vec3(0, 1, 0);

    private final PoseStack.Pose pose;
    private final VertexConsumer solid;
    private final VertexConsumer lines;
    private final VertexConsumer lights;
    private final Vec3 eye;

    FxPen(PoseStack.Pose pose, VertexConsumer solid, VertexConsumer lines, VertexConsumer lights, Vec3 eye) {
        this.pose = pose;
        this.solid = solid;
        this.lines = lines;
        this.lights = lights;
        this.eye = eye;
    }

    // ------------------------------------------------------------ les formes

    private void quad(VertexConsumer out, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float v0, float u1, float v1, int rgb, double alpha) {
        int al = (int) (Mth.clamp(alpha, 0.0, 1.0) * 255);
        if (al < 4) {
            return;
        }
        vertex(out, a, u0, v1, rgb, al);
        vertex(out, b, u1, v1, rgb, al);
        vertex(out, c, u1, v0, rgb, al);
        vertex(out, d, u0, v0, rgb, al);
    }

    private void vertex(VertexConsumer out, Vec3 p, float u, float v, int rgb, int alpha) {
        out.addVertex(this.pose, (float) (p.x - this.eye.x), (float) (p.y - this.eye.y), (float) (p.z - this.eye.z))
                .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, alpha).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(this.pose, 0, 1, 0);
    }

    private VertexConsumer of(Sprite s) {
        return s.light ? this.lights : this.lines;
    }

    /** L'onde aux sept couleurs : la couronne du dessin RING, par secteurs. */
    void rainbowRing(Vec3 c, Vec3 normal, double radius, double turn, double alpha) {
        Vec3[] b = basis(normal);
        Sprite s = Sprite.RING;
        int al = (int) (Mth.clamp(alpha, 0.0, 1.0) * 255);
        int n = 42;
        for (int i = 0; al >= 4 && i < n; i++) {
            double a0 = Math.PI * 2 * i / n;
            double a1 = Math.PI * 2 * (i + 1) / n;
            int rgb = tint(WeaponFx.RAINBOW, (float) i / n);
            corner(c, b, s, radius, 0.55, a0, turn, rgb, al);
            corner(c, b, s, radius, 0.55, a1, turn, rgb, al);
            corner(c, b, s, radius, 1.0, a1, turn, rgb, al);
            corner(c, b, s, radius, 1.0, a0, turn, rgb, al);
        }
    }

    private void corner(Vec3 c, Vec3[] b, Sprite s, double radius, double part, double angle, double turn, int rgb, int alpha) {
        vertex(this.lights, rim(c, b, radius * part, angle + turn), (float) Mth.lerp(0.5 + 0.5 * part * Math.cos(angle), s.u0, s.u1),
                (float) Mth.lerp(0.5 + 0.5 * part * Math.sin(angle), s.v0, s.v1), rgb, alpha);
    }

    /** Nul contre l'oeil, entier a quatre blocs : ce que l'on tire ne doit pas barrer sa propre vue. */
    double clear(Vec3 p) {
        return Mth.clamp((this.eye.distanceTo(p) - 1.3) / 3.0, 0.0, 1.0);
    }

    /** Un point ramene vers la camera, pour qu'un eclat ne reste pas cache dans le corps qu'il touche. */
    Vec3 toward(Vec3 p, double by) {
        Vec3 d = this.eye.subtract(p);
        return d.length() <= by + 0.3 ? p : p.add(d.normalize().scale(by));
    }

    /** Un dessin, son centre et ses deux demi-axes. */
    void sprite(Sprite s, Vec3 c, Vec3 ux, Vec3 uy, int rgb, double alpha) {
        quad(of(s), c.subtract(ux).subtract(uy), c.add(ux).subtract(uy), c.add(ux).add(uy), c.subtract(ux).add(uy),
                s.u0, s.v0, s.u1, s.v1, rgb, alpha);
    }

    /** Un dessin a plat dans le plan de cette normale, tourne de « roll ». */
    void flat(Sprite s, Vec3 c, Vec3 normal, double radius, double roll, int rgb, double alpha) {
        Vec3[] b = basis(normal);
        double cos = Math.cos(roll) * radius;
        double sin = Math.sin(roll) * radius;
        sprite(s, c, b[0].scale(cos).add(b[1].scale(sin)), b[1].scale(cos).subtract(b[0].scale(sin)), rgb, alpha);
    }

    /** Un dessin tourne vers la camera. */
    void facing(Sprite s, Vec3 c, double radius, double roll, int rgb, double alpha) {
        flat(s, c, this.eye.subtract(c), radius, roll, rgb, alpha);
    }

    /** Un dessin debout, qui ne tourne vers la camera qu'autour de la verticale : une flamme. */
    void standing(Sprite s, Vec3 foot, double half, double height, int rgb, double alpha) {
        Vec3 look = new Vec3(this.eye.x - foot.x, 0, this.eye.z - foot.z);
        Vec3 side = look.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : new Vec3(-look.z, 0, look.x).normalize();
        sprite(s, foot.add(0, height / 2, 0), side.scale(half), UP.scale(height / 2), rgb, alpha);
    }

    /** Un trait d'un point a l'autre, dont la largeur fait face a la camera. */
    void line(Vec3 a, Vec3 b, double wa, double wb, int rgb, double alpha) {
        line(Sprite.SOLID, a, b, wa, wb, rgb, alpha);
    }

    /** Une langue de lumiere : fine aux deux bouts, large au tiers arriere. Un trait simple finit coupe a plat. */
    void dart(Vec3 tip, Vec3 tail, double wide, int rgb, double alpha) {
        Vec3 belly = tail.lerp(tip, 0.34);
        line(Sprite.SOFT, tip, belly, 0.004, wide, rgb, alpha);
        line(Sprite.SOFT, belly, tail, wide, 0.004, rgb, alpha);
    }

    void line(Sprite s, Vec3 a, Vec3 b, double wa, double wb, int rgb, double alpha) {
        Vec3 side = b.subtract(a).cross(this.eye.subtract(a.add(b).scale(0.5)));
        if (side.lengthSqr() < 1.0e-9) {
            return;
        }
        side = side.normalize();
        quad(of(s), a.subtract(side.scale(wa)), b.subtract(side.scale(wb)), b.add(side.scale(wb)), a.add(side.scale(wa)),
                s.u0, s.v0, s.u1, s.v1, rgb, alpha);
    }

    /** Un cristal a quatre pans, ses faces plus ou moins claires : il a du volume meme en pleine lumiere. */
    void crystal(Vec3 c, Vec3 axis, double length, double radius, double spin, int rgb, double alpha) {
        Vec3 dir = axis.normalize();
        Vec3[] b = basis(dir);
        Vec3 top = c.add(dir.scale(length * 0.62));
        Vec3 low = c.subtract(dir.scale(length * 0.38));
        Vec3 belt = c.add(dir.scale(length * 0.10));
        for (int i = 0; i < 4; i++) {
            Vec3 p = rim(belt, b, radius, spin + i * Mth.HALF_PI);
            Vec3 q = rim(belt, b, radius, spin + (i + 1) * Mth.HALF_PI);
            int light = i == 0 ? mix(rgb, 0xFFFFFF, 0.72F) : i == 1 ? mix(rgb, 0xFFFFFF, 0.30F) : i == 2 ? rgb : mix(rgb, 0x10102A, 0.35F);
            solid(p, q, top, light, alpha);
            solid(q, p, low, mix(light, 0x10102A, 0.18F), alpha);
        }
    }

    private void solid(Vec3 a, Vec3 b, Vec3 tip, int rgb, double alpha) {
        quad(this.solid, a, b, tip, tip, Sprite.SOLID.u0, Sprite.SOLID.v0, Sprite.SOLID.u1, Sprite.SOLID.v1, rgb, alpha);
    }

    /** Un mur de lumiere en cercle, aux couleurs du prisme (colour 7) ou d'une seule. */
    void curtain(Vec3 c, double radius, double height, double turn, int colour, double alpha) {
        int n = Math.max(14, Math.min(56, (int) (radius * 7)));
        for (int i = 0; i < n; i++) {
            double t0 = turn + Math.PI * 2 * i / n;
            double t1 = turn + Math.PI * 2 * (i + 1) / n;
            Vec3 a = c.add(Math.cos(t0) * radius, 0, Math.sin(t0) * radius);
            Vec3 b = c.add(Math.cos(t1) * radius, 0, Math.sin(t1) * radius);
            Sprite s = Sprite.CURTAIN;
            float step = (s.u1 - s.u0) / 4;
            float u = s.u0 + step * (i % 4);
            quad(this.lights, a, b, b.add(0, height, 0), a.add(0, height, 0), u, s.v0, u + step, s.v1, tint(colour, (float) i / n * 2), alpha);
        }
    }

    /** Un ruban en helice autour d'un axe. */
    void helix(Vec3 from, Vec3 axis, double radius0, double radius1, double turns, double phase, double width, int rgb,
               double alpha, int steps) {
        Vec3[] b = basis(axis);
        Vec3 last = null;
        for (int i = 0; i <= steps; i++) {
            double s = (double) i / steps;
            Vec3 p = rim(from.add(axis.scale(s)), b, Mth.lerp(s, radius0, radius1), phase + turns * Math.PI * 2 * s);
            if (last != null) {
                double w = width * Math.sin(Math.PI * Math.min(1, s * 0.92 + 0.08));
                line(last, p, w, w, rgb, alpha * Math.sin(Math.PI * (s * 0.9 + 0.05)));
            }
            last = p;
        }
    }

    // ------------------------------------------------------------ outillage

    static Vec3 rim(Vec3 c, Vec3[] basis, double radius, double angle) {
        double x = Math.cos(angle) * radius;
        double y = Math.sin(angle) * radius;
        return c.add(basis[0].scale(x)).add(basis[1].scale(y));
    }

    /** Deux axes perpendiculaires a cette direction ; le second monte autant que possible. */
    static Vec3[] basis(Vec3 normal) {
        Vec3 n = normal.lengthSqr() < 1.0e-9 ? UP : normal.normalize();
        Vec3 side = Math.abs(n.y) > 0.98 ? new Vec3(1, 0, 0) : UP.cross(n).normalize();
        return new Vec3[]{side, n.cross(side).normalize()};
    }

    /** La couleur d'un indice du prisme ; pour l'arc-en-ciel, celle de la position t. */
    static int tint(int colour, float t) {
        if (colour >= 0 && colour < WeaponFx.RAINBOW) {
            return WeaponFx.PRISM[colour];
        }
        float k = (t - Mth.floor(t)) * WeaponFx.PRISM.length;
        int i = (int) k % WeaponFx.PRISM.length;
        return mix(WeaponFx.PRISM[i], WeaponFx.PRISM[(i + 1) % WeaponFx.PRISM.length], k - (int) k);
    }

    static int mix(int a, int b, float t) {
        return GlowPixels.mix(a, b, t);
    }

    static double out(double t) {
        double u = 1 - Mth.clamp(t, 0, 1);
        return 1 - u * u * u;
    }

    /** Monte vite, tient, s'eteint : de zero a un puis zero. */
    static double hold(double t, double rise, double fall) {
        return Mth.clamp(Math.min(t / rise, (1 - t) / fall), 0, 1);
    }
}
