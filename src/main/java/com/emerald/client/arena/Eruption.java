package com.emerald.client.arena;

import static com.emerald.client.arena.Canvas.clamp;
import static com.emerald.client.arena.Canvas.frac;
import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.lerp;
import static com.emerald.client.arena.Canvas.smooth;
import static com.emerald.client.arena.Canvas.wave;

/**
 * IGNIS : l'arene est un volcan. Une colonne de cendre sort de son cratere, bouillonne jusqu'a trois cents blocs et
 * s'etale en panache ; sa base est incandescente, des bombes de lave retombent autour, la foudre court dans la fumee.
 */
public final class Eruption implements Phenomenon {

    private static final double TOP = 300;
    private static final int COLUMN = 250;
    private static final int CROWN = 250;
    private static final int BOMBS = 54;
    /** La chute du boss, en secondes (ArenaTheme.FALL). */
    static final double FALL = 8.5;
    private double windX;
    private double windZ;

    /** Les eclairs du moment : place, force. La fumee autour s'en allume. */
    private final double[][] flashes = new double[3][5];

    private final Drift drift = new Drift();
    private final Blast blast = new Blast();

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        this.blast.set(fall, 92);
        double life = this.blast.alive();
        this.windX = c.windX;
        this.windZ = c.windZ;
        double in = c.mood.inside * smooth(0.10, 0.60, grow) * this.blast.gloom();
        c.under(in, 0.10, 0.155, 0.085, 0.066);
        storm(c, time, grow, rage, life);
        air(c, time, grow, rage, life);
        this.drift.embers(c, time, in, rage);
        crater(c, time, grow, rage, life);
        column(c, time, grow, rage, fall);
        crown(c, time, grow);
        bombs(c, time, grow, rage, life);
        this.blast.draw(c, 1.25F, 0.52F, 0.14F);
    }

    /** Un plafond de fumee que la lave eclaire par-dessous, une brume rousse, et la colonne qui rougit les rochers. */
    private void air(Canvas c, double time, double grow, double rage, double life) {
        Mood m = c.mood;
        double k = smooth(0.10, 0.60, grow) * this.blast.gloom();
        m.inside *= k;
        double beat = 0.86 + 0.14 * Math.sin(time * 1.7) + 0.10 * wave(time * 3.1, 7);
        double hot = beat * (1 + 0.35 * rage);
        Mood.set(m.low, 0.60 * hot, 0.19 * hot, 0.055 * hot);
        Mood.set(m.high, 0.115, 0.050, 0.042);
        Mood.set(m.dark, 0.075, 0.045, 0.042);
        Mood.set(m.lit, 0.50 * hot, 0.165 * hot, 0.065 * hot);
        m.clouds = 0.92F;
        m.speed = 2.2F;
        Mood.set(m.fog, 0.33 * hot, 0.125 * hot, 0.062 * hot);
        m.thick = 0.0034F;
        Mood.set(m.mist, 0.78 * hot, 0.27 * hot, 0.07 * hot);
        m.mistK = 0.34F;
        m.mistTop = 3.2F;
        m.exposure = (float) lerp(m.sunlit, 0.98, 0.47);
        m.saturation = 0.92F;
        m.contrast = 1.10F;
        m.vignette = 0.38F;
        Mood.set(m.tint, 1.08, 0.94, 0.84);
        double heart = k * life + 2.2 * this.blast.flash() + 0.6 * this.blast.hold();
        c.lamp(0, 78, 0, 62 + 90 * this.blast.flash(), (float) (2.0 * hot * heart), (float) (0.74 * hot * heart), (float) (0.20 * hot * heart));
        double bolt = 0;
        for (double[] f : this.flashes) {
            if (f[4] > 0) {
                bolt = Math.max(bolt, f[4]);
                c.lamp(f[0], f[1], f[2], 130, (float) (0.92 * f[4]), (float) (0.70 * f[4]), (float) (0.58 * f[4]));
            }
        }
        double end = this.blast.flash();
        Mood.set(m.flash, 0.33 * bolt + 0.95 * end, 0.25 * bolt + 0.62 * end, 0.20 * bolt + 0.36 * end);
        c.heat(0, 40, 0, 46, 95, 0.55 * k * life);
        double born = clamp(grow / 0.35);
        if (born < 1) {
            c.ripple(0, 60, 0, 420, 0.05 + 0.85 * born, 0.10, 2.4 * (1 - born));
        }
    }

    /** Ou penche la colonne a cette hauteur : le vent la couche, et elle ondule. */
    private double leanX(double h, double time) {
        double k = h / TOP;
        return 62 * this.windX * k * k + 7 * k * Math.sin(time * 0.10 + h * 0.018);
    }

    private double leanZ(double h, double time) {
        double k = h / TOP;
        return 62 * this.windZ * k * k + 7 * k * Math.cos(time * 0.083 + h * 0.021);
    }

    private static double girth(double h) {
        return 20 + 0.10 * h + 26 * smooth(0.72, 1.0, h / TOP) + 5 * Math.sin(h * 0.045 + 1);
    }

    private void column(Canvas c, double time, double grow, double rage, double fall) {
        // sous la colonne, dans l'arene, la meme braise remplit la vue : on la baisse
        double out = smooth(50, 150, Math.hypot(c.ex, c.ez) + Math.max(0, c.ey - 40));
        double bright = lerp(out, 0.62, 1.0);
        // d'en dessous on ne voit que son ventre jaune pale, qui tournait au kaki : il rougeoie
        float amber = (float) lerp(out, 0.46, 1.0);
        float deep = (float) lerp(out, 0.16, 1.0);
        double front = 40 + (TOP - 20) * Math.pow(clamp(grow * 1.15), 0.8);
        double since = this.blast.since(FALL);
        for (int i = 0; i < COLUMN; i++) {
            double u = frac(time / 44 + hash(i, 11));
            if (u * 44 < since) {
                continue;                                    // la gueule est eteinte : rien n'en sort plus
            }
            // rapide a la gueule, lente en haut : la matiere s'y accumule
            double h = 44 + (TOP - 44) * (1 - Math.pow(1 - u, 1.55));
            if (h > front + 12) {
                continue;
            }
            double ring = girth(h);
            double a = hash(i, 12) * Math.PI * 2 + u * 1.5 + time * 0.02;
            double rho = ring * (0.42 + 0.58 * Math.sqrt(hash(i, 13)));
            double nx = Math.cos(a);
            double nz = Math.sin(a);
            double x = leanX(h, time) + nx * rho;
            double z = leanZ(h, time) + nz * rho;
            double size = (15 + 0.062 * h) * (0.80 + 0.45 * hash(i, 14)) + 9 * smooth(0.65, 1, h / TOP);
            size *= 0.55 + 0.45 * smooth(0, 0.06, u);
            // le front de la colonne nait petit et plein, pas grand et transparent : le ciel y ferait des taches bleues
            size *= 0.30 + 0.70 * smooth(front + 14, front - 34, h);
            double alpha = smooth(0, 0.03, u) * smooth(1, 0.90, u) * smooth(front + 14, front + 4, h);
            if (fall > 0) {
                this.blast.push(x, h, z);
                x = this.blast.x;
                z = this.blast.z;
                size *= this.blast.fat;
                alpha *= this.blast.left;
            }
            // dehors, la matiere est neuve ; dedans, elle brule encore : la chaleur decroit avec la hauteur
            double heat = Math.exp(-(h - 44) / (46 + 26 * rage)) * (0.75 + 0.5 * wave(time * 0.7 + i, 15));
            float[] ash = c.lit(0.43F, 0.385F, 0.36F, nx * 0.82, 0.30, nz * 0.82);
            float r = ash[0];
            float g = ash[1];
            float b = ash[2];
            // la lueur du cratere remonte sous les replis, longtemps apres que la braise s'est eteinte
            float glow = (float) ((0.55 + 0.30 * (1 - c.day)) * Math.exp(-(h - 40) / (85 + 75 * (1 - c.day))) * (0.75 + 0.25 * Math.sin(time * 2.3 + i)));
            r += glow * 0.95F;
            g += glow * 0.33F;
            b += glow * 0.08F;
            for (double[] f : this.flashes) {
                if (f[4] > 0) {
                    double d2 = (x - f[0]) * (x - f[0]) + (h - f[1]) * (h - f[1]) + (z - f[2]) * (z - f[2]);
                    float k = (float) (f[4] * Math.exp(-d2 / (f[3] * f[3])));
                    r += 0.80F * k;
                    g += 0.78F * k;
                    b += 1.05F * k;
                }
            }
            double y = h;
            if (fall > 0) {
                y = this.blast.y;
                r += 1.30F * this.blast.lit;
                g += 0.62F * this.blast.lit;
                b += 0.22F * this.blast.lit;
            }
            double roll = (hash(i, 16) - 0.5) * 1.1 + (hash(i, 17) - 0.5) * u * 1.6;
            double ember = clamp(heat * 1.7 - 0.12);
            if (ember > 0.03) {
                float e = (float) ((0.70 + 1.35 * heat) * bright);
                // la braise se fond dans la cendre : pleine jusqu'au bord, elle la cernait d'un trait jaune
                c.puff(Canvas.HOT, i, x, y, z, size * 0.97, 1, roll, e, e * amber, e * deep, (float) (alpha * smooth(0.03, 0.42, ember)));
                alpha *= clamp(1.35 - ember * 1.45);
            }
            c.puff(Canvas.ASH, i, x, y, z, size, 1, roll, r, g, b, (float) alpha);
        }
    }

    /**
     * Le panache : la colonne bute contre le haut du ciel, s'etale, et le vent l'emporte en une longue trainee qui
     * s'eclaircit. Rond et ferme, il faisait un champignon de bombe.
     */
    private void crown(Canvas c, double time, double grow) {
        double out = smooth(0.60, 1.0, grow);
        if (out <= 0) {
            return;
        }
        double cx = leanX(TOP, time);
        double cz = leanZ(TOP, time);
        for (int i = 0; i < CROWN; i++) {
            double u = frac(time / 120 + hash(i, 21));
            double a = hash(i, 22) * Math.PI * 2 + u * 0.35;
            double spread = (24 + 100 * Math.pow(u, 0.62)) * (0.35 + 0.65 * out);
            double nx = Math.cos(a);
            double nz = Math.sin(a);
            // chaque bouffee vient a son heure : toutes ensemble et transparentes, elles faisaient une tache floue
            double mine = smooth(0.70 * hash(i, 27), 0.70 * hash(i, 27) + 0.12, out);
            // le vent : lent au depart, puis il tire tout du meme cote
            double drift = 560 * Math.pow(u, 1.30) * out;
            double x = cx + nx * spread + drift * this.windX;
            double z = cz + nz * spread * 0.85 + drift * this.windZ;
            double y = TOP - 4 + 26 * (hash(i, 23) - 0.4) * (1 + 0.8 * u) + 44 * Math.sin(u * 2.0) + 7 * wave(time * 0.05 + i, 26);
            double size = (28 + 40 * u) * (0.78 + 0.5 * hash(i, 24));
            float[] ash = c.lit(0.45F, 0.41F, 0.39F, nx * 0.45, y > TOP + 8 ? 0.80 : -0.25, nz * 0.45);
            // ce qui s'amincit prend la clarte du ciel : une cendre sombre et transparente faisait des taches bleues
            float thin = (float) smooth(0.35, 1.0, u);
            float r = (float) lerp(thin * 0.62, ash[0], 0.80 * c.sky[0] + 0.52 * c.sun[0]);
            float g = (float) lerp(thin * 0.62, ash[1], 0.80 * c.sky[1] + 0.49 * c.sun[1]);
            float b = (float) lerp(thin * 0.62, ash[2], 0.80 * c.sky[2] + 0.47 * c.sun[2]);
            float under = (float) (0.16 * Math.exp(-(spread + drift) / 90) * (1.6 - 0.8 * c.day));
            r += under;
            g += under * 0.36F;
            b += under * 0.10F;
            for (double[] f : this.flashes) {
                if (f[4] > 0) {
                    double d2 = (x - f[0]) * (x - f[0]) + (y - f[1]) * (y - f[1]) + (z - f[2]) * (z - f[2]);
                    float k = (float) (f[4] * Math.exp(-d2 / (f[3] * f[3] * 2.2)));
                    r += 0.70F * k;
                    g += 0.70F * k;
                    b += 0.95F * k;
                }
            }
            this.blast.push(x, y, z);
            float lit = this.blast.lit;
            float alpha = (float) (smooth(0, 0.06, u) * Math.pow(smooth(1, 0.30, u), 1.25) * mine * this.blast.left);
            c.puff(Canvas.ASH, i + 5, this.blast.x, this.blast.y, this.blast.z, size * this.blast.fat, 0.70, (hash(i, 25) - 0.5) * 0.8,
                    r + 1.30F * lit, g + 0.62F * lit, b + 0.22F * lit, alpha);
        }
    }

    /** La gueule : une fournaise qui eclaire par-dessous. */
    private void crater(Canvas c, double time, double grow, double rage, double life) {
        double below = smooth(45, 110, Math.hypot(c.ex, c.ez) + Math.max(0, c.ey - 40));
        float k = (float) (smooth(0, 0.12, grow) * life * (0.82 + 0.10 * Math.sin(time * 5.1) + 0.08 * Math.sin(time * 8.7)) * (1 + 0.35 * rage));
        c.glow(Canvas.BACK, 0, 74, 0, 175, 1.00F, 0.36F, 0.08F, (float) (0.62 * k * (0.16 + 0.84 * below)));
        c.glow(Canvas.BACK, 0, 62, 0, 78, 1.25F, 0.62F, 0.18F, (float) (0.85 * k * (0.10 + 0.90 * below)));
        c.glow(Canvas.FRONT, 0, 70, 0, 120, 1.00F, 0.34F, 0.07F, (float) (0.20 * k * (0.2 + 0.8 * below)));
        // les jets de lave, dans la gueule
        for (int i = 0; i < 9; i++) {
            double a = i * 2.4;
            double d = 6 + 9 * hash(i, 31);
            double high = (62 + 46 * hash(i, 32)) * (0.8 + 0.35 * wave(time * 0.9, 33 + i)) * smooth(0, 0.2, grow);
            c.standing(i % 3 == 0 ? Canvas.FRONT : Canvas.BACK, Canvas.flame(time * 0.8, i, false), Math.cos(a) * d, 40, Math.sin(a) * d,
                    high * 0.34, high, 1.0F, 0.95F, 0.9F, (float) (0.85 * life * smooth(0, 0.1, grow) * below));
        }
    }

    /** Les bombes : elles montent droit, s'ouvrent en gerbe et retombent en trainant leur feu. */
    private void bombs(Canvas c, double time, double grow, double rage, double life) {
        int n = (int) (BOMBS * (0.7 + 0.6 * rage));
        for (int i = 0; i < n; i++) {
            double span = 5.6 + 2.2 * hash(i, 41);
            double shift = time / span + hash(i, 42);
            long turn = (long) Math.floor(shift);
            double t = frac(shift) * span;
            long seed = i * 977L + turn;
            double up = 52 + 34 * hash(seed, 43);
            double side = 7 + 24 * Math.pow(hash(seed, 44), 1.4);
            double a = hash(seed, 45) * Math.PI * 2;
            double k = life * smooth(0.02, 0.14, grow) * smooth(0, 0.25, t);
            double y = 58 + up * t - 13.5 * t * t;
            if (y < 2 || k <= 0) {
                continue;
            }
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            double x = cos * side * t;
            double z = sin * side * t;
            double big = 1.1 + 2.0 * hash(seed, 46) * hash(seed, 47);
            float cool = (float) (1 - 0.45 * t / span);
            // la trainee : du feu, puis de la fumee
            for (int j = 1; j <= 5; j++) {
                double q = t - j * 0.085;
                if (q <= 0.02) {
                    break;
                }
                double ty = 58 + up * q - 13.5 * q * q;
                double fat = big * (1.55 + 0.30 * j);
                float e = (float) (1.5 - 0.27 * j) * cool;
                float fade = (float) (k * (0.95 - 0.13 * j));
                if (j < 4) {
                    c.puff(Canvas.HOT, i + j, cos * side * q, ty, sin * side * q, fat, 1, j + i, e, e, e, fade);
                } else {
                    float[] l = c.lit(0.40F, 0.36F, 0.34F, 0, 0.3, 0);
                    c.puff(Canvas.ASH, i + j, cos * side * q, ty, sin * side * q, fat, 1, j + i, l[0] + 0.20F, l[1] + 0.07F, l[2], fade * 0.8F);
                }
            }
            c.cube(Canvas.MAGMA, x, y, z, big, time * 2 + i, time * 1.4 + i, 0.5F, 0.5F, 0.5F, (float) k, 1.7F, 1.5F * cool, 1.2F * cool * cool, 1);
            c.glow(Canvas.FRONT, x, y, z, 5.5 * big, 1.2F, 0.52F * cool, 0.12F, (float) ((0.55 - 0.38 * c.day) * k));
        }
    }

    /** La foudre du volcan : dans la colonne, par salves. */
    private void storm(Canvas c, double time, double grow, double rage, double life) {
        for (int i = 0; i < this.flashes.length; i++) {
            double beat = 1.9 + i * 0.7;
            double shift = time / beat + i * 0.37;
            long turn = (long) Math.floor(shift);
            double t = frac(shift) * beat;
            this.flashes[i][4] = 0;
            if (hash(turn, 51 + i) > 0.50 + 0.30 * rage || t > 0.42 || grow < 0.45) {
                continue;
            }
            // deux eclats, le second plus faible : un eclair begaie
            double force = (t < 0.10 ? 1 : t < 0.16 ? 0.25 : t < 0.26 ? 0.8 : 0.8 * (1 - (t - 0.26) / 0.16)) * life;
            long s = turn * 31 + i;
            double h0 = 120 + 150 * hash(s, 52);
            double h1 = h0 - 70 - 60 * hash(s, 53);
            double a0 = hash(s, 54) * Math.PI * 2;
            double a1 = a0 + 0.9 * (hash(s, 55) - 0.5) * 2;
            double r0 = girth(h0) * 0.95;
            double r1 = girth(h1) * 1.05;
            double x0 = leanX(h0, time) + Math.cos(a0) * r0;
            double z0 = leanZ(h0, time) + Math.sin(a0) * r0;
            double x1 = leanX(h1, time) + Math.cos(a1) * r1;
            double z1 = leanZ(h1, time) + Math.sin(a1) * r1;
            c.bolt((int) (s & 3), x0, h0, z0, x1, h1, z1, 0.19 * (h0 - h1) + 6, 0.80F, 0.80F, 1.15F, (float) force);
            double[] f = this.flashes[i];
            f[0] = lerp(0.4, x0, x1);
            f[1] = lerp(0.4, h0, h1);
            f[2] = lerp(0.4, z0, z1);
            f[3] = 58;
            f[4] = 0.95 * force;
            c.glow(Canvas.FRONT, f[0], f[1], f[2], 80, 0.55F, 0.55F, 0.90F, (float) (0.32 * force));
        }
    }
}
