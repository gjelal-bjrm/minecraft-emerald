package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;

import java.util.function.DoubleBinaryOperator;

import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.smooth;

/**
 * LA FOUDRE QUI TOMBE A COTE DE VOUS (cahier §134) : l'Orage, et les eclairs de couleur de la Nuit. Le coup lui-meme (Lightning), puis
 * ce qu'il fait a l'endroit touche : tout le pays s'allume de sa couleur, l'electricite court au ras du sol, des etincelles giclent et
 * rebondissent, la terre fume et garde un instant la brulure.
 */
public final class Thunder {

    /** Ce qui fume encore se voit une seconde et demie apres le coup. */
    public static final double LIFE = 1.7;
    private static final double FALL = 15;

    private Thunder() {
    }

    /**
     * @param age    depuis combien de secondes il est parti
     * @param rises  il monte du sol (l'Orage) au lieu d'en tomber
     * @param size   1 : un eclair de la Nuit ; l'Orage, presque le double
     * @param ground la hauteur du sol en (x, z)
     */
    public static void draw(Canvas c, long seed, double age, double x, double y, double z, boolean rises, double size, float r, float g, float b, DoubleBinaryOperator ground) {
        if (age < 0 || age > LIFE) {
            return;
        }
        double clear = c.clear;
        double fade = c.fade;
        float soft = c.soft;
        float solid = c.solid;
        c.clear = 0.8;
        c.fade = 1.6;
        c.soft = 0.25F;
        c.solid = 0.35F;
        double far = Math.sqrt((x - c.ex) * (x - c.ex) + (y - c.ey) * (y - c.ey) + (z - c.ez) * (z - c.ez));
        double beat = Lightning.beat(age, seed);
        double tall = 118 + 34 * hash(1, seed);
        double leanX = 0.22 * (hash(2, seed) - 0.5);
        double leanZ = 0.22 * (hash(3, seed) - 0.5);
        Lightning.near(c, seed, age, x, y, z, tall, leanX, leanZ, 0.085 * size, rises, r, g, b, 1);

        // la lumiere du coup sur le pays : au pied, et le long du trait
        double k = beat + 0.10 * Math.exp(-age * 3.5);
        c.lamp(x, y + 1.6, z, 15 * size, (float) (3.4 * k * r), (float) (3.4 * k * g), (float) (3.4 * k * b));
        c.lamp(x + leanX * 24, y + 24, z + leanZ * 24, 62, (float) (1.5 * k * r), (float) (1.5 * k * g), (float) (1.5 * k * b));
        double all = beat * 0.085 / (1 + far * far / 2200);
        c.mood.flash[0] += (float) (all * (0.35 + 0.65 * r));
        c.mood.flash[1] += (float) (all * (0.35 + 0.65 * g));
        c.mood.flash[2] += (float) (all * (0.35 + 0.65 * b));

        double since = age - 0.09;                             // il lui faut ce temps pour toucher
        if (since >= 0) {
            foot(c, seed, since, x, y, z, size, r, g, b, beat, ground);
        } else if (rises) {
            c.glow(Canvas.FRONT, x, y + 0.3, z, 1.6 * size, r, g, b, (float) (0.9 * age / 0.09));
        }
        c.clear = clear;
        c.fade = fade;
        c.soft = soft;
        c.solid = solid;
    }

    private static void foot(Canvas c, long seed, double t, double x, double y, double z, double size, float r, float g, float b, double beat, DoubleBinaryOperator ground) {
        // l'eclat au pied, blanc, et sa couleur autour
        c.glow(Canvas.FRONT, x, y + 0.5, z, 3.6 * size, r, g, b, (float) (0.85 * beat));
        c.glow(Canvas.FRONT, x, y + 0.35, z, 1.15 * size, 1.5F, 1.5F, 1.5F, (float) beat);
        // la brulure
        double burn = Math.exp(-t * 2.1);
        c.flat(Canvas.FRONT, Canvas.CRACKS[(int) (hash(4, seed) * 2.99)], x, y + 0.05, z, 0.95 * size, hash(5, seed) * 6.28, 0.5F + 1.2F * r, 0.5F + 1.2F * g, 0.5F + 1.2F * b, (float) (0.95 * burn));

        // l'electricite s'echappe au ras du sol
        int arcs = 6 + (int) (hash(6, seed) * 3);
        for (int i = 0; i < arcs; i++) {
            double late = 0.05 * hash(i, seed + 201);
            double run = (t - late) / (0.13 + 0.10 * hash(i, seed + 202));
            if (run <= 0) {
                continue;
            }
            double force = Math.exp(-Math.max(0, run - 1) * 1.5) * (0.65 + 0.35 * Math.sin(t * 90 + i * 2.1));
            if (force < 0.03) {
                continue;
            }
            double way = (i + 0.7 * hash(i, seed + 203)) / arcs * Math.PI * 2;
            double length = (2.0 + 3.0 * hash(i, seed + 204)) * size;
            crawl(c, seed + i * 31L + (long) (t * 14), x, z, way, length, 0.022 * (0.8 + 0.4 * size), run, r, g, b, force, ground);
        }

        // les etincelles
        int sparks = (int) (30 * size);
        for (int i = 0; i < sparks; i++) {
            double life = 0.40 + 0.75 * hash(i, seed + 221);
            double a = t / life;
            if (a >= 1) {
                continue;
            }
            double way = hash(i, seed + 222) * Math.PI * 2;
            double out = (1.6 + 5.4 * hash(i, seed + 223)) * Math.sqrt(size);
            double up = (2.6 + 6.0 * hash(i, seed + 224)) * Math.sqrt(size);
            double[] p = spot(t, x, y, z, way, out, up, ground);
            double[] q = spot(Math.max(0, t - 0.055), x, y, z, way, out, up, ground);
            double hot = 1 - a;
            // au nez du joueur, une etincelle reste une etincelle
            double away = Math.sqrt((p[0] - c.ex) * (p[0] - c.ex) + (p[1] - c.ey) * (p[1] - c.ey) + (p[2] - c.ez) * (p[2] - c.ez));
            double w = Math.min(0.016 + 0.018 * hash(i, seed + 225), away * 0.0034);
            hot *= smooth(0.4, 1.7, away);
            c.strip(Canvas.FRONT, Canvas.DART, q[0], q[1], q[2], p[0], p[1], p[2], w, w * 1.4, r, g, b, 0,
                    (float) (0.7 + 1.5 * r * hot), (float) (0.7 + 1.5 * g * hot), (float) (0.7 + 1.5 * b * hot), (float) Math.min(1, 1.8 * hot));
            if (i % 3 == 0) {
                c.glow(Canvas.FRONT, p[0], p[1], p[2], w * 9, r, g, b, (float) (0.35 * hot));
            }
        }

        // la terre fume
        c.soft = 0.7F;
        for (int i = 0; i < 7; i++) {
            double old = t / (1.0 + 0.6 * hash(i, seed + 241));
            if (old >= 1) {
                continue;
            }
            double way = i / 7.0 * Math.PI * 2 + hash(i, seed + 242);
            double out = (0.25 + 1.25 * Math.sqrt(old)) * size * (0.6 + 0.6 * hash(i, seed + 243));
            float[] l = c.lit(0.62F, 0.61F, 0.64F, 0, 0.7, 0);  // de la vapeur, pas de la suie : la terre est trempee
            float pale = Math.max(1, 0.30F / Math.max(0.02F, (l[0] + l[1] + l[2]) / 3));      // elle garde un peu de clarte, meme la nuit
            for (int j = 0; j < 3; j++) {
                l[j] *= pale;
            }
            float glow = (float) (0.75 * beat + 0.14 * Math.exp(-t * 3));
            c.puff(Canvas.ASH, i, x + Math.cos(way) * out, y + 0.25 + 1.3 * old * size, z + Math.sin(way) * out, (0.45 + 0.95 * Math.sqrt(old)) * size, 0.9,
                    hash(i, seed + 244) * 6.28 + 0.5 * t, l[0] + glow * r, l[1] + glow * g, l[2] + glow * b, (float) (0.26 * smooth(0, 0.10, old) * smooth(1, 0.3, old)));
        }
        if (t < 0.45) {
            c.rippleFlat(x, y + 0.4, z, 5.5 * size, Math.sqrt(t / 0.45), 0.16, 0.42 * (1 - t / 0.45));
        }
    }

    /**
     * L'annonce de l'Orage : la charge monte. Des aigrettes se dressent partout ou le coup va blesser, de plus en plus nombreuses, et le
     * point s'allume : on lit OU, et QUAND, sans qu'aucun cercle ne soit trace.
     *
     * @param rise  de 0 (l'annonce commence) a 1 (le coup part)
     * @param reach le rayon ou il blesse
     */
    public static void charge(Canvas c, long seed, double rise, double x, double y, double z, double reach, double time, float r, float g, float b, DoubleBinaryOperator ground) {
        double clear = c.clear;
        double fade = c.fade;
        float solid = c.solid;
        c.clear = 0.8;
        c.fade = 1.6;
        c.solid = 0.35F;
        double k = Math.pow(Math.max(0, rise), 1.6);
        long beat = (long) Math.floor(time * 15);
        int n = (int) (3 + 20 * k);
        for (int i = 0; i < n; i++) {
            long id = i + beat * 41;
            if (hash(id, seed + 301) > 0.30 + 0.60 * k) {
                continue;
            }
            double way = hash(id, seed + 302) * Math.PI * 2;
            double out = reach * Math.sqrt(hash(id, seed + 303));
            double px = x + Math.cos(way) * out;
            double pz = z + Math.sin(way) * out;
            double foot = ground.applyAsDouble(px, pz);
            double tall = (0.25 + 0.95 * hash(id, seed + 304)) * (0.45 + 1.15 * k) * (1.15 - 0.5 * out / reach);
            tuft(c, id + seed, px, foot, pz, tall, 0.011 + 0.008 * k, r, g, b, 0.55 + 0.45 * hash(id, seed + 307));
        }
        double shiver = 0.75 + 0.25 * hash(beat, seed + 308);
        c.glow(Canvas.FRONT, x, y + 0.25, z, 0.8 + 1.5 * k, r, g, b, (float) (0.75 * k * shiver));
        c.flat(Canvas.FRONT, Canvas.CRACKS[(int) (hash(4, seed) * 2.99)], x, y + 0.05, z, 0.6 + 1.6 * k, hash(5, seed) * 6.28, 0.4F + r, 0.4F + g, 0.4F + b, (float) (0.8 * k * shiver));
        c.lamp(x, y + 1.0, z, 4 + 5 * rise, (float) (1.5 * k * shiver * r), (float) (1.5 * k * shiver * g), (float) (1.5 * k * shiver * b));
        c.clear = clear;
        c.fade = fade;
        c.solid = solid;
    }

    /**
     * L'onde de l'eclair jaune : un muret d'electricite qui s'elargit en epousant le relief, exactement la ou le serveur frappe (dix blocs
     * en une seconde, a deux blocs et demi de haut pres). Au bord d'une falaise il s'arrete : rien ne flotte au-dessus du vide.
     */
    public static void wave(Canvas c, long seed, double age, double x, double y, double z, float r, float g, float b, DoubleBinaryOperator ground) {
        double radius = 0.5 + 9.0 * age;
        if (age < 0 || radius > 10) {
            return;
        }
        double clear = c.clear;
        double fade = c.fade;
        c.clear = 0.8;
        c.fade = 1.6;
        double force = smooth(10.4, 7.5, radius);
        long beat = seed + (long) (age * 18) * 97;
        int all = 72;
        double[] h = new double[all + 1];
        boolean[] here = new boolean[all + 1];
        for (int i = 0; i <= all; i++) {
            double a = i % all / (double) all * Math.PI * 2;
            h[i] = ground.applyAsDouble(x + Math.cos(a) * radius, z + Math.sin(a) * radius);
            here[i] = Math.abs(h[i] - y) <= WAVE_TALL;
        }
        float u = (Canvas.GLOW.u0() + Canvas.GLOW.u1()) / 2;
        float v = (Canvas.GLOW.v0() + Canvas.GLOW.v1()) / 2;
        for (int i = 0; i < all; i++) {
            if (!here[i] || !here[i + 1]) {
                continue;
            }
            double a0 = i / (double) all * Math.PI * 2;
            double a1 = (i + 1) / (double) all * Math.PI * 2;
            double x0 = x + Math.cos(a0) * radius;
            double z0 = z + Math.sin(a0) * radius;
            double x1 = x + Math.cos(a1) * radius;
            double z1 = z + Math.sin(a1) * radius;
            double top0 = crest(i, all, beat);
            double top1 = crest(i + 1, all, beat);
            c.quad(Canvas.FRONT, x0, h[i], z0, x0, h[i] + top0, z0, x1, h[i + 1] + top1, z1, x1, h[i + 1], z1, u, v, u, v,
                    r, g, b, (float) (0.62 * force), r, g, b, 0);
        }
        // deux traits casses au pied du muret : le front, et son echo
        for (int lap = 0; lap < 2; lap++) {
            double in = lap == 0 ? 0 : Math.min(radius * 0.5, 0.55);
            int run = 0;
            double[] p = new double[(all + 1) * 3];
            for (int i = 0; i <= all; i++) {
                if (here[i]) {
                    double a = i % all / (double) all * Math.PI * 2;
                    double off = (hash(i % all + lap * 100L, beat) - 0.5) * (0.12 + 0.055 * radius) - in;
                    p[run * 3] = x + Math.cos(a) * (radius + off);
                    p[run * 3 + 1] = h[i] + 0.06 + 0.24 * hash(i % all + lap * 100L, beat + 5);
                    p[run * 3 + 2] = z + Math.sin(a) * (radius + off);
                    run++;
                }
                if (run > 1 && (!here[i] || i == all || run == 9 || i > 0 && Math.abs(h[i] - h[i - 1]) > 1.5)) {
                    Lightning.arc(c, java.util.Arrays.copyOf(p, run * 3), lap == 0 ? 0.030 : 0.015, 3, r, g, b, force * (lap == 0 ? 1 : 0.55) * (0.70 + 0.30 * hash(i, beat + 9)));
                    System.arraycopy(p, (run - 1) * 3, p, 0, 3);
                    run = here[i] ? 1 : 0;
                } else if (!here[i]) {
                    run = 0;
                }
            }
        }
        // et des aigrettes qui en jaillissent
        int up = (int) (5 + 2.2 * radius);
        for (int i = 0; i < up; i++) {
            double way = hash(i, beat + 11) * Math.PI * 2;
            double px = x + Math.cos(way) * radius;
            double pz = z + Math.sin(way) * radius;
            double foot = ground.applyAsDouble(px, pz);
            if (Math.abs(foot - y) <= WAVE_TALL) {
                tuft(c, beat + i * 7L, px, foot, pz, 0.35 + 0.75 * hash(i, beat + 12), 0.012, r, g, b, force * (0.6 + 0.4 * hash(i, beat + 13)));
            }
        }
        c.lamp(x, y + 1.6, z, 5 + radius, (float) (0.9 * force * r), (float) (0.9 * force * g), (float) (0.9 * force * b));
        c.clear = clear;
        c.fade = fade;
    }

    /** Le haut du muret : une houle, pas des dents de scie. */
    private static double crest(int i, int all, long beat) {
        double a = i % all / (double) all * Math.PI * 2;
        return 0.95 + 0.28 * Math.sin(a * 7 + beat % 97) + 0.18 * Math.sin(a * 17 - beat % 89);
    }

    /** Jusqu'a quelle hauteur l'onde frappe, au-dessus et au-dessous du coup (WeatherEffects.tickWaves). */
    private static final double WAVE_TALL = 2.5;

    /** Une aigrette : un petit eclair debout. */
    private static void tuft(Canvas c, long id, double x, double y, double z, double tall, double half, float r, float g, float b, double force) {
        double[] p = new double[7 * 3];
        for (int j = 0; j < 7; j++) {
            double t = j / 6.0;
            p[j * 3] = x + (hash(j + id * 7, 305) - 0.5) * 0.30 * tall * t;
            p[j * 3 + 1] = y + 0.02 + tall * t;
            p[j * 3 + 2] = z + (hash(j + id * 7, 306) - 0.5) * 0.30 * tall * t;
        }
        Lightning.arc(c, p, half, 2, r, g, b, force);
    }

    /** Un arc casse qui court sur le relief. */
    private static void crawl(Canvas c, long seed, double x, double z, double way, double length, double half, double lead, float r, float g, float b, double force, DoubleBinaryOperator ground) {
        int n = 11;
        double[] p = new double[(n + 1) * 3];
        double turn = way;
        double px = x;
        double pz = z;
        for (int i = 0; i <= n; i++) {
            p[i * 3] = px;
            p[i * 3 + 1] = ground.applyAsDouble(px, pz) + 0.05 + 0.16 * hash(i, seed + 1) * (i == 0 ? 0 : 1);
            p[i * 3 + 2] = pz;
            turn = way + (hash(i, seed) - 0.5) * 2.1;
            px += Math.cos(turn) * length / n;
            pz += Math.sin(turn) * length / n;
        }
        Lightning.arc(c, p, half, lead, r, g, b, force);
    }

    private static double[] spot(double t, double x, double y, double z, double way, double out, double up, DoubleBinaryOperator ground) {
        double px = x + Math.cos(way) * out * t;
        double pz = z + Math.sin(way) * out * t;
        double h = up * t - 0.5 * FALL * t * t;
        double land = 2 * up / FALL;
        if (t > land) {
            double u = t - land;                               // elle rebondit une fois
            h = Math.max(0, 0.35 * up * u - 0.5 * FALL * u * u);
        }
        return new double[]{px, y + 0.06 + h, pz};
    }
}
