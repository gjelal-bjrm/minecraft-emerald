package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Mood;
import com.emerald.client.arena.Phenomenon;

import static com.emerald.client.arena.Canvas.smooth;

/**
 * LA BATTUE (cahier §134) : l'aube tient toute la chasse. Le soleil sort de terre et met le feu, par-dessous, a des nuages en rangs
 * qui filent ; la brume dort dans les creux, jamais sur la vue.
 */
public final class Hunt implements Phenomenon {

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        Mood m = c.mood;
        double in = smooth(0.0, 0.55, grow) * (1 - smooth(0.30, 1.0, fall));
        m.inside *= in;
        m.paint = "battue";
        m.fine = true;
        double[] s = Tear.norm(c.trueX, Math.max(0.045, c.trueY), c.trueZ);
        double flat = Math.hypot(s[0], s[2]);
        double[] moon = Tear.norm(-s[0] / flat, 0.27, -s[2] / flat + 0.10);
        m.knob(0, s[0], s[1], s[2], smooth(0.2, 1.0, grow));
        m.knob(1, moon[0], moon[1], moon[2], smooth(0.3, 1.0, grow));
        double wind = 0.95;
        m.knob(2, Math.cos(wind), Math.sin(wind), 0, 0.60);

        Mood.set(m.fog, 0.56, 0.37, 0.34);
        m.thick = 0.0004F;
        m.hazeFrom = 60;
        m.skyFrom = 220;
        m.skyTo = 1500;
        m.shutFrom = 1800;
        m.shutTo = 7000;
        m.shut = 0.70F;
        Mood.set(m.mist, 0.74, 0.53, 0.50);
        m.mistK = 0.30F;
        m.mistTop = 9;
        m.mistBase = (float) Math.min(62, c.ground - 14);
        m.exposure = 0.98F;
        m.saturation = 0.94F;
        m.contrast = 1.08F;
        m.vignette = 0.26F;
        Mood.set(m.tint, 1.06, 0.98, 0.95);
        Mood.set(m.shade, 0.96, 0.96, 1.08);
        Mood.set(m.shaftAt, s[0], s[1], s[2]);
        double k = smooth(0.3, 1.0, grow) * (1 - fall);
        Mood.set(m.shaft, 0.86 * k, 0.42 * k, 0.17 * k);
    }
}
