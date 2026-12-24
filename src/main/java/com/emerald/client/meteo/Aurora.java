package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Drift;
import com.emerald.client.arena.Mood;
import com.emerald.client.arena.Phenomenon;

import static com.emerald.client.arena.Canvas.smooth;

/**
 * L'AURORE (cahier §134) : des rideaux de lumiere dresses dans tout le ciel, une nuit claire et glacee. Toutes les quarante secondes ils
 * s'eveillent : une vague court dans leurs plis, et la neige du sol en prend la couleur.
 */
public final class Aurora implements Phenomenon {

    static final double[] MOON = Tear.norm(-0.62, 0.52, 0.42);
    private static final double CALM = 41;

    /** L'eveil, de 0 a 1 : une montee vive, une longue retombee. */
    public static double surge(double time) {
        double t = time % CALM / CALM;
        return smooth(0.52, 0.60, t) * (1 - smooth(0.66, 0.98, t));
    }

    private final Drift drift = new Drift();

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        Mood m = c.mood;
        double in = smooth(0.0, 0.40, grow) * (1 - smooth(0.45, 1.0, fall));
        double lit = smooth(0.20, 1.0, grow) * (1 - smooth(0.0, 0.8, fall));
        double surge = surge(time);
        m.inside *= in;
        m.paint = "aurore";
        m.fine = true;
        m.knob(0, lit * (0.85 + 0.12 * Math.sin(time * 0.21) + 0.65 * surge), surge, 0.10 + 0.10 * surge, 1);
        m.knob(1, MOON[0], MOON[1], MOON[2], in);
        this.drift.frost(c, time, in * m.inside * m.home, 0.62F, 1.35F, 1.25F);

        Mood.set(m.fog, 0.070, 0.135, 0.205);
        m.thick = 0.0008F;
        m.hazeFrom = 40;
        m.skyFrom = 300;
        m.skyTo = 1600;
        m.shutFrom = 1600;
        m.shutTo = 5600;
        m.shut = 0.75F;
        Mood.set(m.mist, 0.150, 0.260, 0.330);
        m.mistK = 0.50F;
        m.mistTop = 6;
        m.mistBase = (float) Math.min(62, c.ground - 14);
        m.exposure = 1.10F;
        m.saturation = 0.84F;
        m.contrast = 1.04F;
        m.vignette = 0.24F;
        Mood.set(m.tint, 0.88, 1.00, 1.08);
        // la lumiere des rideaux tombe de haut, et change avec eux
        double k = lit * (0.20 + 0.05 * Math.sin(time * 0.21) + 0.26 * surge);
        double w = 0.5 + 0.5 * Math.sin(time * 0.13);
        Mood.set(m.keyAt, 0.22, 0.95, -0.20);
        Mood.set(m.key, k * (0.22 + 0.25 * w * w + 0.30 * surge), k * (0.95 - 0.25 * w), k * (0.66 + 0.34 * w));
    }
}
