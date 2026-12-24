package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.lerp;
import static com.emerald.client.arena.Canvas.smooth;

/**
 * LES ECLAIRS DU CIEL (cahier §134). Deux sortes, au hasard fige -- la meme graine rend le meme eclair chez tout le monde :
 *
 *   - LE COUP, du nuage au sol : un tronc casse et ses branches ; il descend, puis frappe deux ou trois fois dans le meme canal ;
 *   - LE RAMPANT, sous le plafond : un arbre couche qui court d'un bord a l'autre du ciel en une seconde.
 *
 * Tout se calcule depuis l'heure : rien a garder d'une image a l'autre, et le bruit du tonnerre sait quand il part (WeatherSky).
 */
public final class Lightning {

    /** Un trait : ses points a la suite, quand chacun s'allume (de 0 a 1), son epaisseur et sa force. */
    private record Line(double[] at, double[] when, double wide, double force, boolean trunk) {
    }

    private static final Map<Long, List<Line>> KNOWN = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, List<Line>> eldest) {
            return size() > 40;
        }
    };

    private Lightning() {
    }

    // ================================================================ leur forme

    /** Une ligne cassee, nulle aux deux bouts : des hasards de plus en plus fins, joints tout droit. */
    private static double jag(double t, long seed, double end) {
        double s = 0;
        double k = 0.072;
        int n = 3;
        for (int o = 0; o < 5; o++) {
            double x = t * n;
            long i = (long) Math.floor(x);
            double f = x - i;
            s += k * lerp(f, hash(i, seed + o * 71) - 0.5, hash(i + 1, seed + o * 71) - 0.5) * 2;
            k *= 0.60;
            n = n * 2 + 1;
        }
        return s * Math.min(1, t * 9) * Math.min(1, (1 - t) * end);
    }

    /** Le coup, dans un repere d'un bloc : du haut (0, 1, 0) au pied (0, 0, 0). */
    private static List<Line> strike(long seed) {
        List<Line> lines = new ArrayList<>();
        int n = 56;
        double[] trunk = new double[(n + 1) * 3];
        double[] when = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            trunk[i * 3] = jag(t, seed, 9);
            trunk[i * 3 + 1] = 1 - t;
            trunk[i * 3 + 2] = jag(t, seed + 5, 9);
            when[i] = t;
        }
        lines.add(new Line(trunk, when, 1, 1, true));
        int branches = 5 + (int) (hash(3, seed) * 6);
        for (int b = 0; b < branches; b++) {
            double from = 0.05 + 0.72 * hash(b, seed + 11);
            int at = (int) (from * n);
            branch(lines, trunk, at, when[at], 0.13 + 0.30 * hash(b, seed + 12), hash(b, seed + 13) * Math.PI * 2, 0.55, 0.62, seed + 100 + b * 17L, 0);
        }
        return lines;
    }

    private static void branch(List<Line> lines, double[] from, int at, double born, double length, double turn, double wide, double force, long seed, int depth) {
        int n = depth == 0 ? 18 : 9;
        double[] p = new double[(n + 1) * 3];
        double[] when = new double[n + 1];
        double x = from[at * 3];
        double y = from[at * 3 + 1];
        double z = from[at * 3 + 2];
        double out = 0.45 + 0.75 * hash(1, seed);
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            double jx = jag(t, seed, 1) * length * 1.5;
            double jz = jag(t, seed + 7, 1) * length * 1.5;
            p[i * 3] = x + Math.cos(turn) * out * length * t + jx;
            p[i * 3 + 1] = Math.max(0.02, y - length * t * (0.55 + 0.45 * t));
            p[i * 3 + 2] = z + Math.sin(turn) * out * length * t + jz;
            when[i] = born + length * t;
        }
        lines.add(new Line(p, when, wide, force, false));
        for (int k = 0; depth == 0 && k < 3; k++) {
            int i = 4 + (int) (hash(k, seed + 21) * (n - 6));
            branch(lines, p, i, when[i], length * (0.30 + 0.30 * hash(k, seed + 22)), turn + (hash(k, seed + 23) - 0.5) * 2.6, wide * 0.6, force * 0.6, seed + 31 + k * 13L, 1);
        }
    }

    /** Le rampant, couche : il part de (0, 0), va vers x, et mesure un bloc a peu pres. */
    private static List<Line> crawler(long seed) {
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            crawl(lines, 0, 0, (hash(i, seed) - 0.5) * 1.5, 1.0 - 0.22 * i, 0, 1 - 0.18 * i, seed + 1000 * (i + 1), 0);
        }
        double most = 0;
        for (Line line : lines) {
            most = Math.max(most, line.when[line.when.length - 1]);
        }
        for (Line line : lines) {
            for (int i = 0; i < line.when.length; i++) {
                line.when[i] /= most;
            }
        }
        return lines;
    }

    private static void crawl(List<Line> lines, double x, double z, double way, double length, double born, double force, long seed, int depth) {
        int n = Math.max(4, (int) (length * 34));
        double[] p = new double[(n + 1) * 3];
        double[] when = new double[n + 1];
        double step = length / n;
        double t = born;
        double heading = way;
        for (int i = 0; i <= n; i++) {
            p[i * 3] = x;
            p[i * 3 + 1] = (hash(i, seed + 3) - 0.5) * 0.030;
            p[i * 3 + 2] = z;
            when[i] = t;
            if (depth < 3 && i > 1 && i < n - 1 && hash(i, seed + 9) < 0.24) {
                double side = hash(i, seed + 10) < 0.5 ? -1 : 1;
                crawl(lines, x, z, heading + side * (0.45 + 0.75 * hash(i, seed + 11)), (length - i * step) * (0.30 + 0.45 * hash(i, seed + 12)), t, force * 0.62,
                        seed * 31 + i, depth + 1);
            }
            // il garde son cap, et zigzague autour
            heading = way + (hash(i, seed) - 0.5) * 1.75;
            double k = step * (0.6 + 0.8 * hash(i, seed + 1));
            x += Math.cos(heading) * k;
            z += Math.sin(heading) * k;
            t += k;
        }
        lines.add(new Line(p, when, 1.0 - 0.24 * depth, force, depth == 0));
    }

    // ================================================================ leur vie

    /** La lumiere d'un coup, « age » secondes apres son depart : il descend, frappe, refrappe, s'eteint. */
    public static double beat(double age, long seed) {
        if (age < 0.09) {
            return 0;
        }
        double s = 0;
        double at = 0.09;
        int n = 2 + (int) (hash(41, seed) * 2.4);
        for (int k = 0; k < n; k++) {
            if (age >= at) {
                s = Math.max(s, (k == 0 ? 1 : 0.50 + 0.40 * hash(k, seed + 43)) * Math.exp(-(age - at) * 13));
            }
            at += 0.10 + 0.13 * hash(k, seed + 42);
        }
        return s;
    }

    public static final double STRIKE = 0.95;
    public static final double CRAWL = 1.9;

    /**
     * Un coup : son pied en (x, y, z), haut de « tall », « lean » de penche.
     *
     * @param age depuis combien de secondes il est parti
     */
    public static void strike(Canvas c, long seed, double age, double x, double y, double z, double tall, double leanX, double leanZ, double half,
                              float r, float g, float b, double force) {
        if (age < 0 || age > STRIKE) {
            return;
        }
        double full = beat(age, seed);
        double lead = age < 0.09 ? age / 0.09 : 2;
        double trunk = (full + 0.10 * Math.exp(-age * 5)) * force;
        // les branches ne brillent qu'au premier coup
        double twig = Math.exp(-Math.max(0, age - 0.09) * 9) * force;
        for (Line line : KNOWN.computeIfAbsent(seed, Lightning::strike)) {
            double k = lead <= 1 ? 0.34 * force : line.trunk ? trunk : twig;
            draw(c, line, x, y, z, tall, tall, leanX, leanZ, 1, 0, half, lead, 0, k, r, g, b);
        }
    }

    /**
     * Un rampant : il part de (x, y, z), vers (dx, dz) -- longueur un --, et court sur « far » blocs.
     */
    public static void crawl(Canvas c, long seed, double age, double x, double y, double z, double far, double dx, double dz, double half,
                             float r, float g, float b, double force) {
        if (age < 0 || age > CRAWL) {
            return;
        }
        double lead = age / 1.05;
        // l'arbre entier se rallume une fois, au bout de sa course
        double again = age > 1.08 ? Math.exp(-(age - 1.08) * 6.5) : 0;
        for (Line line : KNOWN.computeIfAbsent(~seed, s -> crawler(seed))) {
            draw(c, line, x, y, z, far, far, 0, 0, dx, dz, half, lead, 6.0, Math.max(0.0, again) * force, r, g, b);
        }
    }

    private static final double[] SIDE = new double[3 * 256];
    private static final double[] SPOT = new double[3 * 256];

    /** Un trait : un ruban tourne vers l'oeil, sans couture aux coudes ; un coeur blanc, et sa teinte autour. */
    private static void draw(Canvas c, Line line, double x, double y, double z, double wide, double tall, double leanX, double leanZ, double cos, double sin,
                             double half, double lead, double trail, double force, float r, float g, float b) {
        int n = Math.min(255, line.when.length - 1);
        for (int i = 0; i <= n; i++) {
            double px = line.at[i * 3] * wide;
            double py = line.at[i * 3 + 1] * tall;
            double pz = line.at[i * 3 + 2] * wide;
            SPOT[i * 3] = x + px * cos - pz * sin + leanX * py;
            SPOT[i * 3 + 1] = y + py;
            SPOT[i * 3 + 2] = z + px * sin + pz * cos + leanZ * py;
        }
        for (int i = 0; i <= n; i++) {
            int a = Math.max(0, i - 1) * 3;
            int d = Math.min(n, i + 1) * 3;
            double tx = SPOT[d] - SPOT[a];
            double ty = SPOT[d + 1] - SPOT[a + 1];
            double tz = SPOT[d + 2] - SPOT[a + 2];
            double mx = SPOT[i * 3] - c.ex;
            double my = SPOT[i * 3 + 1] - c.ey;
            double mz = SPOT[i * 3 + 2] - c.ez;
            double sx = ty * mz - tz * my;
            double sy = tz * mx - tx * mz;
            double sz = tx * my - ty * mx;
            double k = Math.max(1.0e-9, Math.sqrt(sx * sx + sy * sy + sz * sz));
            SIDE[i * 3] = sx / k;
            SIDE[i * 3 + 1] = sy / k;
            SIDE[i * 3 + 2] = sz / k;
        }
        float u = (Canvas.GLOW.u0() + Canvas.GLOW.u1()) / 2;
        double before = light(line, 0, n, lead, trail, force);
        for (int i = 0; i < n; i++) {
            double after = light(line, i + 1, n, lead, trail, force);
            if (before > 0.004 || after > 0.004) {
                double away = Math.sqrt(sq(SPOT[i * 3] - c.ex) + sq(SPOT[i * 3 + 1] - c.ey) + sq(SPOT[i * 3 + 2] - c.ez));
                // jamais plus fin qu'un pixel : de loin il scintillait en pointilles
                double w = Math.max(half * line.wide, away * 0.00085);
                float thin = (float) Math.min(1, half * line.wide / w * 1.6);
                band(c, i, w * 5.5, u, r * 0.55F, g * 0.55F, b * 0.55F, (float) before * 0.5F * thin, (float) after * 0.5F * thin);
                band(c, i, w * 1.5, u, 1.6F + r * 2.2F, 1.6F + g * 2.2F, 1.6F + b * 2.2F, (float) before * thin, (float) after * thin);
            }
            before = after;
        }
    }

    private static double light(Line line, int i, int n, double lead, double trail, double force) {
        double w = line.when[i];
        double thin = line.trunk ? trail > 0 ? 1 : 0.12 + 0.88 * smooth(0.0, 0.10, w) : 1 - 0.75 * i / n;
        double k = force;
        if (trail > 0) {
            // le rampant : une tete vive, une queue qui s'eteint
            k = w > lead ? 0 : Math.max(force, Math.exp(-(lead - w) * trail) + 0.10 * smooth(1.6, 1.0, lead));
        } else if (w > lead) {
            return 0;
        }
        return k * line.force * thin;
    }

    private static double sq(double v) {
        return v * v;
    }

    private static void band(Canvas c, int i, double w, float u, float r, float g, float b, float a0, float a1) {
        int p = i * 3;
        int q = p + 3;
        c.quad(Canvas.FRONT, SPOT[p] - SIDE[p] * w, SPOT[p + 1] - SIDE[p + 1] * w, SPOT[p + 2] - SIDE[p + 2] * w,
                SPOT[q] - SIDE[q] * w, SPOT[q + 1] - SIDE[q + 1] * w, SPOT[q + 2] - SIDE[q + 2] * w,
                SPOT[q] + SIDE[q] * w, SPOT[q + 1] + SIDE[q + 1] * w, SPOT[q + 2] + SIDE[q + 2] * w,
                SPOT[p] + SIDE[p] * w, SPOT[p + 1] + SIDE[p + 1] * w, SPOT[p + 2] + SIDE[p + 2] * w,
                u, Canvas.GLOW.v0(), u, Canvas.GLOW.v1(), r, g, b, Math.min(1, a0), r, g, b, Math.min(1, a1));
    }
}
