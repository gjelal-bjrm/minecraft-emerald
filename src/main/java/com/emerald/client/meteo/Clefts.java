package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.weather.FissureShape;

import java.util.List;

import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.smooth;

/**
 * LA TERRE QUI SE FEND (cahier §134, les Meteores) : la fente court, rougeoie, blanchit -- c'est l'annonce --, puis le sol cede : des
 * mottes volent, la poussiere monte, et le fond reste en braises. La ligne est celle que le serveur creuse (FissureShape) ; cleft.fsh la
 * peint sur le relief lui-meme, au pixel du jeu.
 */
public final class Clefts {

    /** Combien de blocs par seconde perd ce qui retombe, chaque seconde. */
    private static final double FALL = 17;

    private Clefts() {
    }

    /**
     * @param ground  la hauteur du sol sous chaque point de chaque trait, AVANT qu'il ne cede
     * @param width   sa largeur, en blocs
     * @param depth   de combien le sol est descendu, au plus profond ; 0 : il tient encore
     * @param life    son age, en tiques ; « span » : la duree de sa vie
     */
    public static void draw(Canvas c, List<FissureShape.Line> lines, double[][] ground, double width, double depth, double life, double span, double time) {
        double left = smooth(0, 60, span - life);
        if (left < 0.004 || life < 0) {
            return;
        }
        long seed = lines.get(0).seed();
        boolean deep = width >= 2.4;
        double gone = life - FissureShape.COLLAPSE_AT;
        double reach = Math.min(1.25, life / FissureShape.OPEN_TICKS);
        // elle chauffe jusqu'a l'instant ou tout cede, puis la surface refroidit ; seules les grandes gardent leur fond en braises
        double beat = 0.90 + 0.10 * Math.sin(life * (0.55 + 0.02 * Math.min(life, 30)));
        double heat = gone < 0 ? (0.40 + 0.62 * smooth(4, 30, life)) * beat : 1.12 * Math.exp(-gone / (deep ? 150 : 75));
        double floor = gone < 0 ? 0 : deep ? smooth(0, 26, gone) * (0.86 + 0.14 * Math.sin(time * 1.6 + hash(3, seed) * 9)) : 0.9 * Math.exp(-gone / 90) * smooth(0, 14, gone);
        double front = 1 - smooth(12, 24, life);
        if (c.cleave(reach, heat, floor, left, hash(1, seed) * 40, gone < 0 ? 0 : depth, front)) {
            double swell = 1 + 0.55 * smooth(8, 30, life);
            for (int k = 0; k < lines.size(); k++) {
                FissureShape.Line line = lines.get(k);
                // une ramification part quand la fente arrive a sa jonction, pas avant
                double from = line.branch() ? 0.35 : 0;
                for (int i = 0; i < FissureShape.POINTS; i++) {
                    double[] p = line.point(i);
                    c.cleft(p[0], ground[k][i], p[1], (0.034 + 0.036 * line.width() * line.taper(i)) * swell, from + (1 - from) * line.progress(i), i == 0);
                }
            }
        }

        double clear = c.clear;
        double fade = c.fade;
        float before = c.soft;
        c.clear = 1.2;
        c.fade = 2.4;
        lights(c, lines.get(0), ground[0], width, depth, reach, heat, floor, left, gone);
        embers(c, lines, ground, width, depth, heat, floor, left, gone, time, seed);
        if (gone < 0) {
            hop(c, lines, ground, reach, life, seed);
        } else if (gone < 70) {
            burst(c, lines, ground, width, gone / 20, seed);
        }
        c.clear = clear;
        c.fade = fade;
        c.soft = before;
    }

    /** Ce que la fente eclaire autour d'elle : le ras du sol d'abord, puis le trou, par en dessous. */
    private static void lights(Canvas c, FissureShape.Line line, double[] ground, double width, double depth, double reach, double heat, double floor, double left, double gone) {
        int many = width >= 2.4 ? 3 : 1;
        double far = 2.6 + 0.9 * width + 0.10 * line.length();
        for (int n = 0; n < many; n++) {
            int i = many == 1 ? FissureShape.POINTS / 2 : 4 + n * 5;
            double[] p = line.point(i);
            double k = left * Math.min(1, reach) * heat * 0.72;
            c.lamp(p[0], ground[i] + 0.7, p[1], far, (float) (1.30 * k), (float) (0.48 * k), (float) (0.11 * k));
            if (gone > 0 && floor > 0.05) {
                double f = left * floor * 1.15;
                c.lamp(p[0], ground[i] - Math.max(0.6, depth * 0.62), p[1], far * 0.8 + depth * 0.35, (float) (1.35 * f), (float) (0.42 * f), (float) (0.08 * f));
            }
        }
    }

    /** Des braises montent de toute sa longueur. */
    private static void embers(Canvas c, List<FissureShape.Line> lines, double[][] ground, double width, double depth, double heat, double floor, double left, double gone, double time, long seed) {
        double force = left * Math.max(gone < 0 ? heat * 0.8 : heat, floor * 0.9);
        if (force < 0.05) {
            return;
        }
        FissureShape.Line main = lines.get(0);
        int n = (int) Math.min(90, 10 + 3.4 * main.length());
        c.soft = 0.1F;
        float hides = c.solid;
        c.solid = Math.max(hides, 0.75F);                       // sur du sable clair, une braise qui s'ajoute virerait au citron
        for (int i = 0; i < n; i++) {
            double span = 1.1 + 1.7 * hash(i, seed + 41);
            double run = time / span + hash(i, seed + 42);
            long turn = (long) Math.floor(run);
            double t = run - turn;
            int k = hash(i + turn * 97, seed + 43) < 0.72 ? 0 : (int) ((lines.size() - 1) * hash(i + turn * 97, seed + 44) * 0.999) + (lines.size() > 1 ? 1 : 0);
            FissureShape.Line line = lines.get(Math.min(k, lines.size() - 1));
            k = Math.min(k, lines.size() - 1);
            int at = 1 + (int) (hash(i + turn * 97, seed + 45) * (FissureShape.POINTS - 3));
            double[] p = line.point(at);
            double foot = gone > 6 && line.progress(at) < 0.75 ? ground[k][at] - depth * 0.45 * line.depthAt(at) : ground[k][at];
            double up = (1.3 + 2.6 * hash(i, seed + 46)) * span * (0.8 + 0.12 * width);
            double sway = 0.16 + 0.34 * t;
            double x = p[0] + (hash(i + turn * 97, seed + 47) - 0.5) * width * 0.4 * line.taper(at) + sway * Math.sin(time * 1.9 + i * 2.3);
            double z = p[1] + (hash(i + turn * 97, seed + 48) - 0.5) * width * 0.4 * line.taper(at) + sway * Math.cos(time * 1.6 + i * 1.7);
            double s = 0.018 + 0.030 * hash(i, seed + 49);
            double a = force * smooth(0, 0.10, t) * smooth(1, 0.45, t);
            float g = (float) (0.30 + 0.55 * (1 - t));
            c.light(Canvas.FRONT, Canvas.EMBER, x, foot + 0.05 + up * t, z, s * 1.5, s * 1.5, i, 1.8F, g, 0.12F, (float) a);
            if (i % 4 == 0) {
                c.glow(Canvas.FRONT, x, foot + 0.05 + up * t, z, s * 9, 1.0F, 0.30F, 0.05F, (float) (0.20 * a));
            }
        }
        c.solid = hides;
    }

    /** Avant que tout cede, la terre tremble : des miettes sautent le long de la fente. */
    private static void hop(Canvas c, List<FissureShape.Line> lines, double[][] ground, double reach, double life, long seed) {
        double force = smooth(3, 26, life);
        for (int k = 0; k < lines.size(); k++) {
            FissureShape.Line line = lines.get(k);
            for (int i = 1; i < FissureShape.POINTS - 1; i++) {
                if (line.progress(i) > reach) {
                    continue;
                }
                double[] p = line.point(i);
                for (int j = 0; j < 2; j++) {
                    long id = i * 7L + j + k * 131L;
                    double t = Canvas.frac(life / (7 + 5 * hash(id, seed + 61)) + hash(id, seed + 62));
                    double half = 0.022 + 0.040 * hash(id, seed + 63);
                    double high = (0.18 + 0.55 * hash(id, seed + 64)) * force * 4 * t * (1 - t);
                    double ox = (hash(id, seed + 65) - 0.5) * 1.1;
                    double oz = (hash(id, seed + 66) - 0.5) * 1.1;
                    c.cube(Canvas.ROCKS[(int) (id & 3)], p[0] + ox, ground[k][i] + half + high, p[1] + oz, half * Math.min(1, force * 2), life * 0.21 + id, life * 0.17 + id * 2,
                            0.50F, 0.42F, 0.34F, 1, 0.42F, 0.13F, 0.02F, 0.10);
                }
            }
        }
    }

    /** Le sol cede, du centre vers les bouts : un eclat, des mottes qui volent et retombent, de la poussiere. */
    private static void burst(Canvas c, List<FissureShape.Line> lines, double[][] ground, double width, double since, long seed) {
        double size = Math.min(1.8, 0.55 + 0.34 * width);
        for (int k = 0; k < lines.size(); k++) {
            FissureShape.Line line = lines.get(k);
            double sx = -Math.sin(line.dir());
            double sz = Math.cos(line.dir());
            for (int i = 1; i < FissureShape.POINTS - 1; i++) {
                if (line.progress(i) > FissureShape.CARVED_SPAN || line.width() * 0.5 * line.taper(i) < 0.35) {
                    continue;                                  // la ou rien ne s'ouvre, rien ne vole
                }
                double t = since - line.progress(i) * FissureShape.CARVE_TICKS / 20.0;
                if (t < 0) {
                    continue;
                }
                double[] p = line.point(i);
                double y = ground[k][i];
                double flash = Math.exp(-t * 7);
                if (flash > 0.03 && i % 2 == 0) {
                    c.glow(Canvas.FRONT, p[0], y + 0.3, p[1], (0.9 + 0.7 * line.width()) * (0.7 + 0.6 * t), 1.6F, 0.62F, 0.14F, (float) (0.55 * flash));
                }
                for (int j = 0; j < 2; j++) {
                    long id = i * 11L + j + k * 173L;
                    double way = hash(id, seed + 71) < 0.5 ? -1 : 1;
                    double out = way * (0.7 + 2.4 * hash(id, seed + 72)) * size;
                    double along = (hash(id, seed + 73) - 0.5) * 2.2;
                    double up = (4.2 + 5.6 * hash(id, seed + 74)) * Math.sqrt(size);
                    double h = up * t - 0.5 * FALL * t * t;
                    if (h > -0.2) {
                        double half = (0.07 + 0.17 * hash(id, seed + 75) * hash(id, seed + 76)) * size;
                        float hot = (float) (0.9 * Math.exp(-t * 2.2));
                        c.cube(Canvas.ROCKS[(int) (id & 3)], p[0] + (sx * out + Math.cos(line.dir()) * along) * t, y + half + h, p[1] + (sz * out + Math.sin(line.dir()) * along) * t, half,
                                t * (3 + 5 * hash(id, seed + 77)) + id, t * (2 + 5 * hash(id, seed + 78)) + id * 2, 0.56F, 0.47F, 0.38F, 1, 1.3F * hot, 0.42F * hot, 0.07F * hot, 0.15);
                    }
                }
                double old = t / 2.4;
                if (old < 1 && i % 2 == 1) {
                    double grow = (0.55 + 1.5 * Math.sqrt(old)) * size;
                    float[] l = c.lit(0.44F, 0.37F, 0.30F, 0, 0.6, 0);
                    float glow = (float) (0.42 * Math.exp(-t * 2.6));
                    c.puff(Canvas.ASH, i, p[0] + (hash(i, seed + 81) - 0.5) * 0.8, y + 0.2 + 1.5 * size * Math.sqrt(old), p[1] + (hash(i, seed + 82) - 0.5) * 0.8, grow, 0.9,
                            hash(i, seed + 83) * 6.28 + 0.4 * t, l[0] + glow, l[1] + 0.40F * glow, l[2] + 0.10F * glow, (float) (0.52 * smooth(0, 0.08, old) * smooth(1, 0.25, old)));
                }
            }
        }
        if (since < 0.7) {
            double[] mid = lines.get(0).point(FissureShape.POINTS / 2);
            c.rippleFlat(mid[0], ground[0][FissureShape.POINTS / 2] + 0.4, mid[1], 3 + 4.5 * width, Math.sqrt(since / 0.7), 0.16, 0.35 * (1 - since / 0.7));
        }
    }
}
