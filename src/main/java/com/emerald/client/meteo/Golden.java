package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Drift;
import com.emerald.client.arena.Mood;
import com.emerald.client.arena.Phenomenon;

import static com.emerald.client.arena.Canvas.smooth;

/**
 * L'HEURE DOREE (cahier §134) : un grand soleil bas, des nuages bordes d'or, et la lumiere qui tombe entre eux en colonnes. La plus
 * douce de toutes : rien n'y bouge vite.
 */
public final class Golden implements Phenomenon {

    private final Drift drift = new Drift();

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        Mood m = c.mood;
        double in = smooth(0.0, 0.70, grow) * (1 - smooth(0.20, 1.0, fall));
        m.inside *= in;
        m.paint = "doree";
        m.fine = true;
        double[] s = Tear.norm(c.trueX, Math.max(0.10, c.trueY), c.trueZ);
        double k = smooth(0.25, 1.0, grow) * (1 - 0.6 * fall);
        m.knob(0, s[0], s[1], s[2], k);
        m.knob(1, -0.02, k, 0, 0);
        this.drift.gold(c, time, k * m.inside * m.home, 0);

        Mood.set(m.fog, 0.92, 0.68, 0.42);
        m.thick = 0.0004F;
        m.hazeFrom = 60;
        m.skyFrom = 260;
        m.skyTo = 1700;
        m.shutFrom = 1800;
        m.shutTo = 7000;
        m.shut = 0.70F;
        Mood.set(m.mist, 1.00, 0.76, 0.46);
        m.mistK = 0.22F;
        m.mistTop = 8;
        m.mistBase = (float) Math.min(62, c.ground - 14);
        m.exposure = 1.02F;
        m.saturation = 1.04F;
        m.contrast = 1.04F;
        m.vignette = 0.20F;
        Mood.set(m.tint, 1.06, 1.00, 0.91);
        Mood.set(m.shade, 1.02, 0.98, 1.00);
        Mood.set(m.shaftAt, s[0], s[1], s[2]);
        Mood.set(m.shaft, 0.98 * k, 0.66 * k, 0.28 * k);
        Mood.set(m.keyAt, s[0], s[1], s[2]);
        Mood.set(m.key, 0.13 * k, 0.085 * k, 0.03 * k);
    }
}
