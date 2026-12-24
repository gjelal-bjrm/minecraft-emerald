package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Drift;
import com.emerald.client.arena.Mood;
import com.emerald.client.arena.Phenomenon;

import static com.emerald.client.arena.Canvas.smooth;

/**
 * LA DECHIRURE (cahier §134) : le ciel s'est brise comme une vitre, un autre ciel parait derriere, et la terre y monte.
 */
public final class Tear implements Phenomenon {

    /** Ou elle est : assez haute pour ecraser le paysage, assez basse pour tenir dans l'image de qui regarde devant lui. */
    static final double[] AT = norm(0.12, 0.56, -0.82);

    static double[] norm(double x, double y, double z) {
        double n = Math.sqrt(x * x + y * y + z * z);
        return new double[]{x / n, y / n, z / n};
    }

    private final Drift drift = new Drift();

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        Mood m = c.mood;
        double open = smooth(0.25, 1.0, grow) * (1 - smooth(0.0, 0.55, fall));
        double crack = smooth(0.0, 0.45, grow) * (1 - smooth(0.35, 1.0, fall));
        double beat = Math.pow(0.5 + 0.5 * Math.sin(time * 0.42), 6);
        m.inside *= smooth(0.0, 0.25, grow) * (1 - smooth(0.6, 1.0, fall));
        this.drift.dust(c, time, 0.55 * m.inside * m.home, 0.5 * rage);
        m.paint = "dechirure";
        m.fine = true;
        m.knob(0, AT[0], AT[1], AT[2], open);
        m.knob(1, 1.0, crack, beat, rage);
        m.knob(2, 0.86, 0.34, -0.10, 0);
        Mood.set(m.fog, 0.27, 0.13, 0.40);
        m.thick = 0.0011F;
        m.hazeFrom = 40;
        m.skyFrom = 160;
        m.skyTo = 900;
        m.shutFrom = 3000;
        m.shutTo = 9000;
        m.shut = 0.8F;
        Mood.set(m.mist, 0.36, 0.17, 0.58);
        m.mistK = 0.55F;
        m.mistTop = 7;
        m.mistBase = (float) Math.min(62, c.ground - 14);
        m.exposure = 0.92F;
        m.saturation = 0.82F;
        m.contrast = 1.06F;
        m.vignette = 0.30F;
        Mood.set(m.tint, 0.97, 0.90, 1.12);
        Mood.set(m.keyAt, AT[0], AT[1], AT[2]);
        double k = 0.34 * open * (1 + 0.35 * beat);
        Mood.set(m.key, 0.62 * k, 0.40 * k, 1.05 * k);
        Mood.set(m.shaftAt, AT[0], AT[1], AT[2]);
        Mood.set(m.shaft, 0.60 * open, 0.36 * open, 0.98 * open);
        m.lampReach = 1500;
    }
}
