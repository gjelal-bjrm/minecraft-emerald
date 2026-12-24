package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Mood;
import com.emerald.client.arena.Phenomenon;

import java.util.ArrayList;
import java.util.List;

import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.smooth;

/**
 * LA NUIT D'ARCENCIUM (cahier §134) : la voie lactee et ses cinq couleurs au-dessus, et tout autour du pays des orages hauts comme
 * des montagnes, chacun eclaire de l'interieur par la sienne. De leur flanc partent des eclairs geants, jusque dans la campagne.
 */
public final class Night implements Phenomenon {

    /** Rouge, bleu, jaune, rose, vert : les couleurs des vrais eclairs de cette nuit, plus profondes pour rester teintees en brillant. */
    static final float[][] HUES = {
            {1.60F, 0.22F, 0.26F},
            {0.26F, 0.62F, 1.90F},
            {1.65F, 1.05F, 0.22F},
            {1.55F, 0.32F, 1.25F},
            {0.26F, 1.45F, 0.52F},
    };

    /** Les orages : l'angle, la distance, le rayon, le sommet, la couleur ; du plus proche au plus lointain. */
    private static final double[][] STORMS = {
            {0.10, 1480, 450, 1150, 3},
            {-2.40, 1620, 480, 1230, 1},
            {2.32, 1780, 430, 1120, 2},
            {-1.20, 1900, 520, 1330, 4},
            {1.26, 2050, 500, 1300, 0},
    };

    public record Flash(double born, long seed, int storm, int kind) {
    }

    public static final int SHEET = 0;
    public static final int STRIKE = 1;
    public static final int CRAWL = 2;
    public static final int FALL = 3;
    private static final double[] EVERY = {0.34, 3.6, 11.0, 1.7};

    /** Les eclairs partis entre ces deux instants, les memes pour tous. */
    public static List<Flash> between(double from, double to) {
        List<Flash> some = new ArrayList<>();
        for (int kind = 0; kind < 4; kind++) {
            double every = EVERY[kind];
            for (long i = (long) Math.floor(from / every); i <= (long) Math.floor(to / every); i++) {
                long seed = i * 6427 + kind * 51341L + 77;
                double born = (i + 0.8 * hash(1, seed)) * every;
                if (born >= from && born < to) {
                    // les lueurs passent d'un orage a l'autre, chacun son tour
                    int storm = kind == SHEET ? (int) Math.floorMod(i * 2 + (hash(9, seed) < 0.25 ? 1 : 0), (long) STORMS.length) : (int) (hash(2, seed) * STORMS.length);
                    some.add(new Flash(born, seed, storm, kind));
                }
            }
        }
        return some;
    }

    /** Ou cet eclair touche la campagne, autour de l'oeil : loin de son orage. */
    public static double[] foot(Flash f) {
        double side = STORMS[f.storm()][0] + (hash(3, f.seed()) - 0.5) * 0.62;
        double far = 420 + 520 * hash(4, f.seed());
        return new double[]{Math.cos(side) * far, Math.sin(side) * far, side, far};
    }

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        Mood m = c.mood;
        double in = smooth(0.0, 0.35, grow) * (1 - smooth(0.35, 1.0, fall));
        double tall = smooth(0.05, 1.0, grow) * (1 - 0.6 * smooth(0.0, 1.0, fall));
        double foot = Math.max(60, 165 - 0.5 * Math.max(0, c.ey - 90));
        m.inside *= in;
        m.paint = "nuit";
        for (int i = 0; i < STORMS.length; i++) {
            double[] s = STORMS[i];
            m.knob(i, Math.cos(s[0]) * s[1], Math.sin(s[0]) * s[1], s[2] * (0.55 + 0.45 * tall), foot + 60 + (s[3] - foot - 60) * tall);
        }
        // une braise couve dans chacun, et respire
        double[] ember = new double[5];
        for (int i = 0; i < 5; i++) {
            ember[i] = in * (0.34 + 0.16 * Math.sin(time * (0.55 + 0.11 * i) + i * 2.1));
        }
        m.fine = true;
        m.knob(5, ember[0], ember[1], ember[2], ember[3]);
        m.knob(6, foot, smooth(0.25, 0.95, grow) * (1 - fall), ember[4], 0);
        m.knob(7, 0.50, 0.60, -0.62, 0.50);

        Mood.set(m.fog, 0.050, 0.070, 0.150);
        m.thick = 0.0010F;
        m.hazeFrom = 40;
        m.skyFrom = 300;
        m.skyTo = 1600;
        m.shutFrom = 1400;
        m.shutTo = 5200;
        m.shut = 0.8F;
        Mood.set(m.mist, 0.085, 0.120, 0.230);
        m.mistK = 0.50F;
        m.mistTop = 7;
        m.mistBase = (float) Math.min(62, c.ground - 14);
        m.exposure = 1.04F;
        m.saturation = 0.90F;
        m.contrast = 1.06F;
        m.vignette = 0.30F;
        Mood.set(m.tint, 0.93, 0.96, 1.12);
        m.rain = (float) (0.15 * in);
        m.rainFall = 19;
        m.rainX = 1.6F;
        m.rainZ = -0.9F;
        m.rainPrism = 0.34F;
        Mood.set(m.rainTint, 0.46, 0.56, 0.78);
        m.lampReach = 1900;

        double key = 0;
        double flash = 0;
        float[] tint = HUES[1];
        for (Flash f : between(time - 2.0, time)) {
            double age = time - f.born();
            double[] s = STORMS[f.storm()];
            float[] hue = HUES[(int) s[4]];
            double ax = Math.cos(s[0]) * s[1];
            double az = Math.sin(s[0]) * s[1];
            double top = foot + 60 + (s[3] - foot - 60) * tall;
            switch (f.kind()) {
                case SHEET -> {
                    double k = Lightning.beat(age + 0.05, f.seed()) * (0.45 + 0.9 * hash(6, f.seed())) * in;
                    double turn = hash(3, f.seed()) * Math.PI * 2;
                    double off = s[2] * 0.42 * hash(4, f.seed());
                    c.lamp(c.ex + ax + Math.cos(turn) * off, c.ey + foot + (top - foot) * (0.12 + 0.72 * hash(5, f.seed())), c.ez + az + Math.sin(turn) * off,
                            260 + 240 * hash(8, f.seed()), (float) (hue[0] * k), (float) (hue[1] * k), (float) (hue[2] * k));
                }
                case STRIKE -> {
                    // il sort du flanc de l'orage et vient frapper loin de lui, dans la campagne
                    double k = Lightning.beat(age, f.seed());
                    double[] at = foot(f);
                    double x = at[0];
                    double z = at[1];
                    double side = at[2];
                    double far = at[3];
                    double low = c.ground - 80;
                    double up = c.ey + foot + (top - foot) * (0.34 + 0.28 * hash(5, f.seed())) - low;
                    double fx = ax - Math.cos(s[0]) * s[2] * 0.55;
                    double fz = az - Math.sin(s[0]) * s[2] * 0.55;
                    Lightning.strike(c, f.seed(), age, c.ex + x, low, c.ez + z, up, (fx - x) / up, (fz - z) / up, 1.7, hue[0], hue[1], hue[2], in);
                    c.lamp(c.ex + fx, low + up, c.ez + fz, 420, (float) (hue[0] * 2.0 * k * in), (float) (hue[1] * 2.0 * k * in), (float) (hue[2] * 2.0 * k * in));
                    c.lamp(c.ex + x, low + 190, c.ez + z, 300, (float) (hue[0] * 1.3 * k * in), (float) (hue[1] * 1.3 * k * in), (float) (hue[2] * 1.3 * k * in));
                    double lit = k * in * 520 / (260 + far);
                    if (lit > key) {
                        key = lit;
                        tint = hue;
                        Mood.set(m.keyAt, Math.cos(side) * 0.86, 0.51, Math.sin(side) * 0.86);
                    }
                    flash += k * 0.035 * in;
                }
                case FALL -> {
                    // une etoile filante : une tete, une trainee qui s'eteint
                    double t = age / (0.55 + 0.5 * hash(3, f.seed()));
                    if (t < 1.35) {
                        double turn = hash(4, f.seed()) * Math.PI * 2;
                        double lift = 0.42 + 0.55 * hash(5, f.seed());
                        double way = turn + Math.PI / 2 + (hash(6, f.seed()) - 0.5) * 1.4;
                        double run = 380 + 420 * hash(7, f.seed());
                        double hx = c.ex + Math.cos(turn) * 1400 * Math.cos(lift);
                        double hy = c.ey + 1400 * Math.sin(lift);
                        double hz = c.ez + Math.sin(turn) * 1400 * Math.cos(lift);
                        double a = Math.min(1, t);
                        double b = Math.max(0, t - 0.35);
                        double dim = Math.sin(Math.PI * Math.min(1, t / 1.35)) * in;
                        c.strip(Canvas.BACK, Canvas.GLOW, hx + Math.cos(way) * run * b, hy - run * 0.42 * b, hz + Math.sin(way) * run * b,
                                hx + Math.cos(way) * run * a, hy - run * 0.42 * a, hz + Math.sin(way) * run * a, 0.6, 3.4,
                                hue[0] * 0.8F, hue[1] * 0.8F, hue[2] * 0.8F, 0F, 1.4F + hue[0], 1.4F + hue[1], 1.4F + hue[2], (float) dim);
                    }
                }
                default -> {
                    // d'une enclume a l'autre, a travers la voie lactee
                    int next = (f.storm() + 2 + (int) (hash(7, f.seed()) * 3)) % STORMS.length;
                    double[] o = STORMS[next];
                    double high = c.ey + 760;
                    double x = ax * 0.55;
                    double z = az * 0.55;
                    double dx = Math.cos(o[0]) * o[1] * 0.55 - x;
                    double dz = Math.sin(o[0]) * o[1] * 0.55 - z;
                    double far = Math.hypot(dx, dz);
                    Lightning.crawl(c, f.seed(), age, c.ex + x, high, c.ez + z, far, dx / far, dz / far, 1.6, hue[0], hue[1], hue[2], in);
                    flash += (age > 1.08 ? Math.exp(-(age - 1.08) * 6.5) : 0) * 0.03 * in;
                }
            }
        }
        // entre deux eclairs, la voie lactee eclaire : on y voit
        double calm = 0.17 * in * (1 - Math.min(1, key));
        Mood.set(m.key, tint[0] * 0.62 * key + 0.50 * calm, tint[1] * 0.62 * key + 0.62 * calm, tint[2] * 0.62 * key + 1.05 * calm);
        if (key < 0.02) {
            Mood.set(m.keyAt, 0.36, 0.78, 0.51);
        }
        Mood.set(m.flash, tint[0] * flash, tint[1] * flash, tint[2] * flash);
    }
}
