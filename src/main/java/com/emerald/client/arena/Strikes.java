package com.emerald.client.arena;

import com.emerald.game.ArenaPaths;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static com.emerald.client.arena.Canvas.clamp;
import static com.emerald.client.arena.Canvas.frac;
import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.lerp;
import static com.emerald.client.arena.Canvas.smooth;

/**
 * LES DANGERS DU SOL (cahier §133), tels qu'on les voit : chacun S'ANNONCE avant de frapper, et la place qu'il montre est
 * celle qu'il touche. Le serveur (game/ArenaHazards) decide ou et quand ; ici, seulement l'image.
 */
public final class Strikes {

    /** Un danger : sa place (l'arene pour origine), sa taille, sa direction, et ses deux heures, en secondes. */
    public record Strike(int kind, double x, double y, double z, double size, double angle, double length, double born, double hit, long seed) {
    }

    /** Ce qui reste a voir apres le coup, en secondes. */
    private static final double[] AFTER = {4.5, 3.6, 1.1, 2.4, 2.6};

    private final List<Strike> live = new ArrayList<>();
    private final Abyss small = new Abyss();

    public void add(Strike s) {
        this.live.add(s);
    }

    public void clear() {
        this.live.clear();
    }

    public List<Strike> live() {
        return this.live;
    }

    /** @param r,g,b la couleur du theme : l'entree en scene du boss la prend */
    public void draw(Canvas c, double time, float r, float g, float b) {
        if (this.live.isEmpty()) {
            return;
        }
        double clear = c.clear;
        double fade = c.fade;
        float soft = c.soft;
        c.clear = 0.7;
        c.fade = 2.2;
        for (Iterator<Strike> it = this.live.iterator(); it.hasNext(); ) {
            Strike s = it.next();
            double after = time - s.hit;
            if (after > AFTER[s.kind] || time < s.born - 5) {
                it.remove();
                continue;
            }
            double w = clamp((time - s.born) / Math.max(0.05, s.hit - s.born));
            switch (s.kind) {
                case ArenaPaths.BOMB -> bomb(c, s, time, w, after);
                case ArenaPaths.GEYSER -> geyser(c, s, time, w, after);
                case ArenaPaths.HOLE -> hole(c, s, time, w, after);
                case ArenaPaths.LINE -> line(c, s, time, w, after);
                default -> arrival(c, s, after, r, g, b);
            }
        }
        c.clear = clear;
        c.fade = fade;
        c.soft = soft;
    }

    // ---------------------------------------------------------------- ce qui se pose au sol

    /** Une image a plat, collee au sol : la douceur du contact l'effacerait. */
    private static void decal(Canvas c, int layer, Canvas.Cell cell, double x, double y, double z, double radius, double roll, float r, float g, float b, double a) {
        float before = c.soft;
        c.soft = 0.03F;
        c.flat(layer, cell, x, y, z, radius, roll, r, g, b, (float) a);
        c.soft = before;
    }

    private static void smoke(Canvas c, int kind, long i, double x, double y, double z, double size, double roll, float r, float g, float b, double a) {
        c.puff(kind, (int) (i & 15), x, y, z, size, 1, roll, r, g, b, (float) a);
    }

    // ---------------------------------------------------------------- la bombe de lave

    private static void bomb(Canvas c, Strike s, double time, double w, double after) {
        double beat = 0.5 + 0.5 * Math.sin(time * (9 + 16 * w));
        double y = s.y;
        Canvas.Cell cracks = Canvas.CRACKS[(int) (s.seed % 3)];
        double roll = s.seed * 1.7;
        if (after < 0) {
            // le sol se fend et rougit : la fissure va jusqu'au bord de ce qui sera touche
            double on = smooth(0, 0.18, w);
            float hot = (float) (on * (0.55 + 0.45 * beat));
            decal(c, Canvas.BACK, Canvas.GLOW, s.x, y + 0.05, s.z, s.size * 1.55, 0, 1.25F, 0.33F, 0.05F, 0.30 * on + 0.50 * w * w);
            decal(c, Canvas.FRONT, cracks, s.x, y + 0.08, s.z, s.size * (0.70 + 0.62 * smooth(0, 0.5, w)), roll, 1.8F, 0.74F, 0.18F, hot);
            decal(c, Canvas.FRONT, cracks, s.x, y + 0.07, s.z, s.size * (0.70 + 0.62 * smooth(0, 0.5, w)), roll + 1.9, 1.3F, 0.36F, 0.06F, hot * 0.7);
            c.lamp(s.x, y + 1.6, s.z, 7, (float) (1.7 * w), (float) (0.52 * w), (float) (0.10 * w));
            for (int i = 0; i < 9; i++) {
                double u = frac(time * 0.9 + hash(s.seed + i, 301));
                double a = hash(s.seed + i, 302) * Math.PI * 2;
                double d = s.size * 0.9 * Math.sqrt(hash(s.seed + i, 303));
                c.light(Canvas.FRONT, Canvas.EMBER, s.x + Math.cos(a) * d, y + 0.1 + 2.4 * u, s.z + Math.sin(a) * d, 0.09, 0.09, 0,
                        1.8F, 0.65F, 0.14F, (float) (on * (1 - u)));
            }
            fallingBomb(c, s, time);
            return;
        }
        double k = Math.exp(-after * 3.4);
        // la lumiere du coup, et l'onde
        c.lamp(s.x, y + 2.4, s.z, 21, (float) (3.4 * k), (float) (1.25 * k), (float) (0.30 * k));
        if (after < 0.6) {
            double q = after / 0.6;
            c.glow(Canvas.FRONT, s.x, y + 1.6, s.z, s.size * (1.6 + 1.6 * q), 1.8F, 0.86F, 0.28F, (float) (Math.pow(1 - q, 1.6) * (0.25 + 0.75 * c.near(s.x, y + 1.6, s.z, 2, 11))));
            decal(c, Canvas.FRONT, Canvas.SHOCK, s.x, y + 0.14, s.z, s.size * (0.5 + 2.1 * Math.pow(q, 0.6)), roll, 1.7F, 0.70F, 0.20F, 0.9 * (1 - q));
            c.ripple(s.x, y + 1.5, s.z, s.size * 3.4, 0.08 + 0.85 * q, 0.16, 1.5 * (1 - q));
        }
        // la terre garde la marque, qui refroidit
        double cool = smooth(4.4, 0.6, after);
        decal(c, Canvas.FRONT, cracks, s.x, y + 0.08, s.z, s.size * 1.32, roll, (float) (1.7 * cool), (float) (0.62 * cool * cool), (float) (0.12 * cool * cool), 0.95 * cool);
        decal(c, Canvas.BACK, Canvas.GLOW, s.x, y + 0.05, s.z, s.size * 1.5, 0, 1.1F, 0.24F, 0.04F, 0.45 * cool * cool);
        for (int i = 0; i < 7; i++) {
            double a = hash(s.seed + i, 311) * Math.PI * 2;
            double d = s.size * 0.75 * hash(s.seed + i, 312);
            double high = (2.2 + 2.6 * hash(s.seed + i, 313)) * smooth(1.9, 0.2, after + 0.5 * hash(s.seed + i, 314)) * smooth(-0.05, 0.12, after);
            c.standing(i % 2 == 0 ? Canvas.FRONT : Canvas.BACK, Canvas.flame(time, i, false), s.x + Math.cos(a) * d, y - 0.05, s.z + Math.sin(a) * d,
                    high * 0.36, high, 1.1F, 1.0F, 0.9F, (float) smooth(0.2, 1.2, high));
        }
        chunks(c, s, after, 13, 1.0);
        for (int i = 0; i < 10; i++) {
            double t = after - 0.05 * i;
            if (t <= 0 || t > 1.7) {
                continue;
            }
            double a = hash(s.seed + i, 321) * Math.PI * 2;
            double out = s.size * 0.7 * hash(s.seed + i, 322) * (0.4 + smooth(0, 1.2, t));
            double size = 1.2 + 1.7 * smooth(0, 1.3, t);
            double fire = smooth(0.95, 0.15, t);
            double up = y + 0.8 + 5.2 * Math.sqrt(t) * (0.5 + 0.8 * hash(s.seed + i, 323));
            double alpha = smooth(1.7, 0.7, t);
            if (fire > 0.02) {
                smoke(c, Canvas.HOT, i, s.x + Math.cos(a) * out, up, s.z + Math.sin(a) * out, size, a, 1.3F, 1.2F, 1.1F, alpha * fire);
            }
            float[] l = c.lit(0.42F, 0.36F, 0.33F, 0, 0.4, 0);
            float warm = 0.24F + 0.40F * (float) k;
            smoke(c, Canvas.ASH, i, s.x + Math.cos(a) * out, up, s.z + Math.sin(a) * out, size, a, l[0] + warm, l[1] + 0.50F * warm, l[2] + 0.26F * warm, 0.50 * alpha * (1 - fire));
        }
    }

    /** Elle tombe de biais, son feu derriere elle. */
    private static void fallingBomb(Canvas c, Strike s, double time) {
        double fly = 1.15;
        double q = 1 - (s.hit - time) / fly;
        if (q <= 0 || s.length > 0.5) {                  // « length » : sous un plafond, rien ne tombe, le sol creve
            return;
        }
        double a = s.angle;
        double far = Math.pow(1 - q, 0.92);
        double x = s.x + Math.cos(a) * 24 * far;
        double z = s.z + Math.sin(a) * 24 * far;
        double y = s.y + 0.6 + 66 * far;
        for (int j = 1; j <= 9; j++) {
            double f = Math.min(1, far + 0.032 * j);
            double bx = s.x + Math.cos(a) * 24 * f;
            double bz = s.z + Math.sin(a) * 24 * f;
            double by = s.y + 0.6 + 66 * f;
            double fat = 1.35 + 0.16 * j;
            if (j < 6) {
                float e = 1.6F - 0.2F * j;
                smoke(c, Canvas.HOT, s.seed + j, bx, by, bz, fat, j, e, e, e, 0.95 - 0.12 * j);
            } else {
                float[] l = c.lit(0.26F, 0.22F, 0.20F, 0, 0.3, 0);
                smoke(c, Canvas.ASH, s.seed + j, bx, by, bz, fat, j, l[0] + 0.16F, l[1] + 0.05F, l[2], 0.75 - 0.10 * (j - 5));
            }
        }
        c.cube(Canvas.MAGMA, x, y, z, 0.95, time * 5, time * 3.6, 0.6F, 0.6F, 0.6F, 1, 1.9F, 1.5F, 1.1F, 1);
        c.glow(Canvas.FRONT, x, y, z, 5, 1.4F, 0.58F, 0.14F, 0.75F);
    }

    /** Des eclats de roche en feu, qui retombent. */
    private static void chunks(Canvas c, Strike s, double after, int n, double force) {
        for (int i = 0; i < n; i++) {
            double up = (6 + 7 * hash(s.seed + i, 331)) * force;
            double side = (2 + 5 * hash(s.seed + i, 332)) * force;
            double a = hash(s.seed + i, 333) * Math.PI * 2;
            double y = s.y + 0.3 + up * after - 11 * after * after;
            if (y < s.y - 0.2) {
                continue;
            }
            float glow = (float) smooth(1.5, 0.1, after);
            c.cube(Canvas.MAGMA, s.x + Math.cos(a) * side * after, y, s.z + Math.sin(a) * side * after, 0.13 + 0.20 * hash(s.seed + i, 334),
                    after * 9 + i, after * 7 + i, 0.5F, 0.42F, 0.40F, 1, 1.5F * glow, 0.8F * glow, 0.35F * glow, 1);
        }
    }

    // ---------------------------------------------------------------- la fosse qui jaillit

    private static void geyser(Canvas c, Strike s, double time, double w, double after) {
        double y = s.y;
        double last = ArenaPaths.GEYSER_LAST / 20.0;
        double k = after < 0 ? smooth(0, 1, w) : smooth(last + 1.2, last - 0.4, after);
        double beat = 0.5 + 0.5 * Math.sin(time * 11);
        decal(c, Canvas.BACK, Canvas.GLOW, s.x, y + 0.25, s.z, 7.5, 0, 1.4F, 0.46F, 0.08F, k * (0.45 + 0.35 * beat * w));
        c.lamp(s.x, y + (after < 0 ? 1.5 : 6), s.z, after < 0 ? 10 : 24, (float) ((after < 0 ? 1.4 * w : 3.0) * k), (float) ((after < 0 ? 0.45 * w : 1.1) * k), (float) (0.20 * k * w));
        if (after < 0) {
            for (int i = 0; i < 12; i++) {                      // la lave bout
                double u = frac(time * (1.1 + 0.8 * hash(s.seed + i, 341)) + hash(s.seed + i, 342));
                double a = hash(s.seed + i, 343) * Math.PI * 2;
                double d = 2.1 * Math.sqrt(hash(s.seed + i, 344));
                float e = 1.5F;
                smoke(c, Canvas.HOT, i, s.x + Math.cos(a) * d, y - 0.4 + (1.0 + 2.2 * w) * u, s.z + Math.sin(a) * d, (0.35 + 0.5 * w) * smooth(0, 0.3, u), i, e, e, e, w * smooth(1, 0.5, u));
            }
            return;
        }
        double on = smooth(0, 0.18, after) * k;
        for (int i = 0; i < 26; i++) {
            double u = frac(time * 1.35 + hash(s.seed + i, 351));
            double a = hash(s.seed + i, 352) * Math.PI * 2;
            double high = 14.5 * (1 - Math.pow(1 - u, 1.7));
            double d = 0.5 + 2.6 * u * u * hash(s.seed + i, 353);
            double size = 0.9 + 1.6 * u;
            float e = (float) (1.55 - 0.65 * u);
            smoke(c, Canvas.HOT, i, s.x + Math.cos(a) * d, y + high, s.z + Math.sin(a) * d, size, i, e, e * 0.74F, e * 0.48F, on * smooth(1, 0.62, u));
            if (u > 0.55) {
                float[] l = c.lit(0.24F, 0.20F, 0.19F, 0, 0.3, 0);
                smoke(c, Canvas.ASH, i + 4, s.x + Math.cos(a) * d * 1.5, y + high + 1.5, s.z + Math.sin(a) * d * 1.5, size * 1.3, i, l[0] + 0.24F, l[1] + 0.08F, l[2] + 0.02F, on * 0.6 * smooth(0.55, 0.8, u) * smooth(1, 0.85, u));
            }
        }
        for (int i = 0; i < 5; i++) {
            double high = (8 + 5 * hash(s.seed + i, 354)) * on;
            c.standing(i % 2 == 0 ? Canvas.FRONT : Canvas.BACK, Canvas.flame(time, i, false), s.x + 1.3 * Math.cos(i * 1.26), y - 0.3, s.z + 1.3 * Math.sin(i * 1.26), high * 0.30, high, 1.05F, 0.70F, 0.46F, (float) (0.8 * on));
        }
        for (int i = 0; i < 20; i++) {                          // les gouttes
            double t = frac(time * 0.62 + hash(s.seed + i, 361)) * 1.6;
            double a = hash(s.seed + i, 362) * Math.PI * 2;
            double side = 1.4 + 3.2 * hash(s.seed + i, 363);
            double h = y + 13 * t - 9.5 * t * t + 1.5;
            if (h > y - 0.5) {
                c.cube(Canvas.MAGMA, s.x + Math.cos(a) * side * t, h, s.z + Math.sin(a) * side * t, 0.12 + 0.16 * hash(s.seed + i, 364), t * 7 + i, t * 5, 0.6F, 0.5F, 0.45F, (float) on, 1.7F, 1.0F, 0.4F, 1);
            }
        }
        c.glow(Canvas.FRONT, s.x, y + 5, s.z, 11, 1.3F, 0.46F, 0.10F, (float) (0.5 * on * c.near(s.x, y + 3, s.z, 2, 15)));
        c.heat(s.x, y, s.z, 7, 17, 0.8 * on);
    }

    // ---------------------------------------------------------------- le petit trou noir

    private void hole(Canvas c, Strike s, double time, double w, double after) {
        double y = s.y;
        double age = time - s.born;
        if (after < 0) {
            double left = s.hit - time;
            // il s'ouvre, il tire ; juste avant de crever il se serre et tremble
            double r = 0.95 * smooth(0, 0.9, age) * (1 - 0.72 * smooth(0.55, 0.0, left)) * (1 + 0.05 * Math.sin(time * 23) * smooth(0.9, 0.2, left));
            double k = smooth(0, 0.7, age);
            decal(c, Canvas.BACK, Canvas.GLOW, s.x, s.y - s.length + 0.06, s.z, s.size * 1.7, 0, 0.62F, 0.22F, 1.30F, k * (0.36 + 0.40 * w));
            decal(c, Canvas.FRONT, Canvas.SHOCK, s.x, s.y - s.length + 0.09, s.z, s.size * (1.15 - 0.95 * frac(time * 0.8)), time, 0.70F, 0.32F, 1.35F, k * 0.55 * smooth(0, 0.35, frac(time * 0.8)));
            this.small.small(c, s.x, y, s.z, r, k * (1.0 + 0.8 * smooth(0.5, 0, left)), time * 3);
            c.lens(s.x, y, s.z, Math.max(0.4, r * 7), r * 3.4, k);
            c.lamp(s.x, y, s.z, 13, (float) (0.95 * k), (float) (0.42 * k), (float) (1.9 * k));
            for (int i = 0; i < 34; i++) {                     // la poussiere et les eclats qui tombent dedans, en vrille
                double u = frac(time * (0.55 + 0.5 * hash(s.seed + i, 371)) + hash(s.seed + i, 372));
                double far = 0.9 + 7.5 * Math.pow(1 - u, 1.4);
                double a = hash(s.seed + i, 373) * Math.PI * 2 + 3.4 * u * u;
                double h = (hash(s.seed + i, 374) - 0.45) * far * 0.8;
                double x0 = s.x + Math.cos(a) * far;
                double z0 = s.z + Math.sin(a) * far;
                double b = a - 0.16;
                double f2 = far + 0.55;
                if (i % 5 == 0) {
                    c.cube(Canvas.ROCKS[1], x0, y + h, z0, 0.10 + 0.13 * hash(s.seed + i, 375), time * 4 + i, time * 3 + i, 0.5F, 0.4F, 0.62F, (float) (k * smooth(0, 0.2, u)), 0.30F, 0.10F, 0.55F, 0.5);
                } else {
                    c.strip(Canvas.FRONT, Canvas.DART, s.x + Math.cos(b) * f2, y + h * f2 / far, s.z + Math.sin(b) * f2, x0, y + h, z0, 0.03, 0.07,
                            0.6F, 0.25F, 1.2F, 0, 1.0F, 0.62F, 1.6F, (float) (k * smooth(0, 0.25, u) * 0.9));
                }
            }
            return;
        }
        double q = clamp(after / 0.9);
        double k = Math.pow(1 - q, 1.5);
        c.lamp(s.x, y, s.z, 24, (float) (2.0 * k), (float) (1.0 * k), (float) (3.6 * k));
        c.glow(Canvas.FRONT, s.x, y, s.z, 2.5 + 7 * q, 1.5F, 1.0F, 2.0F, (float) k);
        c.light(Canvas.FRONT, Canvas.STREAK, s.x, y, s.z, 15 * (0.4 + 0.6 * q), 0.5 * (1 - q) + 0.05, 0, 1.1F, 0.8F, 1.8F, (float) k);
        decal(c, Canvas.FRONT, Canvas.SHOCK, s.x, s.y - s.length + 0.12, s.z, s.size * (0.4 + 1.5 * Math.pow(q, 0.55)), s.seed, 1.0F, 0.55F, 1.7F, 0.95 * k);
        c.ripple(s.x, y, s.z, s.size * 3.6, 0.05 + 0.9 * Math.pow(q, 0.7), 0.17, 2.4 * (1 - q));
        for (int i = 0; i < 16; i++) {
            double a = hash(s.seed + i, 381) * Math.PI * 2;
            double e = (hash(s.seed + i, 382) - 0.3) * 1.6;
            double d0 = 1 + 9 * Math.pow(q, 0.6);
            double d1 = d0 + 1.6 * (1 - q);
            double cs = Math.cos(e);
            c.strip(Canvas.FRONT, Canvas.DART, s.x + Math.cos(a) * cs * d0, y + Math.sin(e) * d0, s.z + Math.sin(a) * cs * d0,
                    s.x + Math.cos(a) * cs * d1, y + Math.sin(e) * d1, s.z + Math.sin(a) * cs * d1, 0.05, 0.14, 0.7F, 0.35F, 1.3F, 0, 1.2F, 0.9F, 1.8F, (float) k);
        }
    }

    // ---------------------------------------------------------------- la fissure de la forge

    private static void line(Canvas c, Strike s, double time, double w, double after) {
        double cs = Math.cos(s.angle);
        double sn = Math.sin(s.angle);
        double y = s.y;
        double beat = 0.5 + 0.5 * Math.sin(time * (8 + 14 * w));
        int parts = Math.max(1, (int) Math.round(s.length / 9));
        double open = after < 0 ? smooth(0, 0.35, w) : 1;
        double glow = after < 0 ? open * (0.40 + 0.35 * beat + 0.45 * w * w) : smooth(2.3, 0.3, after);
        // la fissure court sur le sol, du centre vers les gradins
        for (int i = 0; i < parts; i++) {
            double from = s.length * i / parts;
            double to = s.length * (i + 1) / parts;
            double seen = smooth(from, to, s.length * open * 1.02);
            if (seen <= 0) {
                continue;
            }
            Canvas.Cell cell = Canvas.BOLTS[(int) ((s.seed + i) & 3)];
            ground(c, s, cs, sn, from, to, 2.3, y + 0.07, cell, 0.30F, 1.05F, 1.75F, glow * seen);
            ground(c, s, cs, sn, from, to, 1.0, y + 0.05, Canvas.PILLAR, 0.16F, 0.60F, 1.10F, 0.75 * glow * seen);
        }
        double mid = s.length * 0.55;
        c.lamp(s.x + cs * mid, y + 1.6, s.z + sn * mid, after < 0 ? 9 : 17, (float) (0.35 * glow * (after < 0 ? 1 : 2)), (float) (1.0 * glow * (after < 0 ? 1 : 2.2)), (float) (1.7 * glow * (after < 0 ? 1 : 2.2)));
        if (after < 0) {
            return;
        }
        int n = (int) (s.length / 1.5);
        for (int i = 0; i < n; i++) {
            double d = 1.2 + i * 1.5 + 0.5 * hash(s.seed + i, 391);
            double t = after - d / 75;                          // le feu suit la fissure, plus vite qu'on ne court
            if (t <= 0 || t > 1.6) {
                continue;
            }
            double high = (3.6 + 3.0 * hash(s.seed + i, 392)) * smooth(0, 0.10, t) * smooth(1.6, 0.35, t);
            double off = 0.55 * (hash(s.seed + i, 393) - 0.5);
            double x = s.x + cs * d - sn * off;
            double z = s.z + sn * d + cs * off;
            c.standing(i % 2 == 0 ? Canvas.FRONT : Canvas.BACK, Canvas.flame(time, i, true), x, y - 0.1, z, high * 0.36, high, 1.15F, 1.15F, 1.2F, (float) smooth(0, 0.8, high));
            if (t < 0.7 && i % 2 == 0) {
                double h = 8.5 * t - 9 * t * t;
                double a = hash(s.seed + i, 394) * Math.PI * 2;
                c.cube(Canvas.ROCKS[2], x + Math.cos(a) * 3 * t, y + 0.4 + h, z + Math.sin(a) * 3 * t, 0.12 + 0.12 * hash(s.seed + i, 395), t * 9 + i, t * 7, 0.7F, 0.75F, 0.8F, 1, 0.05F, 0.3F, 0.5F, 0.4);
            }
            if (i % 3 == 0) {
                c.glow(Canvas.FRONT, x, y + 1, z, 3.4, 0.25F, 0.85F, 1.5F, (float) (0.5 * smooth(0.9, 0, t)));
            }
        }
    }

    /** Une bande posee a plat le long de la fissure ; la hauteur de l'image dans sa longueur. */
    private static void ground(Canvas c, Strike s, double cs, double sn, double from, double to, double half, double y, Canvas.Cell cell, float r, float g, float b, double a) {
        float before = c.soft;
        c.soft = 0.03F;
        double ax = s.x + cs * from;
        double az = s.z + sn * from;
        double bx = s.x + cs * to;
        double bz = s.z + sn * to;
        c.quad(Canvas.FRONT, bx + sn * half, y, bz - cs * half, bx - sn * half, y, bz + cs * half, ax - sn * half, y, az + cs * half, ax + sn * half, y, az - cs * half,
                cell.u0(), cell.v0(), cell.u1(), cell.v1(), r, g, b, (float) a, r, g, b, (float) a);
        c.soft = before;
    }

    // ---------------------------------------------------------------- l'entree en scene du boss

    private static void arrival(Canvas c, Strike s, double after, float r, float g, float b) {
        if (after < 0) {
            return;
        }
        double k = Math.exp(-after * 1.7);
        c.lamp(s.x, s.y + 5, s.z, 60, (float) (3 * r * k), (float) (3 * g * k), (float) (3 * b * k));
        double q = clamp(after / 1.6);
        decal(c, Canvas.FRONT, Canvas.SHOCK, s.x, s.y + 0.2, s.z, 4 + 58 * Math.pow(q, 0.62), s.seed, r * 1.6F, g * 1.6F, b * 1.6F, Math.pow(1 - q, 1.4));
        c.ripple(s.x, s.y + 6, s.z, 95, 0.03 + 0.92 * Math.pow(q, 0.7), 0.13, 2.8 * (1 - q));
        c.standing(Canvas.FRONT, Canvas.PILLAR, s.x, s.y - 2, s.z, 9 * (1 - 0.6 * q), 90 * smooth(0, 0.12, after), r * 1.8F, g * 1.8F, b * 1.8F, (float) (0.9 * k));
        c.glow(Canvas.FRONT, s.x, s.y + 5, s.z, 30, r * 1.6F, g * 1.6F, b * 1.6F, (float) k);
    }

    // ---------------------------------------------------------------- les diables de sable

    private static final double[] SPOT = new double[2];
    private static final double DEVIL_TALL = 10.5;
    private static final int DEVIL_SECTORS = 16;
    private static final int DEVIL_ROWS = 7;
    private static final double[] CORNERS = new double[12];
    private static final float[] TINTS = new float[16];

    /** Le profil d'un petit tourbillon : evase au pied, mince, puis ouvert. */
    private static double waist(double h) {
        return 0.42 + 1.0 * Math.exp(-h / 0.9) + 2.3 * Math.pow(Math.max(0, h) / DEVIL_TALL, 1.7);
    }

    private static double sway(double h, double time, int d) {
        return 0.085 * h * Math.sin(time * 0.95 + h * 0.34 + d * 1.7);
    }

    /** Son corps : deux nappes de sable qui tournent l'une dans l'autre, de la meme matiere que le grand cyclone. */
    private static void funnel(Canvas c, double x, double z, int d, double time, double spin, double k, float gold) {
        Canvas.Cell sheet = Canvas.SHEET;
        float before = c.soft;
        c.soft = 0.5F;
        for (int s = 0; s < 2; s++) {
            double wide = s == 0 ? 0.72 : 1.08;
            double fast = s == 0 ? 1.5 : 1.05;
            for (int j = 0; j < DEVIL_ROWS; j++) {
                float v0 = (float) lerp((double) j / DEVIL_ROWS, sheet.v1(), sheet.v0());
                float v1 = (float) lerp((double) (j + 1) / DEVIL_ROWS, sheet.v1(), sheet.v0());
                for (int i = 0; i < DEVIL_SECTORS; i++) {
                    for (int q = 0; q < 4; q++) {
                        int col = q == 0 || q == 3 ? i : i + 1;
                        double u = (double) (q < 2 ? j : j + 1) / DEVIL_ROWS;
                        double h = -0.2 + (DEVIL_TALL + 0.2) * u;
                        double a = -Math.PI * 2 * col / DEVIL_SECTORS - spin * fast - 0.28 * h;
                        double r = waist(h) * wide * (1 + 0.10 * Math.sin(a * 3 + time * 2 + h));
                        CORNERS[q * 3] = x + sway(h, time, d) + Math.cos(a) * r;
                        CORNERS[q * 3 + 1] = h;
                        CORNERS[q * 3 + 2] = z + sway(h, time + 9, d) + Math.sin(a) * r;
                        float[] l = c.lit(0.90F, 0.62F, 0.34F, Math.cos(a), 0.12, Math.sin(a));
                        TINTS[q * 4] = l[0] + gold;
                        TINTS[q * 4 + 1] = l[1] + 0.62F * gold;
                        TINTS[q * 4 + 2] = l[2] + 0.26F * gold;
                        TINTS[q * 4 + 3] = (float) (k * (s == 0 ? 1.0 : 0.8) * smooth(1.0, 0.66, u) * smooth(-0.02, 0.10, u) * c.near(x, h, z, 1.2, 3.4));
                    }
                    int per = DEVIL_SECTORS / 2;
                    c.patch(Canvas.MASS, CORNERS, (float) lerp((double) (i % per) / per, sheet.u0(), sheet.u1()), v1,
                            (float) lerp((double) (i % per + 1) / per, sheet.u0(), sheet.u1()), v0, TINTS);
                }
            }
        }
        c.soft = before;
    }

    /** De petits tourbillons qui courent dans l'arene : on les voit venir, on s'en ecarte. */
    public static void devils(Canvas c, double time, double k, double rage) {
        if (k < 0.03) {
            return;
        }
        double clear = c.clear;
        double fade = c.fade;
        c.clear = 0.7;
        c.fade = 2.2;
        int n = ArenaPaths.devils(rage);
        for (int d = 0; d < n; d++) {
            ArenaPaths.devil(d, time, SPOT);
            double x = SPOT[0];
            double z = SPOT[1];
            double spin = time * 7.5 + d;
            float gold = 0.42F * (1 - c.day);
            c.lamp(x, 3.5, z, 9, 0.9F * gold, 0.55F * gold, 0.2F * gold);
            funnel(c, x, z, d, time, spin, k, gold);
            for (int i = 0; i < 12; i++) {                      // le pied, qui souleve la poussiere
                double a = -spin * 0.6 + i * 0.524;
                double r = 1.2 + 1.3 * hash(i, 401 + d);
                float[] l = c.lit(0.86F, 0.61F, 0.35F, Math.cos(a) * 0.8, 0.1, Math.sin(a) * 0.8);
                smoke(c, Canvas.SAND, i, x + Math.cos(a) * r, 0.45 + 0.6 * hash(i, 402), z + Math.sin(a) * r, 0.9 + 0.8 * hash(i, 403), a, l[0] + gold, l[1] + 0.62F * gold, l[2] + 0.26F * gold, 0.75 * k);
            }
            for (int i = 0; i < 26; i++) {                      // des volutes arrachees au corps
                double u = frac(time * 0.42 + hash(i, 404 + d));
                double h = 0.6 + DEVIL_TALL * u;
                double a = -spin * (1.1 - 0.4 * u) + hash(i, 405) * Math.PI * 2;
                double r = waist(h) * (0.95 + 0.35 * hash(i, 406));
                float[] l = c.lit(0.88F, 0.62F, 0.35F, Math.cos(a), 0.1, Math.sin(a));
                smoke(c, Canvas.SAND, i + 2, x + sway(h, time, d) + Math.cos(a) * r, h, z + sway(h, time + 9, d) + Math.sin(a) * r, 0.50 + 0.85 * u, 0.4, l[0] + gold, l[1] + 0.62F * gold, l[2] + 0.26F * gold,
                        0.80 * k * smooth(0, 0.08, u) * smooth(1, 0.72, u));
            }
            float s = (float) lerp(c.day, 0.45, 1.0);
            for (int i = 0; i < 10; i++) {                      // les filets de sable qui montrent le tour
                double u = hash(i, 407);
                double h = 0.6 + 7.5 * u;
                double a = -spin * 1.25 + i * 0.628;
                double r = 0.7 + 1.7 * u * u + 0.3;
                double a1 = a - 0.75;
                c.strip(Canvas.FRONT, Canvas.DART, x + Math.cos(a) * r, h, z + Math.sin(a) * r, x + Math.cos(a1) * r, h + 0.35, z + Math.sin(a1) * r, 0.03, 0.09,
                        0.9F * s, 0.7F * s, 0.42F * s, 0, 1.15F * s, 0.92F * s, 0.58F * s, (float) (0.8 * k));
            }
            for (int i = 0; i < 5; i++) {
                double h = 1 + 5.5 * hash(i, 408 + d) + 0.6 * Math.sin(time * 2 + i);
                double a = -spin * 0.85 + i * 1.4;
                double r = 1.2 + 1.1 * hash(i, 409);
                c.cube(Canvas.ROCKS[3], x + Math.cos(a) * r, h, z + Math.sin(a) * r, 0.11 + 0.14 * hash(i, 410), time * 6 + i, time * 5 + i, 0.9F, 0.8F, 0.65F, (float) k, 0, 0, 0);
            }
        }
        c.clear = clear;
        c.fade = fade;
    }
}
