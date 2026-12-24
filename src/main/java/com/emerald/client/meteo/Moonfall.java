package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Drift;
import com.emerald.client.arena.Mood;
import com.emerald.client.arena.Phenomenon;

import java.util.ArrayList;
import java.util.List;

import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.lerp;
import static com.emerald.client.arena.Canvas.smooth;

/**
 * LES METEORES (cahier §134) : la lune s'est brisee, et ses morceaux tombent. Au loin, partout, des trainees de feu ; de temps en
 * temps un gros bloc passe au-dessus du pays, l'eclaire en passant, et creve l'horizon.
 */
public final class Moonfall implements Phenomenon {

    static final double[] MOON = Tear.norm(0.80, 0.385, 0.16);
    private static final double[] SUN = Tear.norm(-0.86, 0.20, 0.36);
    private static final double SIZE = 0.235;

    /** Une chute : quand elle part, combien de temps elle dure, d'ou, vers ou, sa taille. */
    public record Fall(double born, long seed, boolean big, double[] from, double[] to, double life, double size) {
    }

    private static final double[] EVERY = {0.75, 10.5};

    /** Les chutes parties entre ces deux instants, les memes pour tous ; les lieux sont donnes autour de l'oeil. */
    public static List<Fall> between(double from, double to) {
        List<Fall> some = new ArrayList<>();
        for (int kind = 0; kind < 2; kind++) {
            double every = EVERY[kind];
            for (long i = (long) Math.floor(from / every); i <= (long) Math.floor(to / every); i++) {
                long seed = i * 8443 + kind * 91331L + 5;
                double born = (i + 0.8 * hash(1, seed)) * every;
                if (born >= from && born < to) {
                    boolean big = kind == 1;
                    double turn = hash(2, seed) * Math.PI * 2;
                    double far = big ? 620 + 380 * hash(3, seed) : 800 + 1300 * hash(3, seed);
                    double[] end = {Math.cos(turn) * far, -90, Math.sin(turn) * far};
                    // elles viennent toutes de la lune : leurs trainees s'ouvrent en eventail
                    double back = big ? 2100 : 1500 + 600 * hash(4, seed);
                    double[] start = {end[0] + MOON[0] * back, end[1] + 90 + MOON[1] * back, end[2] + MOON[2] * back};
                    some.add(new Fall(born, seed, big, start, end, big ? 3.6 : 1.5 + 0.9 * hash(5, seed), big ? 15 : 2.0 + 3.6 * hash(6, seed) * hash(6, seed)));
                }
            }
        }
        return some;
    }

    private final Drift drift = new Drift();

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        Mood m = c.mood;
        double in = smooth(0.0, 0.35, grow) * (1 - smooth(0.40, 1.0, fall));
        double open = smooth(0.30, 0.85, grow);
        double beat = Math.pow(0.5 + 0.5 * Math.sin(time * 0.9), 3);
        m.inside *= in;
        m.paint = "meteores";
        m.fine = true;
        this.drift.embers(c, time, 0.62 * in * m.inside * m.home, 0);
        m.knob(0, MOON[0], MOON[1], MOON[2], SIZE);
        m.knob(1, open, beat, smooth(0.35, 1.0, grow), smooth(0.05, 0.6, grow));
        m.knob(2, -0.10, -0.80, 0.59, 0);
        m.knob(3, SUN[0], SUN[1], SUN[2], smooth(0.05, 0.30, grow) * (1 - smooth(0.3, 0.9, fall)));

        Mood.set(m.fog, 0.36, 0.145, 0.080);
        m.thick = 0.0008F;
        m.hazeFrom = 40;
        m.skyFrom = 260;
        m.skyTo = 1300;
        m.shutFrom = 900;
        m.shutTo = 4000;
        m.shut = 0.75F;
        Mood.set(m.mist, 0.42, 0.18, 0.10);
        m.mistK = 0.42F;
        m.mistTop = 9;
        m.mistBase = (float) Math.min(62, c.ground - 14);
        m.exposure = 1.04F;
        m.saturation = 0.88F;
        m.contrast = 1.08F;
        m.vignette = 0.30F;
        Mood.set(m.tint, 1.05, 0.96, 0.92);
        Mood.set(m.shade, 1.08, 0.94, 0.94);
        // la lune ouverte eclaire le pays, d'une lumiere de forge
        double glow = 0.17 * in * open * (0.85 + 0.25 * beat);
        double[] key = {glow, glow * 0.50, glow * 0.24};
        double[] at = MOON.clone();
        m.lampReach = 1500;

        double flash = 0;
        for (Fall f : between(time - 12.0, time)) {
            double age = time - f.born();
            double t = age / f.life();
            if (t < 1.0) {
                trail(c, f, t, age, in);
                if (f.big()) {
                    // elle eclaire en passant, plus fort en descendant
                    double k = in * smooth(0.25, 0.95, t) * 0.95;
                    double x = lerp(t, f.from()[0], f.to()[0]);
                    double y = lerp(t, f.from()[1], f.to()[1]);
                    double z = lerp(t, f.from()[2], f.to()[2]);
                    double n = Math.sqrt(x * x + y * y + z * z);
                    k *= 700 / (300 + n);
                    key[0] += 1.25 * k;
                    key[1] += 0.66 * k;
                    key[2] += 0.28 * k;
                    if (k > glow) {
                        at = new double[]{x / n, Math.max(0.18, y / n), z / n};
                    }
                }
                continue;
            }
            double after = age - f.life();
            hit(c, f, after, in);
            if (f.big()) {
                double k = Math.exp(-after * 2.4) * in;
                flash += 0.16 * k;
                key[0] += 1.9 * k;
                key[1] += 1.0 * k;
                key[2] += 0.42 * k;
                if (k > 0.2) {
                    double n = Math.hypot(f.to()[0], f.to()[2]);
                    at = new double[]{f.to()[0] / n * 0.93, 0.36, f.to()[2] / n * 0.93};
                }
            }
        }
        Mood.set(m.keyAt, at[0], at[1], at[2]);
        Mood.set(m.key, key[0], key[1], key[2]);
        Mood.set(m.flash, flash, flash * 0.55, flash * 0.25);
    }

    /** La trainee : un coeur blanc, une gaine de feu, puis la fumee qui reste. */
    private static void trail(Canvas c, Fall f, double t, double age, double in) {
        double[] a = f.from();
        double[] b = f.to();
        double k = in * smooth(0.0, 0.12, t);
        double lead = t;
        double len = f.big() ? 0.34 : 0.26;
        double x = c.ex + lerp(lead, a[0], b[0]);
        double y = c.ey + lerp(lead, a[1], b[1]);
        double z = c.ez + lerp(lead, a[2], b[2]);
        double tail = Math.max(0, lead - len);
        double px = c.ex + lerp(tail, a[0], b[0]);
        double py = c.ey + lerp(tail, a[1], b[1]);
        double pz = c.ez + lerp(tail, a[2], b[2]);
        double w = f.size();
        c.strip(Canvas.FRONT, Canvas.GLOW, px, py, pz, x, y, z, w * 0.2, w * 1.9, 0.95F, 0.24F, 0.05F, 0F, 1.10F, 0.36F, 0.08F, (float) (0.60 * k));
        double mid = Math.max(0, lead - len * 0.45);
        c.strip(Canvas.FRONT, Canvas.GLOW, c.ex + lerp(mid, a[0], b[0]), c.ey + lerp(mid, a[1], b[1]), c.ez + lerp(mid, a[2], b[2]), x, y, z,
                w * 0.12, w * 0.75, 1.8F, 0.8F, 0.25F, 0F, 3.4F, 2.4F, 1.3F, (float) k);
        c.glow(Canvas.FRONT, x, y, z, w * 4.2, 1.15F, 0.44F, 0.12F, (float) (0.55 * k));
        c.glow(Canvas.FRONT, x, y, z, w * 1.25, 3.6F, 2.7F, 1.6F, (float) k);
        if (!f.big()) {
            return;
        }
        // la fumee du gros : elle reste ou il est passe
        for (int i = 0; i < 26; i++) {
            double s = lead - i * 0.024;
            if (s < 0.02) {
                break;
            }
            double old = i / 26.0;
            double jx = (hash(i, f.seed()) - 0.5) * w * 2.2 * old;
            double jy = (hash(i, f.seed() + 1) - 0.5) * w * 2.2 * old;
            c.puff(i < 6 ? Canvas.HOT : Canvas.ASH, i, c.ex + lerp(s, a[0], b[0]) + jx, c.ey + lerp(s, a[1], b[1]) + jy, c.ez + lerp(s, a[2], b[2]),
                    w * (1.0 + 3.0 * old), 1, hash(i, f.seed() + 2) * 6.28, 0.34F, 0.22F, 0.18F, (float) (0.55 * k * (1 - old)));
        }
    }

    /** L'impact : un eclat derriere les collines, puis une colonne qui monte et s'etale. */
    private static void hit(Canvas c, Fall f, double after, double in) {
        double x = c.ex + f.to()[0];
        double z = c.ez + f.to()[2];
        double y = c.ground - 22;
        double w = f.size();
        double k = Math.exp(-after * (f.big() ? 1.9 : 4.5)) * in;
        if (k > 0.01) {
            c.glow(Canvas.FRONT, x, y + w * 3, z, w * (9 + 12 * Math.min(1, after * 3)), 1.8F, 0.80F, 0.26F, (float) (0.85 * k));
            c.lamp(x, y + w * 4, z, f.big() ? 420 : 150, (float) (2.6 * k), (float) (1.25 * k), (float) (0.45 * k));
        }
        if (!f.big() || after > 8.4) {
            return;
        }
        double rise = 1 - Math.exp(-after * 0.75);
        double fade = smooth(8.4, 4.0, after) * in;
        for (int i = 0; i < 30; i++) {
            double s = i / 30.0;
            double up = rise * (40 + 250 * s);
            double wide = 18 + 52 * rise * (0.35 + smooth(0.55, 1.0, s) * 1.35);
            double turn = hash(i, f.seed() + 7) * Math.PI * 2 + after * 0.10;
            double off = wide * 0.55 * hash(i, f.seed() + 8);
            double heat = Math.exp(-after * 0.8) * (1.1 - s * 0.5);
            c.puff(heat > 0.45 ? Canvas.HOT : Canvas.ASH, i, x + Math.cos(turn) * off, y + up, z + Math.sin(turn) * off, wide, 1, turn + after * 0.05,
                    (float) (0.30 + 0.9 * heat), (float) (0.17 + 0.42 * heat), (float) (0.13 + 0.12 * heat), (float) (0.80 * fade * smooth(0, 0.4, after)));
        }
    }
}
