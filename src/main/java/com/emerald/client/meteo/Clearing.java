package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Drift;
import com.emerald.client.arena.Mood;
import com.emerald.client.arena.Phenomenon;

import static com.emerald.client.arena.Canvas.smooth;

/**
 * L'EMBELLIE (cahier §134) : la tempete s'eloigne, l'arc-en-ciel se leve devant sa pluie, et l'air est lave. Les dernieres gouttes
 * brillent au soleil.
 */
public final class Clearing implements Phenomenon {

    private final Drift drift = new Drift();

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        Mood m = c.mood;
        double in = smooth(0.0, 0.50, grow) * (1 - smooth(0.20, 1.0, fall));
        m.inside *= in;
        m.paint = "embellie";
        m.fine = true;
        double[] s = Tear.norm(c.trueX, Math.max(0.12, c.trueY), c.trueZ);
        double flat = Math.hypot(s[0], s[2]);
        double ax = -s[0] / flat;
        double az = -s[2] / flat;
        double bow = smooth(0.45, 1.0, grow) * (1 - smooth(0.0, 0.6, fall));
        // plus bas que le vrai point oppose au soleil : l'arc monte plus haut
        double[] at = Tear.norm(ax, -0.18, az);
        m.knob(0, s[0], s[1], s[2], smooth(0.2, 1.0, grow));
        m.knob(1, at[0], at[1], at[2], bow);
        m.knob(2, ax, az, 3300, 1050);
        m.knob(3, -0.30, 260, 3100, 5200);
        this.drift.gold(c, time, 0.75 * in * m.inside * m.home, 0.55);

        Mood.set(m.fog, 0.66, 0.76, 0.84);
        m.thick = 0.0004F;
        m.hazeFrom = 80;
        m.skyFrom = 300;
        m.skyTo = 2000;
        m.shutFrom = 2400;
        m.shutTo = 9000;
        m.shut = 0.65F;
        Mood.set(m.mist, 0.86, 0.90, 0.92);
        m.mistK = 0.22F;
        m.mistTop = 7;
        m.mistBase = (float) Math.min(62, c.ground - 14);
        m.exposure = 1.05F;
        m.saturation = 1.12F;
        m.contrast = 1.05F;
        m.vignette = 0.10F;
        Mood.set(m.tint, 1.02, 1.01, 0.97);
        Mood.set(m.shaftAt, s[0], s[1], s[2]);
        double k = smooth(0.3, 1.0, grow) * (1 - fall);
        Mood.set(m.shaft, 0.62 * k, 0.55 * k, 0.38 * k);
        // les dernieres gouttes, dans le soleil
        m.rain = (float) (0.11 * in * (1 - smooth(0.55, 1.0, grow) * 0.55));
        m.rainFall = 24;
        m.rainX = 1.5F;
        m.rainZ = 0.8F;
        m.rainPrism = 0.16F;
        Mood.set(m.rainTint, 1.10, 1.08, 1.00);
    }
}
