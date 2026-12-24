package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Mood;
import com.emerald.client.arena.Phenomenon;

import java.util.ArrayList;
import java.util.List;

import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.smooth;

/**
 * L'ORAGE (cahier §134) : une tempete geante qui tourne au-dessus du pays, eclairee de l'interieur. La foudre frappe sous son coeur,
 * et rampe d'un bord a l'autre du plafond.
 */
public final class Storm implements Phenomenon {

    /** Son coeur : vers ou, a combien de blocs, et son rayon. */
    private static final double[] TO = {0.86, 0.51};
    private static final double FAR = 1040;
    private static final double WIDE = 900;

    /** Un eclair : quand il part, sa graine, et de quelle sorte. */
    public record Flash(double born, long seed, int kind, double x, double z) {
    }

    public static final int SHEET = 0;
    public static final int STRIKE = 1;
    public static final int CRAWL = 2;

    /** Combien de secondes entre deux, par sorte. */
    private static final double[] EVERY = {1.15, 4.3, 8.5};

    /** Les eclairs partis entre ces deux instants : les memes pour tous, sans rien envoyer. */
    public static List<Flash> between(double from, double to) {
        List<Flash> some = new ArrayList<>();
        for (int kind = 0; kind < 3; kind++) {
            double every = EVERY[kind];
            for (long i = (long) Math.floor(from / every); i <= (long) Math.floor(to / every); i++) {
                long seed = i * 7919 + kind * 104729L;
                double born = (i + 0.85 * hash(1, seed)) * every;
                if (born >= from && born < to) {
                    double turn = hash(2, seed) * Math.PI * 2;
                    double far = kind == CRAWL ? 0 : WIDE * (kind == SHEET ? 0.95 : 0.80) * Math.sqrt(hash(3, seed));
                    double x = TO[0] * FAR + Math.cos(turn) * far;
                    double z = TO[1] * FAR + Math.sin(turn) * far;
                    if (kind == STRIKE && hash(4, seed) < 0.45) {
                        // pres d'un coup sur deux tombe ailleurs, tout autour du pays, et plus pres
                        x = Math.cos(turn) * (340 + 420 * hash(5, seed));
                        z = Math.sin(turn) * (340 + 420 * hash(5, seed));
                    }
                    if (kind == CRAWL) {
                        x = Math.cos(turn) * 420 * hash(5, seed);
                        z = Math.sin(turn) * 420 * hash(5, seed);
                    }
                    some.add(new Flash(born, seed, kind, x, z));
                }
            }
        }
        return some;
    }

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        Mood m = c.mood;
        double in = smooth(0.0, 0.40, grow) * (1 - smooth(0.25, 1.0, fall));
        m.inside *= in;
        double high = Math.max(170, 335 - 0.5 * Math.max(0, c.ey - 90));
        double reach = 700 + 3300 * smooth(0.05, 1.0, grow);
        double wind = Math.atan2(TO[1], TO[0]);
        m.paint = "orage";
        m.knob(0, TO[0] * FAR, TO[1] * FAR, WIDE, high);
        m.knob(1, time * 0.040 % (Math.PI * 2), 1.0, reach, wind);

        Mood.set(m.fog, 0.145, 0.190, 0.215);
        m.thick = 0.0009F;
        m.hazeFrom = 30;
        m.skyFrom = 260;
        m.skyTo = 1500;
        m.shutFrom = 900;
        m.shutTo = 4200;
        m.shut = 0.75F;
        Mood.set(m.mist, 0.20, 0.26, 0.28);
        m.mistK = 0.45F;
        m.mistTop = 9;
        m.mistBase = (float) Math.min(62, c.ground - 14);
        m.exposure = 0.88F;
        m.saturation = 0.74F;
        m.contrast = 1.10F;
        m.vignette = 0.34F;
        Mood.set(m.tint, 0.92, 1.00, 1.05);
        Mood.set(m.shade, 0.88, 1.00, 1.08);
        m.rain = (float) (0.30 * in);
        m.rainFall = 33;
        m.rainX = (float) (TO[0] * -13);
        m.rainZ = (float) (TO[1] * -13);
        Mood.set(m.rainTint, 0.52, 0.62, 0.70);
        m.lampReach = 1600;

        double near = 0;
        double key = 0;
        for (Flash f : between(time - 2.0, time)) {
            double age = time - f.born();
            double x = c.ex + f.x();
            double z = c.ez + f.z();
            switch (f.kind()) {
                case SHEET -> {
                    double k = Lightning.beat(age + 0.05, f.seed()) * (0.35 + 0.9 * hash(6, f.seed())) * in;
                    c.lamp(x, c.ey + high * (0.75 + 0.5 * hash(7, f.seed())), z, 240 + 260 * hash(8, f.seed()), (float) (0.72 * k), (float) (0.58 * k), (float) (1.25 * k));
                }
                case STRIKE -> {
                    double k = Lightning.beat(age, f.seed());
                    // il part du nuage -- bas sous le coeur, haut ailleurs -- et finit dans le sol, meme au fond d'une vallee
                    double foot = c.ground - 80;
                    double from = Math.hypot(f.x() - TO[0] * FAR, f.z() - TO[1] * FAR) / WIDE;
                    double tall = c.ey + high * (0.36 + 0.66 * smooth(0.10, 1.05, from)) + 16 - foot;
                    Lightning.strike(c, f.seed(), age, x, foot, z, tall, 0.10 * (hash(9, f.seed()) - 0.5), 0.10 * (hash(10, f.seed()) - 0.5), 1.5, 0.80F, 0.72F, 1.25F, in);
                    c.lamp(x, foot + tall + 6, z, 420, (float) (1.7 * k * in), (float) (1.45 * k * in), (float) (2.6 * k * in));
                    c.lamp(x, foot + tall * 0.42, z, 330, (float) (1.1 * k * in), (float) (0.95 * k * in), (float) (1.6 * k * in));
                    near += k * 0.05;
                    // et le pays s'allume du cote d'ou il vient
                    double far = Math.hypot(f.x(), f.z());
                    double lit = k * in * 520 / (260 + far);
                    if (lit > key) {
                        key = lit;
                        Mood.set(m.keyAt, f.x() / far * 0.88, 0.47, f.z() / far * 0.88);
                    }
                }
                default -> {
                    double turn = hash(11, f.seed()) * Math.PI * 2;
                    Lightning.crawl(c, f.seed(), age, x, c.ey + high * 0.97, z, 820, Math.cos(turn), Math.sin(turn), 1.5, 0.85F, 0.70F, 1.25F, in);
                    double lead = Math.min(1, age / 1.05);
                    double k = (0.75 * (1 - smooth(0.9, 1.25, age / 1.05)) + 1.3 * (age > 1.08 ? Math.exp(-(age - 1.08) * 6.5) : 0)) * in;
                    c.lamp(x + Math.cos(turn) * 480 * lead, c.ey + high * 1.02, z + Math.sin(turn) * 480 * lead, 330, (float) (0.62 * k), (float) (0.50 * k), (float) (1.05 * k));
                    near += (age > 1.08 ? Math.exp(-(age - 1.08) * 6.5) : 0) * 0.05;
                }
            }
        }
        Mood.set(m.key, 0.62 * key, 0.56 * key, 0.98 * key);
        Mood.set(m.flash, near * 0.85, near * 0.80, near * 1.2);
    }
}
