package com.emerald.client.meteo;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Sight;

import static com.emerald.client.arena.Canvas.smooth;

/**
 * LES FAILLES DU SOL (cahier §134) : leur dessin est dans portal.fsh ; ici, ce qui les entoure -- la lumiere qu'elles jettent, l'air
 * qu'elles courbent -- et leur vie : elles se fendent, elles cedent, elles se referment.
 */
public final class Gates {

    /** Ce que chaque sorte jette autour d'elle. */
    private static final float[][] GLOW = {{0.42F, 1.00F, 0.52F}, {1.15F, 0.30F, 0.16F}, {0.46F, 0.86F, 1.15F}, {0.80F, 0.62F, 1.05F}};

    private Gates() {
    }

    public static float[] glow(int kind) {
        return GLOW[Math.floorMod(kind, GLOW.length)];
    }

    /**
     * @param age   depuis combien de secondes l'air est fendu
     * @param since depuis combien le trou est ouvert ; negatif : pas encore
     * @param left  ce qu'il lui reste
     */
    public static void draw(Canvas c, int kind, double x, double y, double z, double age, double since, double left, double seed, double tall,
                            Sight sight) {
        double crack = smooth(0.0, 0.42, age) * smooth(0.0, 0.70, left);
        double open = since < 0 ? 0.0 : pop(since / 0.42) * smooth(0.08, 0.55, left);
        double flash = since < 0 ? 0.0 : Math.max(bump((since - 0.02) / 0.32), 0.8 * bump((left - 0.12) / 0.28));
        c.gate(kind, x, y, z, open, since < 0 ? crack * 0.62 : crack, flash, since, seed, tall, sight);
        float[] g = GLOW[kind];
        float beat = (float) ((1.10 * open + 0.16 * crack) * (1.0 + 0.12 * Math.sin(age * 2.1 + seed * 30)) + 2.6 * flash);
        c.lamp(x, y + 1.7 * tall, z, 5.5 * tall, g[0] * beat, g[1] * beat, g[2] * beat);
        if (open > 0.05) {
            c.lens(x, y + 2.1 * tall, z, 3.4 * tall, 0.5 * tall, 0.35 * open);
        }
        double clear = c.clear;
        double fade = c.fade;
        c.clear = 1.3;
        c.fade = 2.6;
        rise(c, x, y, z, Math.max(open, 0.45 * crack), age, (long) (seed * 100000), tall, g);
        c.clear = clear;
        c.fade = fade;
    }

    /** La terre monte autour d'elle : des cailloux qui tournent en s'elevant ; des etincelles, plus haut, disent ou elle est. */
    private static void rise(Canvas c, double x, double y, double z, double k, double time, long seed, double tall, float[] g) {
        double dx = x - c.ex;
        double dz = z - c.ez;
        double far = Math.max(0.01, Math.hypot(dx, dz));
        double ux = dx / far;
        double uz = dz / far;
        for (int i = 0; i < 18 && far < 60; i++) {
            double t = Canvas.frac(time / (3.4 + 2.4 * Canvas.hash(i, seed + 1)) + Canvas.hash(i, seed + 2));
            double r = (1.35 + 1.3 * Canvas.hash(i, seed + 3)) * tall * (1 - 0.30 * t);
            double a = Canvas.hash(i, seed + 4) * Math.PI * 2 + 0.30 * time + 1.7 * t;
            double ox = Math.cos(a) * r;
            double oz = Math.sin(a) * r;
            // derriere la vitre : elle le cache
            if (ox * ux + oz * uz > 0 && Math.abs(ox * uz - oz * ux) < 1.5 * tall) {
                continue;
            }
            double half = (0.055 + 0.13 * Canvas.hash(i, seed + 5) * Canvas.hash(i, seed + 6)) * Math.sqrt(Math.sin(Math.PI * t)) * k;
            float u = (float) (0.30 * k);
            c.cube(Canvas.ROCKS[i & 3], x + ox, y - 0.1 + (4.8 * tall) * Math.pow(t, 1.25), z + oz, half, time * (0.7 + Canvas.hash(i, seed + 7)) + i,
                    time * 0.8 + i * 2, 0.62F, 0.56F, 0.50F, 1, g[0] * u, g[1] * u, g[2] * u, 0.12);
        }
        float before = c.soft;
        c.soft = 0.1F;
        for (int i = 0; i < 22 && far < 110; i++) {
            double t = Canvas.frac(time / (4.5 + 3.0 * Canvas.hash(i, seed + 11)) + Canvas.hash(i, seed + 12));
            double r = 0.35 + 1.5 * Canvas.hash(i, seed + 13) * (1 - 0.5 * t);
            double a = Canvas.hash(i, seed + 14) * Math.PI * 2 + 0.8 * time * (Canvas.hash(i, seed + 15) - 0.3);
            double s = (0.022 + 0.03 * Canvas.hash(i, seed + 16)) * Math.max(1, far / 11);
            float b = (float) (k * Canvas.smooth(0, 0.12, t) * Canvas.smooth(1, 0.55, t) * (0.6 + 0.4 * Math.sin(time * 5 + i * 3)));
            c.light(Canvas.FRONT, Canvas.EMBER, x + Math.cos(a) * r, y + 0.6 + 12.5 * tall * t, z + Math.sin(a) * r, s, s, i,
                    g[0] * 1.6F + 0.25F, g[1] * 1.6F + 0.25F, g[2] * 1.6F + 0.25F, b);
        }
        c.soft = before;
    }

    /** Elle cede d'un coup, depasse un peu, revient. */
    private static double pop(double t) {
        if (t <= 0) {
            return 0;
        }
        if (t >= 1) {
            return 1;
        }
        double u = 1 - t;
        return 1 - u * u * u * (1 - 2.4 * t);
    }

    private static double bump(double t) {
        return t <= 0 || t >= 1 ? 0 : Math.sin(Math.PI * Math.sqrt(t)) * (1 - t);
    }
}
