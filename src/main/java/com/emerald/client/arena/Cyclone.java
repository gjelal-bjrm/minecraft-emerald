package com.emerald.client.arena;

import static com.emerald.client.arena.Canvas.clamp;
import static com.emerald.client.arena.Canvas.frac;
import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.lerp;
import static com.emerald.client.arena.Canvas.smooth;
import static com.emerald.client.arena.Canvas.wave;

/**
 * LE VESTIGE ANCIEN : une tempete de sable haute comme une montagne tourne autour de l'arene. Dehors, un mur qui avance ;
 * dedans, l'oeil du cyclone, un rond de ciel tres loin au-dessus et la lumiere doree qui passe a travers le sable.
 *
 * Les nappes TOURNENT TOUT ENTIERES : leur image reste collee a leurs facettes, et rien ne se voit au raccord.
 */
public final class Cyclone implements Phenomenon {

    private static final double TOP = 330;
    /** Les nappes : rayon, vitesse, repetitions de l'image, force. */
    private static final double[][] SHELLS = {{0.90, 0.30, 4, 0.80}, {1.00, 0.205, 3, 0.95}, {1.13, 0.135, 4, 0.85}};
    private static final int SECTORS = 48;
    private static final int RINGS = 12;
    private static final int FOOT = 96;
    private static final int WALL = 150;
    private static final int CAP = 170;
    private static final int BLOCKS = 70;

    private final double[] corners = new double[12];
    private final float[] tints = new float[16];
    private final double[][] flashes = new double[2][4];
    private double lamp;

    /** Le profil : large au pied, serre a la cime des rochers, puis il s'ouvre. */
    private static double girth(double h) {
        double k = h / TOP;
        return 104 + 30 * Math.exp(-h / 22) + 78 * Math.pow(k, 1.7);
    }

    /** L'axe serpente un peu : un cylindre droit ferait un tuyau. */
    private static double bendX(double h, double time) {
        return (9 + 0.055 * h) * Math.sin(h * 0.011 + time * 0.13) - 9 * Math.sin(time * 0.13);
    }

    private static double bendZ(double h, double time) {
        return (9 + 0.055 * h) * Math.cos(h * 0.0095 + time * 0.10) - 9 * Math.cos(time * 0.10);
    }

    private final Drift drift = new Drift();
    private final Blast blast = new Blast();

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        this.blast.set(fall, 70);
        double life = this.blast.alive();
        double front = TOP * smooth(0, 0.80, grow);
        double tight = 1 + 0.55 * (1 - smooth(0, 0.7, grow));
        // la lumiere doree de l'oeil : discrete en plein jour, une lanterne la nuit
        this.lamp = (0.20 + 0.52 * (1 - c.day) + 0.12 * rage) * life * smooth(0.3, 0.9, grow);
        haze(c, time, smooth(0, 0.5, grow) * this.blast.gloom());
        lightning(c, time, grow, rage, life);
        double in = smooth(0.15, 0.75, grow) * this.blast.gloom();
        this.drift.sand(c, time, in * c.mood.inside, lerp(c.day, 0.34, 0.92), rage);
        air(c, time, in, rage);
        eye(c, time, smooth(0.4, 1, grow) * life, rage);
        double spin = 1 + 0.45 * rage;
        for (int s = 0; s < SHELLS.length; s++) {
            shell(c, s, time * spin, time, front, tight);
        }
        puffs(c, time * spin, time, front, tight);
        cap(c, time, smooth(0.45, 1, grow), rage);
        blocks(c, time * spin, time, front, tight);
        this.blast.draw(c, 1.20F, 0.82F, 0.36F);
    }

    /** Du sable dans l'air : tout se dore, le ciel n'est plus qu'une poussiere, et le sol file sous les pieds. */
    private void air(Canvas c, double time, double k, double rage) {
        Mood m = c.mood;
        m.inside *= k;
        double d = lerp(m.sunlit, 0.44, 1.0);
        double gust = 0.90 + 0.14 * wave(time * 0.55, 23) + 0.06 * Math.sin(time * 2.1);
        double g = d * gust;
        Mood.set(m.low, 0.79 * g, 0.555 * g, 0.295 * g);
        Mood.set(m.high, 0.56 * g, 0.40 * g, 0.235 * g);
        Mood.set(m.dark, 0.46 * g, 0.315 * g, 0.175 * g);
        Mood.set(m.lit, 0.95 * g, 0.71 * g, 0.42 * g);
        m.clouds = 0.95F;
        m.speed = 9;
        Mood.set(m.fog, 0.70 * g, 0.495 * g, 0.27 * g);
        // l'air est clair jusqu'au boss : un squelette couleur de sable s'y perdait. Le sable file au ras du sol, et au loin
        m.thick = (float) (0.0030 + 0.002 * rage);
        Mood.set(m.mist, 0.88 * g, 0.65 * g, 0.375 * g);
        m.mistK = 0.66F;
        m.mistTop = 1.7F;
        m.exposure = (float) lerp(m.sunlit, 1.45, 0.80);
        // l'ombre bleue du ciel passait au turquoise sous l'air orange : moins de couleur au depart, plus de chaleur ensuite,
        // et encore un peu plus dans les ombres
        m.saturation = 0.62F;
        m.contrast = 1.16F;
        m.vignette = 0.32F;
        Mood.set(m.tint, 1.20, 0.95, 0.69);
        Mood.set(m.shade, 1.14, 0.92, 0.76);
        double bolt = 0;
        for (double[] f : this.flashes) {
            if (f[3] > 0) {
                bolt = Math.max(bolt, f[3]);
                c.lamp(f[0], f[1], f[2], 150, (float) (1.1 * f[3]), (float) (0.85 * f[3]), (float) (0.45 * f[3]));
            }
        }
        double end = this.blast.flash();
        Mood.set(m.flash, 0.36 * bolt + 0.90 * end, 0.28 * bolt + 0.72 * end, 0.14 * bolt + 0.42 * end);
        c.lamp(26, 130, -12, 120, (float) (1.7 * this.lamp), (float) (1.10 * this.lamp), (float) (0.42 * this.lamp));
    }

    /** L'air charge, tout autour : la tempete a une ombre. */
    private void haze(Canvas c, double time, double k) {
        float d = c.day * 0.75F + 0.10F;
        c.soft = 220;
        c.light(Canvas.VEIL, Canvas.SOFT, 0, 150, 0, 640, 470, time * 0.004, 0.62F * d, 0.46F * d, 0.27F * d, (float) (0.72 * k));
        c.light(Canvas.VEIL, Canvas.SOFT, 0, 20, 0, 520, 130, 0, 0.66F * d, 0.50F * d, 0.30F * d, (float) (0.80 * k));
        c.soft = 2;
    }

    private void eye(Canvas c, double time, double k, double rage) {
        float n = 1 - 0.55F * c.day;
        c.glow(Canvas.BACK, 0, 120, 0, 190, 1.0F, 0.66F, 0.24F, (float) (0.55 * k * n));
        c.glow(Canvas.BACK, 0, 60, 0, 110, 1.1F, 0.72F, 0.28F, (float) (0.45 * k * n));
        // le soleil passe par le trou et tombe en nappes de poussiere
        for (int i = 0; i < 7; i++) {
            double a = i * 0.898 + time * 0.045;
            double r = 14 + 16 * hash(i, 121);
            double x = Math.cos(a) * r;
            double z = Math.sin(a) * r;
            float s = (float) (k * (0.10 + 0.07 * Math.sin(time * 0.6 + i * 2.3)) * (1 + 0.4 * rage));
            shaft(c, x + 26, z - 12, x, z, 12, s * (float) smooth(150, 88, Math.hypot(c.ex, c.ez)));
        }
    }

    private static void shaft(Canvas c, double tx, double tz, double x, double z, double half, float a) {
        double dx = x - c.ex;
        double dz = z - c.ez;
        double d = Math.max(1.0e-6, Math.hypot(dx, dz));
        double wx = -dz / d * half;
        double wz = dx / d * half;
        Canvas.Cell s = Canvas.RAY;
        c.quad(Canvas.FRONT, x - wx * 1.5, -5, z - wz * 1.5, x + wx * 1.5, -5, z + wz * 1.5, tx + wx, 190, tz + wz, tx - wx, 190, tz - wz,
                s.u0(), s.v0(), s.u1(), s.v1(), 1.15F, 0.82F, 0.42F, a, 1.15F, 0.82F, 0.42F, a);
    }

    // ---------------------------------------------------------------- le mur

    private void shell(Canvas c, int s, double spun, double time, double front, double tight) {
        double[] shell = SHELLS[s];
        Canvas.Cell sheet = Canvas.SHEET;
        int per = SECTORS / (int) shell[2];
        for (int j = 0; j < RINGS; j++) {
            double h0 = height(j);
            double h1 = height(j + 1);
            if (h0 > front) {
                break;
            }
            // l'image monte deux fois, la seconde renversee : elle se rejoint elle-meme
            double w0 = 2.0 * j / RINGS;
            double w1 = 2.0 * (j + 1) / RINGS;
            float v0 = (float) lerp(w0 > 1 ? 2 - w0 : w0, sheet.v1(), sheet.v0());
            float v1 = (float) lerp(w1 > 1 ? 2 - w1 : w1, sheet.v1(), sheet.v0());
            for (int i = 0; i < SECTORS; i++) {
                float u0 = (float) lerp((double) (i % per) / per, sheet.u0(), sheet.u1());
                float u1 = (float) lerp((double) (i % per + 1) / per, sheet.u0(), sheet.u1());
                // l'image penche : le sable monte en vrille
                corner(c, 0, i, h0, shell, spun, time, front, tight);
                corner(c, 1, i + 1, h0, shell, spun, time, front, tight);
                corner(c, 2, i + 1, h1, shell, spun, time, front, tight);
                corner(c, 3, i, h1, shell, spun, time, front, tight);
                if (this.tints[3] + this.tints[7] + this.tints[11] + this.tints[15] > 0.01F) {
                    c.patch(Canvas.MASS, this.corners, u0, v1, u1, v0, this.tints);
                }
            }
        }
    }

    private static double height(int j) {
        double k = (double) j / RINGS;
        return -6 + (TOP + 6) * (0.55 * k + 0.45 * k * k);
    }

    private void corner(Canvas c, int k, int i, double h, double[] shell, double spun, double time, double front, double tight) {
        double a = -Math.PI * 2 * i / SECTORS - spun * shell[1] - 1.5 * h / TOP;
        double r = girth(h) * shell[0] * tight * (1 + 0.07 * Math.sin(a * 3 + h * 0.021 + time * 0.5) + 0.04 * Math.sin(a * 5 - h * 0.034 - time * 0.8));
        double x = bendX(h, time) + Math.cos(a) * r;
        double z = bendZ(h, time) + Math.sin(a) * r;
        this.blast.push(x, h, z);
        this.corners[k * 3] = this.blast.x;
        this.corners[k * 3 + 1] = this.blast.y;
        this.corners[k * 3 + 2] = this.blast.z;
        float[] l = shade(c, x, h, z, Math.cos(a), Math.sin(a), 0.86);
        float lit = this.blast.lit;
        this.tints[k * 4] = l[0] + 1.10F * lit;
        this.tints[k * 4 + 1] = l[1] + 0.80F * lit;
        this.tints[k * 4 + 2] = l[2] + 0.42F * lit;
        double edge = smooth(front + 4, front - 34, h) * smooth(TOP + 2, TOP - 70, h) * smooth(-7, 6, h);
        // vue par la tranche, une nappe montrait son bord comme un voile de tissu : la, seules les volutes restent
        double vx = x - c.ex;
        double vz = z - c.ez;
        double face = Math.abs(Math.cos(a) * vx + Math.sin(a) * vz) / Math.max(1, Math.hypot(vx, vz));
        this.tints[k * 4 + 3] = (float) (shell[3] * edge * this.blast.left * smooth(0.10, 0.52, face) * c.near(this.blast.x, this.blast.y, this.blast.z, 20, 80));
    }

    private final float[] tone = new float[3];

    /** Le sable : ocre au soleil, brun a l'ombre ; a contre-jour il s'enflamme, et l'oeil du cyclone l'eclaire par-dedans. */
    private float[] shade(Canvas c, double x, double y, double z, double nx, double nz, double base) {
        double vx = x - c.ex;
        double vy = y - c.ey;
        double vz = z - c.ez;
        boolean inside = nx * -vx + nz * -vz < 0;
        float[] l = c.lit((float) (0.94 * base), (float) (0.665 * base), (float) (0.375 * base), inside ? -nx * 0.6 : nx, 0.15, inside ? -nz * 0.6 : nz);
        double d = Math.max(1.0e-6, Math.sqrt(vx * vx + vy * vy + vz * vz));
        double toward = Math.max(0, (vx * c.sunX + vy * c.sunY + vz * c.sunZ) / d);
        float through = (float) (0.34 * toward * toward * toward * (0.3 + 0.7 * c.day));
        float gold = (float) (this.lamp * (inside ? 1.0 : 0.62) * Math.exp(-Math.max(0, y - 30) / 150));
        this.tone[0] = l[0] + through * c.sun[0] * 1.0F + gold * 0.98F;
        this.tone[1] = l[1] + through * c.sun[1] * 0.74F + gold * 0.58F;
        this.tone[2] = l[2] + through * c.sun[2] * 0.40F + gold * 0.20F;
        for (double[] f : this.flashes) {
            if (f[3] > 0) {
                double d2 = (x - f[0]) * (x - f[0]) + (y - f[1]) * (y - f[1]) + (z - f[2]) * (z - f[2]);
                float k = (float) (f[3] * Math.exp(-d2 / (80 * 80)));
                this.tone[0] += 1.00F * k;
                this.tone[1] += 0.80F * k;
                this.tone[2] += 0.46F * k;
            }
        }
        return this.tone;
    }

    // ---------------------------------------------------------------- les nuages de sable

    /** Une volute, la ou l'onde l'a poussee. */
    private void sand(Canvas c, int shape, double x, double y, double z, double size, double flat, double roll, float[] l, double alpha) {
        this.blast.push(x, y, z);
        float lit = this.blast.lit;
        c.puff(Canvas.SAND, shape, this.blast.x, this.blast.y, this.blast.z, size * this.blast.fat, flat, roll,
                l[0] + 1.10F * lit, l[1] + 0.80F * lit, l[2] + 0.42F * lit, (float) (alpha * this.blast.left));
    }

    private void puffs(Canvas c, double spun, double time, double front, double tight) {
        // le pied : des rouleaux de poussiere qui roulent dehors
        for (int i = 0; i < FOOT; i++) {
            double a = -Math.PI * 2 * (i + hash(i, 131)) / FOOT - spun * 0.17;
            double r = (girth(4) + 4 + 34 * hash(i, 132)) * tight;
            double y = 4 + 20 * hash(i, 133) * hash(i, 134) + 3 * Math.sin(time * 0.8 + i);
            double size = 17 + 15 * hash(i, 135);
            float[] l = shade(c, Math.cos(a) * r, y, Math.sin(a) * r, Math.cos(a), Math.sin(a), 0.95);
            sand(c, i, Math.cos(a) * r, y, Math.sin(a) * r, size, 0.72, (hash(i, 136) - 0.5) * 0.7, l, smooth(4, 40, front));
        }
        // le mur : des volutes qui montent en vrille
        for (int i = 0; i < WALL; i++) {
            double u = frac(time / 26 + hash(i, 141));
            double h = 8 + (TOP - 40) * Math.pow(u, 1.15);
            double a = -hash(i, 142) * Math.PI * 2 - spun * 0.22 - u * 2.2;
            double r = girth(h) * (1.02 + 0.16 * hash(i, 143)) * tight;
            double x = bendX(h, time) + Math.cos(a) * r;
            double z = bendZ(h, time) + Math.sin(a) * r;
            double size = (17 + 17 * hash(i, 144)) * (0.8 + 0.7 * u);
            float[] l = shade(c, x, h, z, Math.cos(a), Math.sin(a), 0.92);
            sand(c, i + 3, x, h, z, size, 0.62, 0.35 + (hash(i, 145) - 0.5) * 0.5, l, 0.88 * smooth(0, 0.08, u) * smooth(1, 0.86, u) * smooth(front + 6, front - 24, h));
        }
    }

    /** La couronne : en haut, le sable s'etale en enclume et laisse un rond de ciel. */
    private void cap(Canvas c, double time, double k, double rage) {
        if (k <= 0) {
            return;
        }
        for (int i = 0; i < CAP; i++) {
            double q = Math.sqrt(hash(i, 151));
            double r = (104 + 215 * q) * (0.75 + 0.25 * k);
            double a = -hash(i, 152) * Math.PI * 2 - time * (0.085 - 0.055 * q) * (1 + 0.4 * rage);
            double y = TOP - 26 + 34 * q + 20 * (hash(i, 153) - 0.5) + 4 * Math.sin(time * 0.3 + i);
            double x = bendX(TOP, time) + Math.cos(a) * r;
            double z = bendZ(TOP, time) + Math.sin(a) * r;
            double size = (30 + 22 * hash(i, 154)) * (0.85 + 0.35 * q);
            float[] l = shade(c, x, y, z, Math.cos(a) * 0.6, Math.sin(a) * 0.6, hash(i, 155) > 0.5 ? 1.0 : 0.80);
            sand(c, i, x, y, z, size * 1.12, 0.66, (hash(i, 156) - 0.5) * 0.6, l, k * (1 - 0.55 * smooth(0.7, 1, q)));
        }
    }

    /** Des blocs de gres pris dans le vent. */
    private void blocks(Canvas c, double spun, double time, double front, double tight) {
        double fallen = this.blast.since(Eruption.FALL);
        for (int i = 0; i < BLOCKS; i++) {
            double h = 12 + 190 * Math.pow(hash(i, 161), 1.4) + 9 * Math.sin(time * 0.4 + i);
            double a = -hash(i, 162) * Math.PI * 2 - spun * (0.34 + 0.16 * hash(i, 163));
            double r = girth(h) * (0.74 + 0.46 * hash(i, 164)) * tight;
            double big = 0.8 + 2.6 * Math.pow(hash(i, 165), 2.4);
            float gold = (float) (this.lamp * 0.35);
            this.blast.push(bendX(h, time) + Math.cos(a) * r, h, bendZ(h, time) + Math.sin(a) * r);
            // le vent tombe d'un coup : ils retombent
            double y = this.blast.y - 9 * fallen * fallen;
            if (y < -8) {
                continue;
            }
            c.cube(Canvas.ROCKS[3], this.blast.x, y, this.blast.z, big, time * (0.8 + hash(i, 166)) + i, time * 0.7 * hash(i, 167) + i,
                    0.86F, 0.80F, 0.72F, (float) smooth(front + 4, front - 12, h), gold, gold * 0.6F, gold * 0.22F);
        }
    }

    /** Le sable frotte et se charge : des eclairs dores dans le mur. */
    private void lightning(Canvas c, double time, double grow, double rage, double life) {
        for (int i = 0; i < this.flashes.length; i++) {
            double beat = 3.1 + i * 1.3;
            double shift = time / beat + i * 0.41;
            long turn = (long) Math.floor(shift);
            double t = frac(shift) * beat;
            this.flashes[i][3] = 0;
            if (hash(turn, 171 + i) > 0.55 + 0.25 * rage || t > 0.42 || grow < 0.6) {
                continue;
            }
            double force = (t < 0.09 ? 1 : t < 0.15 ? 0.2 : t < 0.26 ? 0.85 : 0.85 * (1 - (t - 0.26) / 0.16)) * life;
            long s = turn * 13 + i;
            double a0 = hash(s, 172) * Math.PI * 2;
            double a1 = a0 + 0.8 * (hash(s, 173) - 0.5);
            double h0 = 150 + 130 * hash(s, 174);
            double h1 = 25 + 50 * hash(s, 175);
            double r0 = girth(h0) * 1.1;
            double r1 = girth(h1) * 1.1;
            double x0 = bendX(h0, time) + Math.cos(a0) * r0;
            double z0 = bendZ(h0, time) + Math.sin(a0) * r0;
            double x1 = bendX(h1, time) + Math.cos(a1) * r1;
            double z1 = bendZ(h1, time) + Math.sin(a1) * r1;
            c.bolt((int) (s & 3), x0, h0, z0, x1, h1, z1, 0.17 * (h0 - h1), 1.25F, 0.98F, 0.58F, (float) force);
            this.flashes[i][0] = (x0 + x1) / 2;
            this.flashes[i][1] = (h0 + h1) / 2;
            this.flashes[i][2] = (z0 + z1) / 2;
            this.flashes[i][3] = 0.8 * force;
        }
    }
}
