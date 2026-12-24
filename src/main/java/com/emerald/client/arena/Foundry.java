package com.emerald.client.arena;

import static com.emerald.client.arena.Canvas.clamp;
import static com.emerald.client.arena.Canvas.frac;
import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.lerp;
import static com.emerald.client.arena.Canvas.smooth;

/**
 * LA MONSTRUOSITE DE NETHERITE : la forge du ciel. Un orage noir tourne au-dessus de l'arene, retenu a ses rochers par
 * quatre chaines colossales. Toutes les sept secondes un coup de marteau tombe : l'oeil de l'orage s'allume, le metal
 * rougit, la secousse court le long des chaines et une pluie d'etincelles s'abat.
 */
public final class Foundry implements Phenomenon {

    /** Un coup de marteau, en secondes. Le serveur compte pareil (ArenaTheme.BLOW). */
    public static final double BLOW = 7.0;

    private static final double DECK = 196;
    /** Les etages de l'orage : rayon, hauteur, nombre, taille, vitesse. */
    private static final double[][] TIERS = {
            {48, 158, 26, 25, 0.120}, {74, 170, 40, 31, 0.090}, {112, 184, 56, 38, 0.064},
            {160, 196, 70, 46, 0.046}, {216, 206, 80, 54, 0.033}, {276, 212, 74, 58, 0.024}};
    private static final int LINKS = 11;

    private final double[][] flashes = new double[4][4];
    private final double[] m = new double[9];
    private final double[] here = new double[3];
    private final double[] next = new double[3];

    /** La force du dernier coup, de 1 a 0. */
    private static double ring(double time) {
        double t = frac(time / BLOW) * BLOW;
        return t < 0.06 ? t / 0.06 : Math.exp(-(t - 0.06) * 1.15);
    }

    private final Drift drift = new Drift();
    private final Blast blast = new Blast();

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        this.blast.set(fall, DECK - 46);
        double life = this.blast.alive();
        double up = smooth(0, 0.55, grow);
        double blow = ring(time) * smooth(0.5, 0.8, grow) * life;
        double in = c.mood.inside * smooth(0.10, 0.70, up) * this.blast.gloom();
        c.under(in, 0.12, 0.135, 0.165, 0.215);
        dark(c, time, up * this.blast.gloom());
        this.drift.sparks(c, time, in, blow, rage);
        lightning(c, time, grow, rage, life);
        air(c, time, up, blow, rage, life);
        deck(c, time, up, blow, rage, fall);
        eye(c, time, up * life, blow, rage);
        for (int k = 0; k < 4; k++) {
            chain(c, k, time, smooth(0.35, 0.95, grow), rage);
        }
        sparks(c, time, smooth(0.5, 0.8, grow) * life, rage);
        this.blast.draw(c, 0.95F, 0.80F, 1.05F);
    }

    /** L'air d'une forge sans feu : de l'acier froid, un plafond d'orage ; et a chaque coup, tout rougit d'un seul eclair. */
    private void air(Canvas c, double time, double up, double blow, double rage, double life) {
        Mood m = c.mood;
        double k = smooth(0.10, 0.70, up) * this.blast.gloom();
        m.inside *= k;
        double bolt = 0;
        for (double[] f : this.flashes) {
            if (f[3] > 0) {
                bolt = Math.max(bolt, f[3]);
                c.lamp(f[0], f[1], f[2], 170, (float) (0.62 * f[3]), (float) (0.86 * f[3]), (float) (1.25 * f[3]));
            }
        }
        double t = frac(time / BLOW) * BLOW;
        Mood.set(m.low, 0.150 + 0.36 * blow, 0.190 + 0.10 * blow, 0.240 - 0.10 * blow);
        Mood.set(m.high, 0.042, 0.050, 0.068);
        Mood.set(m.dark, 0.040, 0.048, 0.062);
        Mood.set(m.lit, 0.235 + 0.60 * blow, 0.310 + 0.12 * blow, 0.410 - 0.24 * blow);
        m.clouds = 1;
        m.speed = 3.2F;
        Mood.set(m.fog, 0.110 + 0.26 * blow, 0.145 + 0.07 * blow, 0.185);
        m.thick = 0.0046F;
        Mood.set(m.mist, 0.23, 0.31, 0.39);
        m.mistK = 0.42F;
        m.mistTop = 2.6F;
        m.exposure = (float) lerp(m.sunlit, 0.95, 0.47);
        m.saturation = 0.70F;
        m.contrast = 1.13F;
        m.vignette = 0.42F;
        Mood.set(m.tint, 0.92, 0.98, 1.07);
        double end = this.blast.flash();
        Mood.set(m.flash, 0.12 * bolt + 0.17 * blow + 0.72 * end, 0.16 * bolt + 0.06 * blow + 0.74 * end, 0.24 * bolt + 0.01 * blow + 0.90 * end);
        double heart = k * life + 2.6 * end + 0.8 * this.blast.hold();
        c.lamp(0, 140, 0, 120 + 80 * end, (float) (0.34 * heart), (float) (0.74 * heart), (float) (1.10 * heart));
        c.lamp(0, 120, 0, 130, (float) (1.5 * blow), (float) (0.52 * blow), (float) (0.12 * blow));
        // le coup se voit dans l'air : une onde part de l'oeil et passe sur l'arene
        if (t < 1.5 && blow > 0) {
            c.ripple(0, DECK - 46, 0, 330, 0.04 + t / 1.5 * 0.9, 0.09, 2.6 * (1 - t / 1.5) * smooth(0, 0.6, up));
        }
    }

    private void dark(Canvas c, double time, double k) {
        c.soft = 300;
        c.light(Canvas.VEIL, Canvas.SOFT, 0, DECK + 30, 0, 1100, 760, time * 0.004, 0.105F, 0.120F, 0.150F, (float) (0.80 * k));
        c.light(Canvas.VEIL, Canvas.SOFT, 0, DECK - 30, 0, 560, 420, 0, 0.055F, 0.065F, 0.090F, (float) (0.85 * k));
        c.soft = 2;
    }

    /** L'orage : des etages de nuages qui tournent, de plus en plus lents ; le coeur descend vers l'arene. */
    private void deck(Canvas c, double time, double up, double blow, double rage, double fall) {
        if (up <= 0) {
            return;
        }
        int id = 0;
        double since = frac(time / BLOW) * BLOW;
        double front = 20 + 150 * Math.pow(since, 0.8);
        double strike = 1.15 * Math.exp(-since * 0.75) * smooth(0, 0.05, since) * (blow > 0 ? 1 : 0);
        for (double[] tier : TIERS) {
            int count = (int) tier[2];
            for (int i = 0; i < count; i++, id++) {
                double a = Math.PI * 2 * (i + 0.7 * hash(id, 91)) / count + time * tier[4] * (1 + 0.7 * rage);
                // ils se rassemblent en venant du large ; ils s'y dispersent, le boss vaincu
                double r = tier[0] * (1 + 0.30 * (hash(id, 92) - 0.5)) * (1 + 1.4 * (1 - up));
                double nx = Math.cos(a);
                double nz = Math.sin(a);
                double x = nx * r;
                double z = nz * r;
                double y = tier[1] + 11 * (hash(id, 93) - 0.5) + 3 * Math.sin(time * 0.2 + id);
                double size = tier[3] * (0.80 + 0.45 * hash(id, 94));
                float[] l = c.lit(0.215F, 0.225F, 0.255F, nx * 0.7, hash(id, 95) > 0.5 ? 0.35 : -0.55, nz * 0.7);
                float r0 = l[0];
                float g0 = l[1];
                float b0 = l[2];
                // l'oeil de la forge les allume par-dedans
                double core = Math.exp(-r / 62);
                float cold = (float) (core * (0.34 + 0.10 * Math.sin(time * 1.7)));
                // le coup : un anneau de feu qui court dans l'orage, du coeur vers le bord
                double lag = r - front;
                float hot = (float) (strike * (lag > 0 ? Math.exp(-lag * lag / 260) : Math.exp(lag / 34)) * Math.exp(-r / 170));
                r0 += 0.16F * cold + 1.10F * hot;
                g0 += 0.60F * cold + 0.42F * hot * (0.45F + 0.55F * hot);
                b0 += 1.05F * cold + 0.10F * hot;
                for (double[] f : this.flashes) {
                    if (f[3] > 0) {
                        double d2 = (x - f[0]) * (x - f[0]) + (y - f[1]) * (y - f[1]) + (z - f[2]) * (z - f[2]);
                        float k = (float) (f[3] * Math.exp(-d2 / (74 * 74)));
                        r0 += 0.48F * k;
                        g0 += 0.72F * k;
                        b0 += 1.15F * k;
                    }
                }
                this.blast.push(x, y, z);
                float lit = this.blast.lit;
                float alpha = (float) (up * (1 - 0.35 * smooth(200, 290, tier[0])) * this.blast.left);
                c.puff(i % 3 == 0 ? Canvas.STORM : Canvas.ASH, id, this.blast.x, this.blast.y, this.blast.z, size * (i % 3 == 0 ? 1.35 : 1) * this.blast.fat,
                        0.62, (hash(id, 96) - 0.5) * 0.5, r0 + 0.95F * lit, g0 + 0.85F * lit, b0 + 1.10F * lit, alpha);
            }
        }
    }

    /** L'oeil : une lumiere froide qui tombe dans l'arene, et qui rougit au coup de marteau. */
    private void eye(Canvas c, double time, double up, double blow, double rage) {
        float k = (float) up;
        float b = (float) blow;
        c.glow(Canvas.BACK, 0, DECK - 28, 0, 120, 0.30F, 0.72F, 1.15F, 0.50F * k);
        c.glow(Canvas.FRONT, 0, DECK - 40, 0, 62, 0.28F, 0.70F, 1.20F, 0.42F * k);
        c.glow(Canvas.FRONT, 0, DECK - 44, 0, 120, 1.30F, 0.50F, 0.12F, 0.55F * b);
        c.glow(Canvas.FRONT, 0, DECK - 46, 0, 40, 1.70F, 1.10F, 0.55F, 0.9F * b);
        for (int i = 0; i < 6; i++) {
            double a = i * 1.05 + time * 0.03;
            double x = Math.cos(a) * 15;
            double z = Math.sin(a) * 15;
            float s = (float) (0.11 + 0.05 * Math.sin(time * 0.7 + i * 2)) * k;
            shaft(c, x, z, 13, s, b);
        }
    }

    /** Un rayon qui tombe de l'oeil : la case RAY est debout, on la tend du ciel au sol. */
    private static void shaft(Canvas c, double x, double z, double half, float cold, float hot) {
        double dx = x - c.ex;
        double dz = z - c.ez;
        double d = Math.max(1.0e-6, Math.hypot(dx, dz));
        double wx = -dz / d * half;
        double wz = dx / d * half;
        Canvas.Cell s = Canvas.RAY;
        float a = Math.min(1, cold + 0.30F * hot);
        if (a <= 0.004F) {
            return;
        }
        float r = (0.35F * cold + 0.42F * hot) / a;
        float g = (0.80F * cold + 0.20F * hot) / a;
        float b = (1.25F * cold + 0.06F * hot) / a;
        c.quad(Canvas.FRONT, x * 2.0 - wx * 1.7, -6, z * 2.0 - wz * 1.7, x * 2.0 + wx * 1.7, -6, z * 2.0 + wz * 1.7, x + wx, DECK - 26, z + wz, x - wx, DECK - 26, z - wz,
                s.u0(), s.v0(), s.u1(), s.v1(), r, g, b, a, r, g, b, a);
    }

    /** Un point d'une chaine : de l'orage (s = 0) aux rochers (s = 1). Le coup y fait courir une vague. */
    private void line(int k, double s, double time, double[] out) {
        double a = Math.PI / 4 + k * Math.PI / 2;
        double r = lerp(s, 176, 58);
        double y = lerp(s, DECK + 6, 52) - 20 * Math.sin(Math.PI * s);
        // l'orage eclate, plus rien ne les tient en haut : elles s'abattent, encore accrochees aux rochers
        double broken = Math.max(0, this.blast.since(Eruption.FALL) - 0.10 - 0.22 * hash(k, 97));
        y = Math.max(Math.min(y, lerp(smooth(0.45, 0.96, s), 5, 52)), y - 15 * broken * broken * (1 - s * s * s));
        double t = frac(time / BLOW) * BLOW;
        double wave = 5.5 * Math.exp(-t * 0.8) * Math.sin((s * 3.2 - t * 1.6) * Math.PI * 2) * Math.sin(Math.PI * s) * smooth(0, 0.3, t);
        double sway = 1.6 * Math.sin(time * 0.6 + k * 1.7) * Math.sin(Math.PI * s);
        out[0] = Math.cos(a) * r - Math.sin(a) * (wave + sway);
        out[1] = y + wave * 0.5;
        out[2] = Math.sin(a) * r + Math.cos(a) * (wave + sway);
    }

    /** Une chaine : des maillons de vingt blocs, faits de quatre barres d'acier, un sur deux tourne d'un quart. */
    private void chain(Canvas c, int k, double time, double down, double rage) {
        double t = frac(time / BLOW) * BLOW;
        double since = this.blast.since(Eruption.FALL);
        for (int i = 0; i < LINKS; i++) {
            double s = (i + 0.5) / LINKS;
            // a terre, elles se consument maillon par maillon ; transparentes, on en voyait l'interieur
            double burn = smooth(3.4 + 1.6 * hash(k * 20L + i, 98), 5.0 + 1.6 * hash(k * 20L + i, 98), since);
            if (burn >= 1) {
                continue;
            }
            // elles tombent de l'orage et s'ancrent
            double drop = clamp(down * 1.25 - 0.25 * (1 - s));
            if (s > drop + 0.02 && down < 1) {
                continue;
            }
            line(k, s - 0.5 / LINKS, time, this.here);
            line(k, s + 0.5 / LINKS, time, this.next);
            double ax = this.next[0] - this.here[0];
            double ay = this.next[1] - this.here[1];
            double az = this.next[2] - this.here[2];
            double len = Math.sqrt(ax * ax + ay * ay + az * az);
            ax /= len;
            ay /= len;
            az /= len;
            // un cote a l'horizontale, puis un quart de tour un maillon sur deux
            double bx = -az;
            double bz = ax;
            double n = Math.max(1.0e-6, Math.hypot(bx, bz));
            bx /= n;
            bz /= n;
            double by = 0;
            double cx = ay * bz - az * by;
            double cy = az * bx - ax * bz;
            double cz = ax * by - ay * bx;
            if (i % 2 == 1) {
                double ox = bx;
                double oy = by;
                double oz = bz;
                bx = cx;
                by = cy;
                bz = cz;
                cx = -ox;
                cy = -oy;
                cz = -oz;
            }
            // la chaleur du coup descend la chaine, puis le metal refroidit
            double front = t * 0.62;
            double heat = s < front ? Math.exp(-(front - s) * 3.4) * Math.exp(-t * 0.16) : Math.exp(-(s - front) * 26);
            heat = clamp(heat * (0.95 + 0.3 * rage)) * smooth(0.98, 1, down) * this.blast.alive();
            heat = Math.max(heat, Math.max(smooth(0, 0.35, burn), this.blast.flash()));
            float hr = (float) (2.1 * Math.min(1, 1.3 * heat));
            float hg = (float) (1.05 * Math.pow(heat, 1.5));
            float hb = (float) (0.36 * heat * heat * heat);
            float iron = (float) (0.50 * (1 - 0.94 * Math.min(1, 1.6 * heat)));
            float cold = (float) (0.42 * Math.exp(-Math.abs(s - 0.35) * 1.6) * this.blast.alive() * (1 - heat));    // la lueur de l'oeil sur le metal froid
            double mx = (this.here[0] + this.next[0]) / 2;
            double my = (this.here[1] + this.next[1]) / 2;
            double mz = (this.here[2] + this.next[2]) / 2;
            double keep = 1 - burn;
            double half = len * 0.70 * keep;
            double wide = 6.4 * keep;
            double bar = 2.05 * keep;
            this.m[0] = ax;
            this.m[1] = ay;
            this.m[2] = az;
            this.m[3] = bx;
            this.m[4] = by;
            this.m[5] = bz;
            this.m[6] = cx;
            this.m[7] = cy;
            this.m[8] = cz;
            for (int side = -1; side <= 1; side += 2) {
                c.box(Canvas.STEEL, mx + bx * wide * side, my + by * wide * side, mz + bz * wide * side, this.m, half, bar, bar * 1.15, 20,
                        iron, iron * 1.03F, iron * 1.14F, 1, hr + cold * 0.10F, hg + cold * 0.36F, hb + cold * 0.60F, 0.75);
                c.box(Canvas.STEEL, mx + ax * (half - bar) * side, my + ay * (half - bar) * side, mz + az * (half - bar) * side, this.m, bar, wide - bar, bar * 1.15, 20,
                        iron * 0.88F, iron * 0.92F, iron * 1.04F, 1, hr + cold * 0.10F, hg + cold * 0.36F, hb + cold * 0.60F, 0.75);
            }
            if (heat > 0.08) {
                c.glow(Canvas.FRONT, mx, my, mz, 19, 1.2F, 0.38F, 0.08F, (float) (0.30 * heat));
            }
        }
    }

    /** La pluie d'etincelles qui suit chaque coup. */
    private void sparks(Canvas c, double time, double k, double rage) {
        if (k <= 0) {
            return;
        }
        long turn = (long) Math.floor(time / BLOW);
        double t = frac(time / BLOW) * BLOW;
        for (int i = 0; i < 130; i++) {
            long s = turn * 400 + i;
            double late = 0.35 * hash(s, 101);
            double q = t - late;
            if (q < 0 || q > 4.6) {
                continue;
            }
            double a = hash(s, 102) * Math.PI * 2;
            double out = 4 + 34 * Math.pow(hash(s, 103), 1.5);
            double vy = 10 - 13 * hash(s, 104);
            double drag = (1 - Math.exp(-0.55 * q)) / 0.55;
            double x = Math.cos(a) * out * drag;
            double z = Math.sin(a) * out * drag;
            double y = DECK - 46 + vy * drag - 8.5 * q * q;
            double sy = vy * Math.exp(-0.55 * q) - 17 * q;
            double sx = Math.cos(a) * out * Math.exp(-0.55 * q);
            double sz = Math.sin(a) * out * Math.exp(-0.55 * q);
            float f = (float) (k * smooth(4.6, 2.4, q) * smooth(0, 0.08, q));
            double tail = 0.085;
            c.strip(Canvas.FRONT, Canvas.DART, x - sx * tail, y - sy * tail, z - sz * tail, x, y, z, 0.25, 0.75, 1.0F, 0.32F, 0.05F, 0, 1.55F, 0.92F, 0.40F, f);
        }
    }

    /** La foudre : dans les nuages, et parfois jusqu'aux rochers. */
    private void lightning(Canvas c, double time, double grow, double rage, double life) {
        for (int i = 0; i < this.flashes.length; i++) {
            double beat = 1.7 + i * 0.6;
            double shift = time / beat + i * 0.29;
            long turn = (long) Math.floor(shift);
            double t = frac(shift) * beat;
            this.flashes[i][3] = 0;
            if (hash(turn, 111 + i) > 0.55 + 0.25 * rage || t > 0.45 || grow < 0.4) {
                continue;
            }
            double force = (t < 0.09 ? 1 : t < 0.15 ? 0.2 : t < 0.27 ? 0.85 : 0.85 * (1 - (t - 0.27) / 0.18)) * life;
            long s = turn * 17 + i;
            double a = hash(s, 112) * Math.PI * 2;
            double r = 60 + 170 * hash(s, 113);
            double x = Math.cos(a) * r;
            double z = Math.sin(a) * r;
            double y = 176 + r * 0.10;
            this.flashes[i][0] = x;
            this.flashes[i][1] = y;
            this.flashes[i][2] = z;
            this.flashes[i][3] = force;
            c.glow(Canvas.FRONT, x, y - 8, z, 90, 0.30F, 0.55F, 1.05F, (float) (0.34 * force));
            if (i < 2) {                                      // ceux-la descendent, sur les rochers ou la plaine
                double fx = x * (0.55 + 0.7 * hash(s, 114));
                double fz = z * (0.55 + 0.7 * hash(s, 115));
                double floor = Math.hypot(fx, fz) < 88 ? 62 : 0;
                c.bolt((int) (s & 3), x, y - 4, z, fx, floor, fz, 0.165 * (y - floor), 0.62F, 0.85F, 1.30F, (float) force);
                c.glow(Canvas.FRONT, fx, floor + 4, fz, 26, 0.6F, 0.9F, 1.4F, (float) (0.8 * force));
            }
        }
    }
}
