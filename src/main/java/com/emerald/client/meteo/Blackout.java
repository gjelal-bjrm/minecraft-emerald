package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Drift;
import com.emerald.client.arena.Mood;
import com.emerald.client.arena.Phenomenon;

import static com.emerald.client.arena.Canvas.smooth;

/**
 * L'ECLIPSE (cahier §134) : la lune carree s'est posee devant le soleil ; une couronne de sang, un horizon rouge tout autour du pays,
 * et une brume noire a hauteur de cheville. Quand une horreur approche, le ciel se retire (« rage »).
 */
public final class Blackout implements Phenomenon {

    /** Il se tient ou l'ancien soleil noir se tenait : vers le sud, a mi-ciel. */
    static final double[] AT = Tear.norm(-0.30, 0.405, -0.84);

    private final Drift drift = new Drift();

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        Mood m = c.mood;
        double in = smooth(0.0, 0.40, grow) * (1 - smooth(0.45, 1.0, fall));
        double cover = smooth(0.10, 0.90, grow);
        // un coeur : deux coups, un silence
        double beat = Math.pow(Math.max(0, Math.sin(time * 2.1)), 18) + 0.6 * Math.pow(Math.max(0, Math.sin(time * 2.1 - 0.75)), 18);
        m.inside *= in;
        m.paint = "eclipse";
        m.fine = true;
        m.knob(0, AT[0], AT[1], AT[2], 0.124);
        m.knob(1, cover >= 0.9995 ? 1 : cover, beat, rage, smooth(0.15, 0.75, grow));
        m.knob(2, 0.88, 0.47, 0, 0);
        this.drift.blood(c, time, in * m.inside * m.home, rage);

        Mood.set(m.fog, 0.045, 0.010, 0.014);
        m.thick = 0.0016F;
        m.hazeFrom = 24;
        m.skyFrom = 500;
        m.skyTo = 2600;
        m.shutFrom = 1800;
        m.shutTo = 5200;
        m.shut = 0.85F;
        Mood.set(m.mist, 0.105, 0.020, 0.026);
        m.mistK = 0.55F;
        m.mistTop = 3.2F;
        m.mistBase = (float) (c.ground - 2);
        m.exposure = 0.94F;
        m.saturation = 0.58F;
        m.contrast = 1.10F;
        m.vignette = 0.46F;
        Mood.set(m.tint, 1.10, 0.92, 0.92);
        Mood.set(m.shade, 1.06, 0.95, 0.98);
        double k = 0.22 * in * (1 - 0.55 * rage) * (1 + 0.20 * beat);
        Mood.set(m.keyAt, AT[0], AT[1], AT[2]);
        Mood.set(m.key, 1.30 * k, 0.20 * k, 0.16 * k);
        Mood.set(m.shaftAt, AT[0], AT[1], AT[2]);
        double s = 0.62 * smooth(0.5, 1.0, grow) * (1 - 0.6 * rage) * (1 - fall);
        Mood.set(m.shaft, 1.00 * s, 0.13 * s, 0.10 * s);
    }
}
