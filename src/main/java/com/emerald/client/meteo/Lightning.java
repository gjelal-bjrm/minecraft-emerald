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

    /**
     * Le coup qui tombe a quelques pas : le meme, mais ses points se serrent vers le pied, la ou l'oeil le voit de pres ; et celui qui
     * MONTE du sol porte ses branches vers le haut, comme les vrais.
     */
    private static List<Line> close(long seed, boolean rises) {
        List<Line> lines = new ArrayList<>();
        int n = 150;
        double[] trunk = new double[(n + 1) * 3];
        double[] when = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = 1 - Math.pow(1 - i / (double) n, 2.1);
            trunk[i * 3] = jag(t, seed, 9) + grain(t, seed + 17);
            trunk[i * 3 + 1] = 1 - t;
            trunk[i * 3 + 2] = jag(t, seed + 5, 9) + grain(t, seed + 29);
            when[i] = rises ? 1 - t : t;
        }
        lines.add(new Line(trunk, when, 1, 1, true));
        int branches = 7 + (int) (hash(3, seed) * 5);
        for (int b = 0; b < branches; b++) {
            double from = 0.10 + 0.875 * Math.pow(hash(b, seed + 11), 0.45);      // la plupart vers le pied : c'est la qu'on regarde
            int at = (int) ((1 - Math.pow(1 - from, 1 / 2.1)) * n);
            // elles passent au-dessus de nos tetes : plus courtes vers le pied, et cassees bien plus fin, sinon ce sont de longues droites
            double length = (0.05 + 0.13 * hash(b, seed + 12)) * (1.2 - 0.6 * from);
            branch(lines, trunk, at, when[at], rises ? length : Math.min(length, (1 - from) * 0.8), hash(b, seed + 13) * Math.PI * 2, 0.62, 0.80, seed + 100 + b * 17L, 0,
                    rises ? 1 : -1, 24 + (int) (32 * from));
        }
        return lines;
    }

    /** Ce que le zigzag a de plus fin que les cinq hasards du coup lointain : on ne le voit que de pres. */
    private static double grain(double t, long seed) {
        double s = 0;
        double k = 0.0042;
        int n = 95;
        for (int o = 0; o < 3; o++) {
            double x = t * n;
            long i = (long) Math.floor(x);
            s += k * lerp(x - i, hash(i, seed + o * 71) - 0.5, hash(i + 1, seed + o * 71) - 0.5) * 2;
            k *= 0.60;
            n = n * 2 + 1;
        }
        return s * Math.min(1, (1 - t) * 60);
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
            branch(lines, trunk, at, when[at], 0.13 + 0.30 * hash(b, seed + 12), hash(b, seed + 13) * Math.PI * 2, 0.55, 0.62, seed + 100 + b * 17L, 0, -1, 18);
        }
        return lines;
    }

    /** @param n en combien de traits elle se casse */
    private static void branch(List<Line> lines, double[] from, int at, double born, double length, double turn, double wide, double force, long seed, int depth, int way, int n) {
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
            p[i * 3 + 1] = Math.max(0.02, y + way * length * t * (0.55 + 0.45 * t));
            p[i * 3 + 2] = z + Math.sin(turn) * out * length * t + jz;
            when[i] = born + length * t;
        }
        lines.add(new Line(p, when, wide, force, false));
        for (int k = 0; depth == 0 && k < 3; k++) {
            int i = 4 + (int) (hash(k, seed + 21) * (n - 6));
            branch(lines, p, i, when[i], length * (0.30 + 0.30 * hash(k, seed + 22)), turn + (hash(k, seed + 23) - 0.5) * 2.6, wide * 0.6, force * 0.6, seed + 31 + k * 13L, 1, way, n / 2);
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

    /** Le coup tombe tout pres (ou monte du sol) : le meme battement, un trait plus fin et mieux casse. */
    public static void near(Canvas c, long seed, double age, double x, double y, double z, double tall, double leanX, double leanZ, double half, boolean rises,
                            float r, float g, float b, double force) {
        if (age < 0 || age > STRIKE) {
            return;
        }
        double full = beat(age, seed);
        double lead = age < 0.09 ? age / 0.09 : 2;
        double trunk = (full + 0.16 * Math.exp(-age * 4)) * force;
        double twig = Math.exp(-Math.max(0, age - 0.09) * 9) * force;
        for (Line line : KNOWN.computeIfAbsent(seed * 2 + (rises ? 1 : 0) ^ 0x5DEECE66DL, s -> close(seed, rises))) {
            double k = lead <= 1 ? 0.40 * force : line.trunk ? trunk : twig;
            draw(c, line, x, y, z, tall, tall, leanX, leanZ, 1, 0, half, lead, 0, k, r, g, b);
        }
    }

    /** Un arc d'un point a l'autre, par des points donnes : l'electricite qui court au sol. Le dernier point s'allume quand « lead » vaut 1. */
    public static void arc(Canvas c, double[] points, double half, double lead, float r, float g, float b, double force) {
        int n = points.length / 3 - 1;
        double[] when = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            when[i] = i / (double) n;
        }
        draw(c, new Line(points, when, 1, 1, false), 0, 0, 0, 1, 1, 0, 0, 1, 0, half, lead, 0, force, r, g, b);
    }

    private static final double[] SPOT = new double[3 * 256];
    /** Le bord du ruban au depart et a l'arrivee de chaque troncon. */
    private static final double[] FROM = new double[3 * 256];
    private static final double[] TO = new double[3 * 256];

    /**
     * Un trait : un ruban tourne vers l'oeil ; un coeur blanc, et sa teinte autour. Aux coudes ordinaires les deux troncons partagent leur
     * bord (pas de couture) ; la ou le trait revient sur lui-meme -- vu d'en dessous, un tronc le fait sans cesse -- chacun garde le sien :
     * un bord partage s'y croisait en noeud.
     */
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
        for (int i = 0; i < n; i++) {
            int p = i * 3;
            double tx = SPOT[p + 3] - SPOT[p];
            double ty = SPOT[p + 4] - SPOT[p + 1];
            double tz = SPOT[p + 5] - SPOT[p + 2];
            double mx = (SPOT[p] + SPOT[p + 3]) / 2 - c.ex;
            double my = (SPOT[p + 1] + SPOT[p + 4]) / 2 - c.ey;
            double mz = (SPOT[p + 2] + SPOT[p + 5]) / 2 - c.ez;
            double sx = ty * mz - tz * my;
            double sy = tz * mx - tx * mz;
            double sz = tx * my - ty * mx;
            double k = Math.max(1.0e-9, Math.sqrt(sx * sx + sy * sy + sz * sz));
            FROM[p] = TO[p] = sx / k;
            FROM[p + 1] = TO[p + 1] = sy / k;
            FROM[p + 2] = TO[p + 2] = sz / k;
            if (i > 0) {
                double same = TO[p - 3] * FROM[p] + TO[p - 2] * FROM[p + 1] + TO[p - 1] * FROM[p + 2];
                if (same > 0.15) {
                    double long2 = Math.sqrt(2 + 2 * same);
                    double reach = 1 / Math.max(0.72, long2 / 2) / long2;      // le bord commun s'allonge dans le coude, sans devenir une pointe
                    for (int j = 0; j < 3; j++) {
                        TO[p - 3 + j] = FROM[p + j] = (TO[p - 3 + j] + FROM[p + j]) * reach;
                    }
                }
            }
        }
        float u = (Canvas.GLOW.u0() + Canvas.GLOW.u1()) / 2;
        double before = light(line, 0, n, lead, trail, force);
        for (int i = 0; i < n; i++) {
            double after = light(line, i + 1, n, lead, trail, force);
            if (before > 0.004 || after > 0.004) {
                double away = Math.sqrt(sq(SPOT[i * 3] - c.ex) + sq(SPOT[i * 3 + 1] - c.ey) + sq(SPOT[i * 3 + 2] - c.ez));
                // jamais plus fin qu'un pixel : de loin il scintillait en pointilles
                double w = Math.max(Math.min(half * line.wide, away * (line.trunk ? 0.020 : 0.0042)), away * 0.00085);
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
        c.quad(Canvas.FRONT, SPOT[p] - FROM[p] * w, SPOT[p + 1] - FROM[p + 1] * w, SPOT[p + 2] - FROM[p + 2] * w,
                SPOT[q] - TO[p] * w, SPOT[q + 1] - TO[p + 1] * w, SPOT[q + 2] - TO[p + 2] * w,
                SPOT[q] + TO[p] * w, SPOT[q + 1] + TO[p + 1] * w, SPOT[q + 2] + TO[p + 2] * w,
                SPOT[p] + FROM[p] * w, SPOT[p + 1] + FROM[p + 1] * w, SPOT[p + 2] + FROM[p + 2] * w,
                u, Canvas.GLOW.v0(), u, Canvas.GLOW.v1(), r, g, b, Math.min(1, a0), r, g, b, Math.min(1, a1));
    }
}
