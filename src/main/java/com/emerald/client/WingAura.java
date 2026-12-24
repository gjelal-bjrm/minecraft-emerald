package com.emerald.client;

import com.emerald.specialization.WingSkin;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Arrays;

/**
 * LA MATIERE VIVANTE DES AILES (cahier §123), la planche de tools/wing_aura.py.
 *
 * Deux etages. A tous les niveaux, ce dont l'aile est faite s'en echappe un peu, accroche a ses vraies pointes :
 * des langues de feu, de la soie, des eclairs, du givre. A +20, UN EFFET PAR AILE, et aucun ne ressemble a un
 * autre (le joueur : « moches, parfois basiques, parfois on ne voit pas la difference [...] plus majestueux ») :
 *
 *   Braise      la queue et l'aigrette d'un phenix         Tempete      un orage tourne derriere le porteur
 *   Prismatique une couronne de cristaux et ses rayons     Emeraude     lianes, feuilles et fleurs qui s'ouvrent
 *   Rubis       un coeur qui bat et lance ses eclats       Obscures     un soleil noir et ses flammes d'ombre
 *   Aurore      des draperies de lumiere vers le ciel      Givre        un flocon geant et sa couronne de glace
 *   Pierres     sept gemmes en orbite                      Papillon     une nuee de papillons
 *   Souverain   une sphere armillaire et ses astres
 *
 * Trois tampons par joueur : l'aile gauche, la droite (dans leur repere), et le dos (celui du torse).
 */
final class WingAura {

    static final int SILK = 0, FIRE = 1, FLAME = 2, DOT = 3, STAR = 4, FLAKE = 5, MANDALA = 6, BAND = 7, SMOKE = 8,
            LEAF = 9, BUTTERFLY = 10, RAY = 11, BOLT = 12, ECLIPSE = 13, FLOWER = 14, FACET = 15;
    /** Les formes pleines : un cristal, une feuille, un papillon sont de la matiere, pas de la lumiere. */
    private static final int SOLID = 1 << LEAF | 1 << BUTTERFLY | 1 << FLOWER | 1 << FACET | 1 << BAND;
    /**
     * Les deux a la fois : une flamme qui n'etait que lumiere blanchissait devant un ciel de jour (les
     * shaders AJOUTENT ce qui luit). Son coeur est donc decoupe dans la matiere, et sa lueur passe par-dessus.
     */
    private static final int BOTH = 1 << FIRE | 1 << FLAME;
    /** position, u, v, couleur (en bits), opacite, nature : 0 lumiere, 1 matiere, 2 les deux. */
    private static final int STRIDE = 8;

    private float[] data = new float[4096];
    private int count;
    private float size;
    private float time;
    /** Le chemin d'un ruban, relu aussitot. */
    private static final float[][] PATH = new float[24][3];

    private static ResourceLocation sheet;

    static ResourceLocation sheet() {
        if (sheet == null) {
            sheet = WingPaints.register("aura", "wing_paint/aura");
        }
        return sheet;
    }

    static void clear() {
        sheet = null;
    }

    void begin(float size, float time) {
        this.count = 0;
        this.size = size;
        this.time = time;
    }

    // ------------------------------------------------------------------ les formes

    private void vertex(float x, float y, float z, int tile, float u, float v, int rgb, float a) {
        if (count + STRIDE > data.length) {
            data = Arrays.copyOf(data, data.length * 2);
        }
        data[count] = x;
        data[count + 1] = y;
        data[count + 2] = z;
        data[count + 3] = (tile % 4 + 0.012F + 0.976F * u) / 4;
        data[count + 4] = (tile / 4 + 0.012F + 0.976F * v) / 4;
        data[count + 5] = rgb;
        data[count + 6] = a;
        data[count + 7] = (SOLID >> tile & 1) + 2 * (BOTH >> tile & 1);
        count += STRIDE;
    }

    /** Une carte dans le plan de l'aile, tournee ; « tall » pour une forme qui n'est pas carree. */
    private void card(float x, float y, float z, float half, float rot, int tile, int rgb, float a) {
        card(x, y, z, Mth.cos(rot) * half, Mth.sin(rot) * half, 0, -Mth.sin(rot) * half, Mth.cos(rot) * half, 0, tile, rgb, a);
    }

    private void card(float x, float y, float z, float ux, float uy, float uz, float vx, float vy, float vz, int tile, int rgb, float a) {
        if (a < 0.01F) {
            return;
        }
        vertex(x - ux - vx, y - uy - vy, z - uz - vz, tile, 0, 0, rgb, a);
        vertex(x + ux - vx, y + uy - vy, z + uz - vz, tile, 1, 0, rgb, a);
        vertex(x + ux + vx, y + uy + vy, z + uz + vz, tile, 1, 1, rgb, a);
        vertex(x - ux + vx, y - uy + vy, z - uz + vz, tile, 0, 1, rgb, a);
    }

    /** Un ruban le long des n premiers points de PATH ; croise, il garde du corps vu de profil. */
    private void ribbon(int n, float w0, float w1, int tile, int from, int to, float a, boolean cross) {
        for (int turn = 0; turn < (cross ? 2 : 1); turn++) {
            for (int k = 0; k < n - 1; k++) {
                for (int c = 0; c < 4; c++) {
                    int i = k + (c == 1 || c == 2 ? 1 : 0);
                    float t = i / (n - 1.0F);
                    float w = Mth.lerp(t, w0, w1) * (c < 2 ? -1 : 1);
                    float[] p = PATH[i];
                    float[] q = PATH[Math.max(0, i - 1)];
                    float[] r = PATH[Math.min(n - 1, i + 1)];
                    float dx = r[0] - q[0], dy = r[1] - q[1], dz = r[2] - q[2];
                    float len = Math.max(1.0e-5F, Mth.sqrt(dx * dx + dy * dy));
                    float all = Math.max(1.0e-5F, Mth.sqrt(dx * dx + dy * dy + dz * dz));
                    float nx = turn == 0 ? -dy / len : -dx * dz / (len * all);
                    float ny = turn == 0 ? dx / len : -dy * dz / (len * all);
                    float nz = turn == 0 ? 0 : len / all;
                    vertex(p[0] + nx * w, p[1] + ny * w, p[2] + nz * w, tile, t, c < 2 ? 0 : 1, mix(from, to, t), a);
                }
            }
        }
    }

    /** Un fuseau qui part d'un point, ondule et derive : flamme, soie, plume de feu. */
    private void streamer(float x, float y, float z, float dx, float dy, float dz, float length, float width, float tail, float wave, float speed,
                          float phase, float rise, int tile, int from, int to, float a, boolean cross) {
        int n = 9;
        float len = Math.max(1.0e-5F, Mth.sqrt(dx * dx + dy * dy + dz * dz));
        dx /= len;
        dy /= len;
        dz /= len;
        for (int k = 0; k < n; k++) {
            float t = k / (n - 1.0F);
            float w = wave * length * t * (Mth.sin(time * speed - 5.5F * t + phase) + 0.4F * Mth.sin(time * speed * 1.7F - 9 * t + phase * 2));
            float v = wave * length * t * 0.8F * Mth.cos(time * speed * 0.8F - 4 * t + phase);
            PATH[k][0] = x + dx * length * t - dy * w;
            PATH[k][1] = y + dy * length * t + dx * w - rise * length * t * t;
            PATH[k][2] = z + dz * length * t + v;
        }
        ribbon(n, width, tail, tile, from, to, a, cross);
    }

    /** Un cristal, en vrai volume : quatre pans, deux pointes, chaque facette a son eclat. */
    private void gem(float x, float y, float z, float dx, float dy, float dz, float half, float rad, float spin, int rgb, float a) {
        float len = Math.max(1.0e-5F, Mth.sqrt(dx * dx + dy * dy + dz * dz));
        dx /= len;
        dy /= len;
        dz /= len;
        // deux axes en travers
        float ex = Math.abs(dz) < 0.9F ? -dy : 0, ey = Math.abs(dz) < 0.9F ? dx : -dz, ez = Math.abs(dz) < 0.9F ? 0 : dy;
        float el = Math.max(1.0e-5F, Mth.sqrt(ex * ex + ey * ey + ez * ez));
        ex /= el;
        ey /= el;
        ez /= el;
        float fx = dy * ez - dz * ey, fy = dz * ex - dx * ez, fz = dx * ey - dy * ex;
        for (int k = 0; k < 4; k++) {
            float a0 = spin + k * Mth.HALF_PI, a1 = a0 + Mth.HALF_PI, am = a0 + Mth.HALF_PI / 2;
            float c0 = Mth.cos(a0) * rad, s0 = Mth.sin(a0) * rad, c1 = Mth.cos(a1) * rad, s1 = Mth.sin(a1) * rad;
            float ny = ey * Mth.cos(am) + fy * Mth.sin(am);
            float nz = ez * Mth.cos(am) + fz * Mth.sin(am);
            for (int end = -1; end <= 1; end += 2) {
                float tip = half * (end > 0 ? 1 : 0.62F);
                float lit = Mth.clamp(0.66F - 0.34F * (ny * 0.8F + dy * end * 0.4F) + 0.24F * Math.abs(nz), 0.34F, 1.25F);
                int c = lit > 1 ? mix(rgb, 0xFFFFFF, (lit - 1) * 2.4F) : mix(0, rgb, lit);
                float bx = x - dx * half * 0.10F, by = y - dy * half * 0.10F, bz = z - dz * half * 0.10F;
                vertex(bx + ex * c0 + fx * s0, by + ey * c0 + fy * s0, bz + ez * c0 + fz * s0, FACET, 0, 1, c, a);
                vertex(bx + ex * c1 + fx * s1, by + ey * c1 + fy * s1, bz + ez * c1 + fz * s1, FACET, 1, 1, c, a);
                vertex(x + dx * tip * end, y + dy * tip * end, z + dz * tip * end, FACET, 0.55F, 0, c, a);
                vertex(x + dx * tip * end, y + dy * tip * end, z + dz * tip * end, FACET, 0.45F, 0, c, a);
            }
        }
    }

    /** Un eclair : une ligne brisee, nouvelle toutes les trois tiques, et une fourche. */
    private void bolt(float x0, float y0, float z0, float x1, float y1, float z1, float width, int seed, float a) {
        int n = 9;
        int s = seed * 31 + (int) (time / 3);
        float len = Mth.sqrt(Mth.square(x1 - x0) + Mth.square(y1 - y0) + Mth.square(z1 - z0));
        for (int k = 0; k < n; k++) {
            float t = k / (n - 1.0F);
            float w = len * 0.13F * Mth.sin(Mth.PI * Math.min(1, t * 1.4F + 0.05F)) * (k == 0 || k == n - 1 ? 0 : 1);
            PATH[k][0] = Mth.lerp(t, x0, x1) + w * (rnd(s, k) * 2 - 1);
            PATH[k][1] = Mth.lerp(t, y0, y1) + w * (rnd(s, k + 50) * 2 - 1);
            PATH[k][2] = Mth.lerp(t, z0, z1) + w * (rnd(s, k + 90) * 2 - 1);
        }
        float fx = PATH[4][0], fy = PATH[4][1], fz = PATH[4][2];
        ribbon(n, width, width * 0.4F, BOLT, 0xFFFFFF, 0xBFE0FF, a, true);
        for (int k = 0; k < 4; k++) {
            PATH[k][0] = fx + (x1 - x0) * 0.10F * k + len * 0.07F * k * (rnd(s, k + 120) * 2 - 1);
            PATH[k][1] = fy + (y1 - y0) * 0.10F * k + len * 0.07F * k * (rnd(s, k + 140) * 2 - 1);
            PATH[k][2] = fz + len * 0.04F * k * (rnd(s, k + 160) * 2 - 1);
        }
        ribbon(4, width * 0.6F, width * 0.15F, BOLT, 0xFFFFFF, 0x8FC4FF, a * 0.8F, false);
    }

    /** Un anneau dans l'espace, porte par deux axes ; la bande est de champ, ou a plat. */
    private void ring(float cx, float cy, float cz, float[] u, float[] v, float radius, float width, int repeats, float spin, int rgb, float a) {
        int n = 40;
        float wx = u[1] * v[2] - u[2] * v[1], wy = u[2] * v[0] - u[0] * v[2], wz = u[0] * v[1] - u[1] * v[0];
        for (int flat = 0; flat < 2; flat++) {
            for (int k = 0; k < n; k++) {
                for (int c = 0; c < 4; c++) {
                    float t = spin + (k + (c == 1 || c == 2 ? 1 : 0)) * Mth.TWO_PI / n;
                    float co = Mth.cos(t), si = Mth.sin(t);
                    float side = (c < 2 ? -1 : 1) * width;
                    float r = radius + (flat == 1 ? side : 0);
                    float o = flat == 1 ? 0 : side * 0.6F;
                    int per = n / repeats;
                    float uu = (k % per + (c == 1 || c == 2 ? 1 : 0)) / (float) per;
                    vertex(cx + (u[0] * co + v[0] * si) * r + wx * o, cy + (u[1] * co + v[1] * si) * r + wy * o,
                            cz + (u[2] * co + v[2] * si) * r + wz * o, BAND, uu, c < 2 ? 0 : 1, rgb, a);
                }
            }
        }
    }

    // ------------------------------------------------------------------ les ailes

    /** Ce qui s'echappe d'une aile ; les ancres sont les plumes telles qu'elles viennent d'etre posees. */
    void wing(WingSkin skin, WingPieces.Mesh m, int side, boolean max) {
        int n = m.anchors;
        float s = size;
        for (int k = 0; k < n; k++) {
            float[] q = m.anchor[k];
            float bx = q[0], by = q[1], bz = q[2], tx = q[3], ty = q[4], tz = q[5];
            float dx = tx - bx, dy = ty - by, dz = tz - bz;
            float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            float ph = k * 2.399963F;
            float own = rnd(k, 7);
            switch (skin) {
                case BRAISE -> {
                    // des flammes naissent sur chaque plume, montent et meurent ; aucune ne s'etire
                    for (int j = 0; j < (max ? 7 : 4); j++) {
                        float at = 0.30F + 0.70F * rnd(j, k);
                        lick(bx + dx * at, by + dy * at, bz + dz * at + 0.02F * s * (j % 2 * 2 - 1), 0.6F * dx / len + 0.3F * (rnd(j, k + 9) - 0.5F), Math.min(dy / len, 0) - 0.55F, dz / len,
                                rnd(j, k + 3), (max ? 0.115F : 0.075F) * s * (0.7F + 0.6F * rnd(j, k + 6)), FIRE, 0xFFFFFF, 0xFFFFFF, 0.92F);
                    }
                    if (max) {
                        ember(tx, ty, tz, ph, 0xFFB347);
                    }
                }
                case PRISMATIQUES -> {
                    for (int j = 0; j < (max ? 3 : 1); j++) {
                        float at = 0.25F + 0.7F * rnd(j, k);
                        glint(bx + dx * at, by + dy * at, bz + dz * at + 0.04F * s, ph + j, (max ? 0.085F : 0.055F) * s, max ? hue(rnd(j, k + 4), 0.25F) : 0xFFFFFF);
                    }
                }
                case RUBIS -> {
                    float beat = beat(time - 3.0F * q[6] * 3);
                    glint(bx + dx * 0.72F, by + dy * 0.72F, bz + dz * 0.72F + 0.035F * s, ph, 0.05F * s, 0xFFC0D8);
                    card(bx + dx * 0.6F, by + dy * 0.6F, bz + dz * 0.6F + 0.04F * s, 0.09F * s, 0, DOT, 0xFF2A5A, 0.35F * beat);
                    if (max) {
                        // a chaque battement, l'aile pousse des pointes de rubis
                        float grow = 0.45F + 0.55F * beat;
                        gem(tx, ty, tz, dx, dy, dz, 0.10F * s * grow, 0.016F * s, ph, 0xFF2450, 0.95F);
                        gem(tx - dx * 0.16F, ty - dy * 0.16F, tz + 0.02F * s, dx - dy * 0.5F, dy + dx * 0.5F, dz + 0.3F * len, 0.06F * s * grow, 0.011F * s, ph, 0xFF4A86, 0.95F);
                    }
                }
                case AURORE -> {
                    int c = aurora(own + time * 0.0015F);
                    card(bx + dx * 0.7F, by + dy * 0.7F, bz + dz * 0.7F + 0.05F * s, 0.16F * s, 0, DOT, c, 0.16F + 0.10F * Mth.sin(time * 0.05F + ph));
                    glint(tx + 0.10F * s * (own - 0.5F), ty - 0.12F * s * own, tz + 0.03F * s, ph, 0.05F * s, 0xDFFFF4);
                    if (max) {
                        // la draperie : elle monte de l'aile vers le ciel, large et lente
                        float w = (0.15F + 0.06F * own) * s;
                        streamer(bx + dx * 0.55F, by + dy * 0.55F, bz + dz * 0.55F - 0.06F * s, dx * 0.10F, -len, 0, (0.42F + 0.22F * own) * s, w, w * 1.25F,
                                0.030F, 0.040F, ph, 0, RAY, aurora(own + 0.15F + time * 0.001F), aurora(own + 0.6F), 0.42F + 0.16F * Mth.sin(time * 0.045F + ph), false);
                    }
                }
                case PIERRES_PRECIEUSES -> {
                    glint(bx + dx * 0.55F, by + dy * 0.55F, bz + dz * 0.55F + 0.035F * s, ph, 0.065F * s, 0xFFFBE8);
                    if (max) {
                        // chaque pierre s'allume a son tour, dans sa couleur
                        float on = Mth.square(Math.max(0, Mth.sin(time * 0.045F - k * 0.45F)));
                        card(bx + dx * 0.6F, by + dy * 0.6F, bz + dz * 0.6F + 0.045F * s, 0.13F * s, 0, DOT, hue(k / (float) n, 0.45F), 0.75F * on);
                        card(bx + dx * 0.6F, by + dy * 0.6F, bz + dz * 0.6F + 0.055F * s, 0.10F * s * (0.6F + 0.4F * on), 0.5F * on, STAR, 0xFFFFFF, on);
                    }
                }
                case TEMPETE -> {
                    int slot = (int) (time / 7) + k * 5;
                    if (rnd(slot, k) < (max ? 0.50F : 0.22F)) {
                        float[] q2 = m.anchor[(k + 1 + (int) (rnd(slot, 3) * 3)) % n];
                        bolt(tx, ty, tz, q2[3], q2[4], q2[5], 0.022F * s, slot, 0.95F);
                    }
                    if (max && rnd(slot, 9) < 0.34F) {
                        bolt(tx, ty, tz, tx + dx * 0.7F + 0.2F * s * (rnd(slot, 1) - 0.5F), ty + dy * 0.7F + 0.2F * s * (rnd(slot, 2) - 0.5F), tz + 0.2F * s * (rnd(slot, 4) - 0.5F),
                                0.026F * s, slot + 9, 1);
                        card(tx, ty, tz + 0.02F * s, 0.13F * s, 0, DOT, 0x9CD0FF, 0.7F);
                    }
                }
                case EMERAUDE -> {
                    float fx = 0.05F * s * Mth.sin(time * 0.031F + ph), fy = 0.05F * s * Mth.cos(time * 0.043F + ph * 2);
                    card(tx + fx, ty + fy, tz + 0.06F * s * Mth.sin(time * 0.037F + ph), 0.035F * s, 0, DOT, 0xD8FF6A, 0.4F + 0.6F * Mth.square(Mth.sin(time * 0.05F + ph)));
                    if (max) {
                        bough(bx, by, bz, dx, dy, dz, ph);
                    }
                }
                case OBSCURES -> {
                    // des flammes d'ombre naissent des griffes et du bord de la toile
                    for (int j = 0; j < (max ? 8 : 4); j++) {
                        float at = 0.1F + 0.95F * rnd(j, k);
                        boolean violet = j % 3 == 0;
                        lick(bx + dx * at, by + dy * at, bz + dz * at + 0.02F * s * (j % 2 * 2 - 1), dx / len * 0.5F + 0.4F * (rnd(j, k + 9) - 0.5F), dy / len * 0.4F - 0.9F, 0.1F,
                                rnd(j, k + 3), (max ? 0.095F : 0.075F) * s * (0.7F + 0.6F * rnd(j, k + 6)), FLAME, violet ? 0xB848FF : 0xFF2A44, violet ? 0x6A14B0 : 0xA00A26, 0.85F);
                    }
                }
                case GIVRE -> {
                    for (int j = 0; j < (max ? 3 : 1); j++) {
                        float t = (time * 0.007F + rnd(j, k) * 3) % 1;
                        card(tx + 0.07F * s * Mth.sin(time * 0.03F + ph + j * 2), ty + (t - 0.1F) * 0.55F * s, tz + 0.08F * s * Mth.cos(time * 0.025F + ph + j),
                                (max ? 0.036F : 0.028F) * s, time * 0.02F + ph, FLAKE, 0xEAF8FF, Mth.sin(Mth.PI * t));
                    }
                    glint(bx + dx * 0.8F, by + dy * 0.8F, bz + dz * 0.8F + 0.03F * s, ph, 0.045F * s, 0xE4F6FF);
                    if (max) {
                        // des glacons pendent des plumes
                        float hang = (0.045F + 0.04F * own) * s;
                        gem(tx - dx * 0.20F, ty - dy * 0.20F + hang * 0.6F, tz, 0.08F * Mth.sin(time * 0.04F + ph), 1, 0.05F, hang, 0.013F * s, ph, 0x9FDCFF, 0.92F);
                    }
                }
                case PAPILLON -> {
                    for (int j = 0; j < (max ? 9 : 4); j++) {
                        float t = (time * 0.010F + rnd(j, k)) % 1;
                        float at = 0.45F + 0.55F * rnd(j, k + 20);
                        card(bx + dx * at + 0.10F * s * t * (rnd(j, 3) - 0.5F), by + dy * at + 0.30F * s * t, bz + dz * at - 0.12F * s * t, 0.024F * s,
                                time * 0.05F + j, STAR, hue(rnd(j, k + 5) * 0.5F + 0.45F, 0.35F), Mth.sin(Mth.PI * t));
                    }
                }
                case SOUVERAIN_ASTRAL -> {
                    glint(tx, ty, tz + 0.02F * s, ph, 0.06F * s, 0xFFE9B0);
                    if (max) {
                        // des astres se levent dans la plume et glissent jusqu'a la pointe
                        for (int j = 0; j < 2; j++) {
                            float t = (time * 0.006F + rnd(j, k)) % 1;
                            float e = t * t * (3 - 2 * t);
                            card(bx + dx * e, by + dy * e, bz + dz * e + 0.05F * s, (0.030F + 0.035F * rnd(j, k + 2)) * s, 0.3F * t, STAR, j == 0 ? 0xFFF4D0 : 0xFFD070, Mth.sin(Mth.PI * t));
                        }
                    }
                }
            }
        }
        if (max) {
            crown(skin, m);
        }
    }

    // ------------------------------------------------------------------ l'aile, a +20

    /** Les plumes rangees d'un bord a l'autre de l'aile, par l'angle de leur pointe : le tour de l'aile. */
    private final int[] edge = new int[96];

    private int edge(WingPieces.Mesh m) {
        int n = Math.min(edge.length, m.anchors);
        for (int k = 0; k < n; k++) {
            int j = k;
            double a = Math.atan2(m.anchor[k][4], Math.abs(m.anchor[k][3]));
            while (j > 0 && Math.atan2(m.anchor[edge[j - 1]][4], Math.abs(m.anchor[edge[j - 1]][3])) > a) {
                edge[j] = edge[j - 1];
                j--;
            }
            edge[j] = k;
        }
        return n;
    }

    /** Un point du tour de l'aile, de 0 (le haut) a 1 (le bas), pousse au-dela des pointes ; range dans AT. */
    private void around(WingPieces.Mesh m, int n, float t, float out) {
        float f = Mth.clamp(t, 0, 0.9999F) * (n - 1);
        int i = (int) f;
        f -= i;
        f = f * f * (3 - 2 * f);
        float[] p = m.anchor[edge[i]], q = m.anchor[edge[Math.min(n - 1, i + 1)]];
        for (int c = 0; c < 3; c++) {
            AT[c] = Mth.lerp(f, p[3 + c], q[3 + c]) * (c < 2 ? 1 + out : 1);
        }
    }

    private static final float[] AT = new float[3];

    /**
     * CE QUE +20 AJOUTE, SUR L'AILE ET NULLE PART AILLEURS. Le joueur : « le +20 devrait etre en lien avec les ailes et pas
     * avec des choses au-dessus de la tete ». Chaque apparence a donc son evenement, qui parcourt ses plumes, les suit quand
     * elles battent, et reste a leur echelle.
     */
    private void crown(WingSkin skin, WingPieces.Mesh m) {
        int n = edge(m);
        float s = size;
        for (int i = 0; i < n; i++) {
            float[] q = m.anchor[edge[i]];
            float rank = i / Math.max(1.0F, n - 1.0F);
            float bx = q[0], by = q[1], bz = q[2], tx = q[3], ty = q[4], tz = q[5];
            float dx = tx - bx, dy = ty - by, dz = tz - bz;
            float len = Math.max(1.0e-4F, Mth.sqrt(dx * dx + dy * dy + dz * dz));
            float ux = dx / len, uy = dy / len;
            switch (skin) {
                case BRAISE -> {
                    // LA RENAISSANCE : un front de feu descend l'aile ; la plume qu'il touche s'embrase, lache une plume ardente
                    // qui s'envole et se consume, et une autre flamme la remplace
                    float t = frac(time * 0.0085F - rank * 0.75F);
                    float blaze = t < 0.30F ? Mth.sin(Mth.PI * t / 0.30F) : 0;
                    card(bx + dx * 0.62F, by + dy * 0.62F, bz + dz * 0.62F + 0.04F * s, 0.15F * s * blaze, 0, DOT, 0xFF8A20, 0.75F * blaze);
                    if (blaze > 0) {
                        for (int j = 0; j < 3; j++) {
                            float at = 0.45F + 0.25F * j;
                            lick(bx + dx * at, by + dy * at, bz + dz * at + 0.03F * s, ux * 0.6F, Math.min(uy, 0) - 0.5F, 0.05F, 0.3F * j + rank, 0.16F * s * blaze, FIRE, 0xFFFFFF, 0xFFFFFF, 1);
                        }
                    }
                    float fly = (t - 0.12F) / 0.60F;
                    if (fly > 0 && fly < 1) {
                        float g = 0.17F * s * fly;
                        plume(tx + ux * g + 0.05F * s * Mth.sin(time * 0.09F + i), ty + uy * g * 0.4F - 0.10F * s * fly, tz + 0.10F * s * fly,
                                (float) Math.atan2(uy, ux) + 0.7F * Mth.sin(time * 0.07F + i * 2), 0.075F * s * (1 - 0.6F * fly), 0xFFFFFF, Math.min(1, 3 * (1 - fly)));
                    }
                }
                case PRISMATIQUES -> {
                    // LA REFRACTION : une lumiere blanche remonte chaque cristal, et en sort par la pointe en couleurs
                    float t = frac(time * 0.011F - rank * 0.6F);
                    if (t < 0.45F) {
                        float e = t / 0.45F;
                        card(bx + dx * e, by + dy * e, bz + dz * e + 0.04F * s, 0.07F * s, 0.8F, STAR, 0xFFFFFF, 1);
                    }
                    float open = t < 0.36F ? 0 : Mth.sin(Mth.PI * (t - 0.36F) / 0.64F);
                    if (open > 0.02F) {
                        float dir = (float) Math.atan2(uy, ux);
                        for (int j = 0; j < 5; j++) {
                            float a = dir + (j - 2) * 0.15F * open;
                            float l = (0.10F + 0.16F * open) * s;
                            PATH[0][0] = tx;
                            PATH[0][1] = ty;
                            PATH[1][0] = tx + Mth.cos(a) * l;
                            PATH[1][1] = ty + Mth.sin(a) * l;
                            PATH[0][2] = PATH[1][2] = tz + 0.01F * s;
                            ribbon(2, 0.004F * s, 0.020F * s, RAY, hue(j / 5.0F, 0.75F), hue(j / 5.0F, 0.9F), 0.9F * open, false);
                        }
                    }
                    float hover = 0.05F + 0.03F * Mth.sin(time * 0.05F + i * 1.7F);
                    gem(tx + ux * hover * s, ty + uy * hover * s, tz, ux, uy, 0.1F, 0.035F * s, 0.010F * s, time * 0.03F + i, hue(rank, 0.30F), 1);
                }
                case RUBIS -> {
                    // LE SANG DE RUBIS : a chaque battement, une goutte de lumiere part de l'epaule, gonfle la plume et chasse des eclats
                    // de sa pointe ; entre deux battements, ils reviennent s'y sertir
                    float t = frac(time / 34 - 0.12F);
                    float e = Math.min(1, t * 2.2F);
                    card(bx + dx * e, by + dy * e, bz + dz * e + 0.05F * s, (0.11F - 0.05F * e) * s, 0, DOT, 0xFF3060, 0.95F * (1 - Math.max(0, t * 2.2F - 1) / 1.2F));
                    float out = t < 0.40F ? 0 : Mth.sin(Mth.PI * (t - 0.40F) / 0.60F);
                    for (int j = -1; j <= 1; j++) {
                        float a = (float) Math.atan2(uy, ux) + 0.42F * j;
                        float r = (0.025F + 0.13F * out * (j == 0 ? 1.25F : 1)) * s;
                        gem(tx + Mth.cos(a) * r, ty + Mth.sin(a) * r, tz + 0.02F * s * j, Mth.cos(a), Mth.sin(a), 0.1F, 0.042F * s, 0.011F * s, i + j + out * 3, j == 0 ? 0xFF2450 : 0xFF6A98, 1);
                    }
                }
                case PIERRES_PRECIEUSES -> {
                    // chaque pierre leve d'elle-meme une petite soeur taillee, qui tourne sur sa pointe et s'y repose
                    float up = 0.5F + 0.5F * Mth.sin(time * 0.040F - i * 0.7F);
                    float r = (0.03F + 0.05F * up) * s;
                    int c = hue(rank, 0.80F);
                    gem(tx + ux * r, ty + uy * r, tz + 0.01F * s, ux, uy, 0.05F, 0.034F * s, 0.019F * s, time * 0.06F + i, c, 1);
                    card(tx + ux * r, ty + uy * r, tz, 0.06F * s, 0, DOT, c, 0.45F * up);
                }
                case EMERAUDE -> {
                    // LE PRINTEMPS : une vague de floraison descend l'aile ; derriere elle, les petales tombent
                    float t = frac(time * 0.006F - rank * 0.8F);
                    float bloom = t < 0.5F ? Mth.sin(Mth.PI * t / 0.5F) : 0;
                    for (int j = 0; j < 2; j++) {
                        float at = 0.50F + 0.30F * j;
                        card(bx + dx * at, by + dy * at, bz + dz * at + 0.06F * s, 0.050F * s * bloom, 0.8F * bloom + j, FLOWER, 0xFFFFFF, bloom > 0.05F ? 1 : 0);
                    }
                    float fall = (t - 0.30F) / 0.70F;
                    if (fall > 0) {
                        leaf(tx + 0.07F * s * Mth.sin(time * 0.05F + i), ty + 0.26F * s * fall, tz + 0.08F * s * fall, time * 0.06F + i, 0.024F * s, time * 0.08F, 0xFFFFFF);
                    }
                }
                case OBSCURES -> {
                    // LES GRIFFES QUI BOIVENT LA LUMIERE : la clarte tombe en spirale vers chaque griffe, qui rougeoie, et le sang de
                    // l'aile bat le long de l'os
                    float r = (0.085F + 0.02F * Mth.sin(time * 0.09F + i)) * s;
                    card(tx, ty, tz + 0.03F * s, r, 0, DOT, 0xE01050, 0.75F);
                    float t0 = frac(time * 0.012F - 0.15F * i);
                    card(tx - dx * t0, ty - dy * t0, tz - dz * t0 + 0.04F * s, 0.075F * s * Mth.sin(Mth.PI * t0), 0, DOT, 0xC030FF, 0.95F);
                    for (int j = 0; j < 5; j++) {
                        float t = frac(time * 0.014F + rnd(j, i));
                        float a = j * 2.4F + i + 2.5F * t;
                        float d = 0.22F * s * (1 - t);
                        streamer(tx + Mth.cos(a) * d, ty + Mth.sin(a) * d, tz + 0.03F * s, -Mth.cos(a) - 0.6F * Mth.sin(a), -Mth.sin(a) + 0.6F * Mth.cos(a), 0, 0.045F * s, 0.005F * s, 0.001F * s,
                                0, 0, 0, 0, RAY, 0xFFC0D0, 0xC01060, Math.min(1, 4 * t), false);
                    }
                }
                case GIVRE -> {
                    // LE GEL QUI GAGNE : une fleur de givre pousse sur chaque plume, puis se brise et neige
                    float t = frac(time * 0.0075F - rank * 0.7F);
                    float grow = t < 0.62F ? 1 - (float) Math.pow(1 - t / 0.62F, 3) : 0;
                    float x = bx + dx * 0.72F, y = by + dy * 0.72F, z = bz + dz * 0.72F + 0.06F * s;
                    card(x, y, z, 0.115F * s * grow, 0.5F + 0.4F * grow + i, MANDALA, 0xF4FCFF, grow > 0 ? 0.95F : 0);
                    if (t >= 0.62F) {
                        float f = (t - 0.62F) / 0.38F;
                        for (int j = 0; j < 7; j++) {
                            float a = j * Mth.TWO_PI / 7 + i;
                            float d = (0.05F + 0.13F * f) * s;
                            gem(x + Mth.cos(a) * d, y + Mth.sin(a) * d + 0.14F * s * f * f, z + 0.05F * s * f, Mth.cos(a), Mth.sin(a) + f, 0.2F, 0.026F * s * (1 - f), 0.007F * s * (1 - f), a, 0xBFEAFF, 1);
                        }
                    }
                }
                default -> {
                }
            }
        }
        switch (skin) {
            case PIERRES_PRECIEUSES -> {
                // une lumiere fait le tour de l'aile et change de couleur a chaque pierre
                float t = frac(time * 0.010F);
                for (int j = 0; j < 12; j++) {
                    float u = t - j * 0.012F;
                    if (u > 0) {
                        around(m, n, u, 0.01F);
                        card(AT[0], AT[1], AT[2] + 0.04F * s, 0.085F * s * (1 - j / 13.0F), 0.3F * j, STAR, hue(u, 0.5F), 1 - j / 12.0F);
                    }
                }
            }
            case TEMPETE -> {
                // L'ORAGE DANS L'AILE : des nuees roulent sous les plumes, s'eclairent du dedans, et la foudre court d'un bord a l'autre
                for (int k = 0; k < 14; k++) {
                    float u = frac(k / 14.0F + time * 0.0016F);
                    around(m, n, u, 0);
                    float in = 0.45F + 0.40F * rnd(k, 5);
                    float flash = rnd((int) (time / 4), k) > 0.90F ? 1 : 0;
                    card(AT[0] * in, AT[1] * in, AT[2] * in - 0.07F * s, (0.15F + 0.04F * Mth.sin(k * 2.4F + time * 0.03F)) * s, k + time * 0.01F, SMOKE, flash > 0 ? 0xE8F4FF : 0x46608E,
                            (0.55F + 0.45F * flash) * Mth.sin(Mth.PI * u));
                }
                float run = frac(time * 0.030F);
                around(m, n, run, 0);
                float x = AT[0], y = AT[1], z = AT[2];
                around(m, n, Math.min(1, run + 0.30F), 0);
                bolt(x, y, z + 0.05F * s, AT[0], AT[1], AT[2] + 0.05F * s, 0.030F * s, (int) (time / 3), 1);
                card(x, y, z + 0.05F * s, 0.10F * s, 0, DOT, 0xAED8FF, 0.9F);
            }
            case AURORE -> {
                // LA NAPPE : trois voiles suspendus au bord de l'aile ondulent comme l'aurore, du vert au violet
                for (int veil = 0; veil < 3; veil++) {
                    int cells = 18;
                    for (int k = 0; k < cells; k++) {
                        for (int c = 0; c < 4; c++) {
                            float u = (k + (c == 1 || c == 2 ? 1 : 0)) / (float) cells;
                            around(m, n, 0.62F * u, 0);
                            float wave = Mth.sin(u * 9 - time * 0.05F + veil * 2.1F);
                            float top = c < 2 ? 0 : 1;
                            float high = (0.20F + 0.06F * Mth.sin(u * 14 + time * 0.03F + veil)) * s * Mth.sin(Mth.PI * u);
                            vertex(AT[0] * (0.92F - 0.10F * veil), AT[1] * (0.92F - 0.10F * veil) - high * top, AT[2] + (0.05F * wave - 0.05F * veil) * s * (0.4F + 0.6F * top), RAY,
                                    top, 0.5F + 0.4F * (c == 1 || c == 2 ? 1 : -1) * 0.2F, aurora(0.35F * u + 0.22F * veil + top * 0.25F + time * 0.0012F), 0.60F);
                        }
                    }
                }
            }
            case PAPILLON -> {
                // LA NUEE : des papillons se detachent des ecailles du bord, tournent autour de l'aile et s'y reposent
                for (int k = 0; k < 8; k++) {
                    float t = frac(time * (0.0045F + 0.002F * rnd(k, 1)) + rnd(k, 2));
                    float away = Mth.square(Mth.sin(Mth.PI * t));
                    float u = frac(rnd(k, 3) + 0.35F * t);
                    around(m, n, u, 0.02F + 0.22F * away);
                    float x = AT[0], y = AT[1] + 0.03F * s * Mth.sin(time * 0.11F + k) * away, z = AT[2] + (0.05F + 0.16F * away * Mth.sin(k * 1.9F + t * 6)) * s;
                    around(m, n, Math.min(1, u + 0.02F), 0.02F + 0.22F * away);
                    float fx = AT[0] - x, fy = AT[1] - y;
                    float l = Math.max(1.0e-4F, Mth.sqrt(fx * fx + fy * fy));
                    butterfly(x, y, z, fx / l, fy / l, (0.030F + 0.016F * rnd(k, 4)) * s, away, k);
                }
            }
            case SOUVERAIN_ASTRAL -> {
                // LE CIEL PORTE PAR L'AILE : des astres et leur anneau suivent le bord des plumes, une comete le parcourt
                for (int k = 0; k < 3; k++) {
                    float u = frac(k / 3.0F + time * 0.0014F);
                    float in = Mth.sin(Mth.PI * u);
                    around(m, n, u, 0.09F);
                    int c = k == 0 ? 0xFFC860 : k == 1 ? 0x7FC4FF : 0xCF92FF;
                    float r = (0.018F + 0.004F * k) * s * (0.4F + 0.6F * in);
                    gem(AT[0], AT[1], AT[2], 0, 1, 0, r, r * 0.9F, time * 0.05F, c, 1);
                    card(AT[0], AT[1], AT[2] - 0.01F, r * 3.2F, 0, DOT, c, 0.55F * in);
                    float a = 0.5F + k;
                    ring(AT[0], AT[1], AT[2], new float[]{Mth.cos(a), Mth.sin(a), 0}, new float[]{-Mth.sin(a) * 0.35F, Mth.cos(a) * 0.35F, 0.93F}, r * 1.7F, r * 0.13F, 8, time * 0.03F, 0xFFFFFF, 1);
                }
                float t = frac(time * 0.007F);
                for (int j = 0; j < 16; j++) {
                    float u = t * 1.3F - j * 0.014F;
                    if (u > 0 && u < 1) {
                        around(m, n, u, -0.06F);
                        card(AT[0], AT[1], AT[2] + 0.05F * s, (j == 0 ? 0.10F : 0.055F * (1 - j / 17.0F)) * s, 0.4F * j, STAR, j < 3 ? 0xFFFFFF : 0xFFCF70, 1 - j / 16.0F);
                    }
                }
            }
            default -> {
            }
        }
    }

    private static float frac(float v) {
        return v - Mth.floor(v);
    }

    /** Une plume qui s'en va : elle garde la forme de la flamme, couchee dans son vol. */
    private void plume(float x, float y, float z, float angle, float half, int rgb, float a) {
        float c = Mth.cos(angle) * half, d = Mth.sin(angle) * half;
        card(x, y, z, c, d, 0, -d * 0.34F, c * 0.34F, half * 0.15F, FIRE, rgb, a);
    }

    /** Un papillon : la peinture d'une aile de chaque cote du corps ; pose, il replie lentement. */
    private void butterfly(float x, float y, float z, float fx, float fy, float half, float away, int k) {
        float flap = Mth.lerp(away, 0.55F + 0.45F * Mth.sin(time * 0.06F + k), 0.25F + 1.0F * Mth.square(Mth.sin(time * 0.33F + k * 1.3F)));
        for (int s = -1; s <= 1; s += 2) {
            float ox = -fy * s * Mth.cos(flap), oy = fx * s * Mth.cos(flap), oz = Mth.sin(flap);
            card(x + (ox * 0.62F + fx * 0.4F) * half, y + (oy * 0.62F + fy * 0.4F) * half, z + oz * 0.62F * half, ox * half, oy * half, oz * half, -fx * half, -fy * half, 0,
                    BUTTERFLY, mix(0xFFFFFF, hue(k * 0.13F, 0.6F), 0.35F), 1);
        }
        card(x, y, z, half * 1.5F, 0, DOT, hue(k * 0.13F, 0.6F), 0.35F * away);
    }

    // ------------------------------------------------------------------ les details

    /** Un eclat qui s'allume un instant, puis attend. */
    private void glint(float x, float y, float z, float phase, float half, int rgb) {
        float t = (time * 0.017F + phase * 0.37F) % 1;
        float k = t < 0.45F ? Mth.square(Mth.sin(Mth.PI * t / 0.45F)) : 0;
        card(x, y, z, half * (0.5F + 0.5F * k), 0.4F * t, STAR, rgb, k);
    }

    private void ember(float x, float y, float z, float phase, int rgb) {
        for (int j = 0; j < 2; j++) {
            float t = (time * 0.018F + rnd((int) (phase * 10), j)) % 1;
            card(x + 0.10F * size * t * Mth.sin(time * 0.05F + phase + j * 3), y - 0.35F * size * t, z + 0.08F * size * t, 0.020F * size * (1 - 0.5F * t), 0, DOT, rgb, 1 - t);
        }
    }

    /** Un rameau sur une plume : ses feuilles frissonnent, sa fleur s'ouvre et se referme lentement. */
    private void bough(float x, float y, float z, float dx, float dy, float dz, float phase) {
        float dir = (float) Math.atan2(dy, dx);
        for (int i = 0; i < 6; i++) {
            float t = 0.42F + 0.10F * i;
            int s = i % 2 == 0 ? 1 : -1;
            leaf(x + dx * t, y + dy * t, z + dz * t + 0.04F * size, dir + s * (0.75F + 0.10F * Mth.sin(time * 0.06F + i + phase)), (0.040F - 0.003F * i) * size, 0.35F * Mth.sin(time * 0.05F + i), 0xFFFFFF);
        }
        float bloom = 0.5F + 0.5F * Mth.sin(time * 0.025F + phase);
        card(x + dx * 0.96F, y + dy * 0.96F, z + dz * 0.96F + 0.05F * size, (0.026F + 0.024F * bloom) * size, 0.6F * bloom + phase, FLOWER, 0xFFFFFF, 1);
        card(x + dx * 0.96F, y + dy * 0.96F, z + dz * 0.96F + 0.06F * size, 0.07F * size, 0, DOT, 0xDFFF8A, 0.45F * bloom);
    }

    /** Une flamme : elle nait petite, monte en grossissant, puis s'amincit et s'eteint. Jamais de fil. */
    private void lick(float x, float y, float z, float dx, float dy, float dz, float phase, float length, int tile, int from, int to, float a) {
        float t = (time * 0.034F * (0.8F + 0.4F * phase) + phase * 7) % 1;
        float grow = Mth.sin(Mth.PI * (float) Math.pow(t, 0.7));
        float len = Math.max(1.0e-5F, Mth.sqrt(dx * dx + dy * dy + dz * dz));
        dx /= len;
        dy /= len;
        dz /= len;
        float l = length * (0.45F + 0.75F * grow);
        float rise = length * 0.75F * t;
        float lean = 0.16F * Mth.sin(time * 0.10F + phase * 40);
        for (int k = 0; k < 5; k++) {
            float u = k / 4.0F;
            PATH[k][0] = x + dx * (rise + l * u) - dy * lean * l * u * u;
            PATH[k][1] = y + dy * (rise + l * u) + dx * lean * l * u * u;
            PATH[k][2] = z + dz * (rise + l * u);
        }
        float w = length * 0.40F * (0.35F + 0.65F * grow) * (1 - 0.45F * t);
        ribbon(5, w, w, tile, from, to, a * Math.min(1, 4 * t) * Math.min(1, 2.6F * (1 - t)), true);
    }

    /** Une feuille, attachee par sa queue ; « twist » la fait tourner sur sa nervure. */
    private void leaf(float x, float y, float z, float angle, float half, float twist, int rgb) {
        float ux = Mth.cos(angle), uy = Mth.sin(angle);
        float c = Mth.cos(twist), s = Mth.sin(twist);
        card(x + ux * half, y + uy * half, z + 0.02F, ux * half, uy * half, 0, -uy * half * c, ux * half * c, half * s, LEAF, rgb, 1);
    }

    /** Un coeur qui bat : deux coups rapproches, puis un repos. */
    static float beat(float time) {
        float t = ((time / 34) % 1 + 1) % 1;
        float a = Math.max(0, 1 - Math.abs(t - 0.10F) / 0.10F);
        float b = Math.max(0, 1 - Math.abs(t - 0.32F) / 0.12F);
        return Math.max(a * a * (3 - 2 * a), 0.7F * b * b * (3 - 2 * b));
    }

    private static int aurora(float t) {
        t = (t % 1 + 1) % 1 * 4;
        int[] c = {0x4CFFA8, 0x38E0FF, 0x7A8CFF, 0xD070FF, 0x4CFFA8};
        return mix(c[(int) t], c[(int) t + 1], t - (int) t);
    }

    private static int hue(float h, float sat) {
        return java.awt.Color.HSBtoRGB(h - Mth.floor(h), sat, 1) & 0xFFFFFF;
    }

    private static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0, 1);
        int r = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255);
        int g = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255);
        return r << 16 | g << 8 | (int) Mth.lerp(t, a & 255, b & 255);
    }

    private static float rnd(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65536.0F;
    }

    /** « tone » retient la lumiere : en plein jour, a pleine force, toutes les couleurs viraient au blanc. */
    void draw(PoseStack.Pose pose, VertexConsumer vc, float tone, boolean solid) {
        int full = (int) (256 * tone);
        for (int i = 0; i < count; i += STRIDE) {
            float kind = data[i + 7];
            if (kind == (solid ? 0 : 1)) {
                continue;
            }
            float body = solid && kind == 2 ? 0.30F : 1;                 // la decoupe garde ce qui depasse un dixieme
            int rgb = (int) data[i + 5];
            vc.addVertex(pose.pose(), data[i], data[i + 1], data[i + 2])
                    .setColor((rgb >> 16 & 255) * full >> 8, (rgb >> 8 & 255) * full >> 8, (rgb & 255) * full >> 8, (int) (255 * body * Mth.clamp(data[i + 6], 0, 1)))
                    .setUv(data[i + 3], data[i + 4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, -1, 0);
        }
    }
}
