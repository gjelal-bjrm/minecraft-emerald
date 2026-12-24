package com.emerald.client.arena;

import static com.emerald.client.arena.Canvas.smooth;

/** La lumiere du moment sur la matiere du phenomene : le soleil ou la lune, et le ciel. */
public final class Daylight {

    private Daylight() {
    }

    /**
     * Le soleil a sa vraie place.
     *
     * @param angle l'angle du soleil, celui du jeu (0 : midi)
     * @param tilt  de combien de degres le pack de shaders couche sa course (0 dans le jeu nu)
     */
    public static void path(Canvas c, float angle, double tilt) {
        double k = Math.toRadians(tilt);
        c.trueX = -Math.sin(angle);
        c.trueY = Math.cos(k) * Math.cos(angle);
        c.trueZ = -Math.sin(k) * Math.cos(angle);
    }

    /**
     * @param angle l'angle du soleil, celui du jeu (0 : midi)
     * @param dull  ce qu'une pluie ou une eclipse retire au jour, de 0 a 1
     * @param wind  l'angle du vent
     */
    public static void set(Canvas c, float angle, double dull, float wind) {
        double n = Math.sqrt(1.0 + 0.13);
        double sx = -Math.sin(angle) / n;
        double sy = Math.cos(angle) / n;
        double sz = 0.36 / n;
        double day = smooth(-0.12, 0.25, sy);
        double dusk = smooth(0.42, 0.02, Math.abs(sy)) * smooth(-0.25, 0.0, sy);
        double way = sy > -0.05 ? 1.0 : -1.0;
        double dim = 1.0 - dull;
        c.sunX = sx * way;
        c.sunY = sy * way;
        c.sunZ = sz * way;
        c.day = (float) (day * dim);
        double key = 0.20 * (1.0 - day) + day * dim;
        double amb = 0.10 * (1.0 - day) + day * 0.42 * (0.5 + 0.5 * dim);
        c.sun[0] = (float) (key * (1.0 - 0.35 * (1.0 - day)));
        c.sun[1] = (float) (key * (1.0 - 0.25 * dusk) * (1.0 - 0.15 * (1.0 - day)));
        c.sun[2] = (float) (key * (1.0 - 0.55 * dusk));
        c.sky[0] = (float) (amb * 0.82);
        c.sky[1] = (float) amb;
        c.sky[2] = (float) (amb * 1.18);
        c.windX = Math.cos(wind);
        c.windZ = Math.sin(wind);
    }
}
