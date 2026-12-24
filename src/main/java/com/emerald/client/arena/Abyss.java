package com.emerald.client.arena;

import com.emerald.game.ArenaPaths;

import static com.emerald.client.arena.Canvas.clamp;
import static com.emerald.client.arena.Canvas.frac;
import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.lerp;
import static com.emerald.client.arena.Canvas.smooth;
import static com.emerald.client.arena.Canvas.wave;

/**
 * LE GARDIEN DE L'ENDER : un trou noir au-dessus de l'arene. Il fait la nuit autour de lui, arrache des blocs aux rochers
 * et les avale en spirale.
 *
 * SA FORME EST CALCULEE, pas dessinee : la lumiere du disque se courbe en passant pres du trou. On voit donc l'arriere du
 * disque se lever en arche au-dessus de l'ombre, ou qu'on soit. La courbure suit la formule de Beloborodov (2002), juste a
 * un ou deux centiemes pres au-dela de trois rayons ; le cote qui vient vers nous est plus clair, comme il se doit.
 */
public final class Abyss implements Phenomenon {

    /** A quel moment de sa chute le trou noir, a force de se refermer, eclate. */
    private static final double END = ArenaPaths.VOID_BREAK;
    /** La hauteur du trou, le rayon du trou lui-meme (son ombre en parait 2,6 fois plus large), le disque. */
    private static final double HIGH = 186;
    private static final double RS = 13.5;
    private static final double INNER = 3.0;
    private static final double OUTER = 10.2;
    private static final int RINGS = 18;
    private static final int SECTORS = 112;
    private static final int STARS = 230;
    private static final int ROCKS = 80;
    private static final int THREADS = 340;

    private final double[] n = new double[3];
    private final double[] e1 = new double[3];
    private final double[] e2 = new double[3];
    private final double[] corners = new double[12];
    private final float[] tints = new float[16];
    // par secteur de l'image : la direction, l'angle sur le disque, le cosinus vers l'oeil, l'approche
    /** Ou est ce trou, et sa finesse : le meme dessin sert, en petit, aux dangers du sol (Strikes). */
    private double atX;
    private double atY = HIGH;
    private double atZ;
    private int sectors = SECTORS;
    private int rings = RINGS;
    private final double[] tx = new double[SECTORS + 1];
    private final double[] ty = new double[SECTORS + 1];
    private final double[] tz = new double[SECTORS + 1];
    private final double[] phi = new double[SECTORS + 1];
    private final double[] cos = new double[SECTORS + 1];
    private final double[] toward = new double[SECTORS + 1];

    private final Drift drift = new Drift();

    @Override
    public void draw(Canvas c, double time, double grow, double rage, double fall) {
        double born = smooth(0.10, 0.75, grow);
        // il se referme de plus en plus vite, et il n'en reste rien quand il eclate
        double size = RS * born * (1 + 0.06 * rage) * (1 - fall * fall) * (1 - smooth(END - 0.12, END + 0.03, fall));
        double light = smooth(0.18, 0.95, grow) * (1 - smooth(0.0, 0.8, fall));
        double cx = -c.ex;
        double cy = HIGH - c.ey;
        double cz = -c.ez;
        double far = Math.sqrt(cx * cx + cy * cy + cz * cz);
        double in = c.mood.inside * smooth(0.05, 0.55, grow) * (1 - smooth(0.35, 1, fall));
        c.under(in, 0.10, 0.115, 0.075, 0.190);
        night(c, time, smooth(0.0, 0.5, grow) * (1 - smooth(0.35, 1, fall)));
        this.drift.dust(c, time, in, rage);
        air(c, time, grow, rage, fall, light, size);
        birth(c, time, grow, fall);
        if (size > 0.2) {
            // o : du trou vers l'oeil
            double ox = -cx / far;
            double oy = -cy / far;
            double oz = -cz / far;
            axis(ox, oy, oz, time);
            shadow(c, size);
            disc(c, time, size, light * (1 + 0.35 * rage), ox, oy, oz);
            stars(c, time, size, light, ox, oy, oz);
        }
        streams(c, time, size, light, rage);
        rocks(c, time, born, Math.max(0, fall - END) * Eruption.FALL);
    }

    /** Le meme trou, en petit, a cette place : un danger de l'arene (Strikes). */
    void small(Canvas c, double x, double y, double z, double size, double light, double time) {
        if (size < 0.02) {
            return;
        }
        this.atX = x;
        this.atY = y;
        this.atZ = z;
        this.sectors = 40;
        this.rings = 9;
        double ox = c.ex - x;
        double oy = c.ey - y;
        double oz = c.ez - z;
        double far = Math.max(0.5, Math.sqrt(ox * ox + oy * oy + oz * oz));
        axis(ox / far, oy / far, oz / far, time);
        shadow(c, size);
        disc(c, time, size, light, ox / far, oy / far, oz / far);
    }

    /**
     * LE DISQUE SE MONTRE TOUJOURS SOUS SON BEAU JOUR : de dehors, presque par la tranche, et la lumiere courbee leve son
     * arche ; sous lui, au centre de l'arene, de face, et c'est un oeil. Rien ne saute : a la verticale il n'a plus de sens.
     */
    private void axis(double ox, double oy, double oz, double time) {
        double steep = Math.toDegrees(Math.asin(clamp(Math.abs(oy))));
        double open = Math.toRadians(lerp(smooth(38, 90, steep), 10.5, 90) + 1.5 * Math.sin(time * 0.11));
        double roll = -0.24 + 0.05 * Math.sin(time * 0.07);
        double k = Math.max(1.0e-6, Math.hypot(ox, oz));
        double ax = -oz / k;
        double az = ox / k;
        // le haut de l'image
        double bx = -az * oy;
        double by = az * ox - ax * oz;
        double bz = ax * oy;
        if (by < 0) {
            bx = -bx;
            by = -by;
            bz = -bz;
        }
        double cr = Math.cos(roll) * Math.cos(open);
        double sr = Math.sin(roll) * Math.cos(open);
        double so = Math.sin(open);
        this.n[0] = bx * cr + ax * sr + ox * so;
        this.n[1] = by * cr + oy * so;
        this.n[2] = bz * cr + az * sr + oz * so;
        int least = Math.abs(this.n[0]) < Math.abs(this.n[2]) ? 0 : 2;
        double[] e = {least == 0 ? 1 : 0, 0, least == 2 ? 1 : 0};
        double d = e[0] * this.n[0] + e[2] * this.n[2];
        double l = 0;
        for (int i = 0; i < 3; i++) {
            this.e1[i] = e[i] - d * this.n[i];
            l += this.e1[i] * this.e1[i];
        }
        for (int i = 0; i < 3; i++) {
            this.e1[i] /= Math.sqrt(l);
        }
        this.e2[0] = this.n[1] * this.e1[2] - this.n[2] * this.e1[1];
        this.e2[1] = this.n[2] * this.e1[0] - this.n[0] * this.e1[2];
        this.e2[2] = this.n[0] * this.e1[1] - this.n[1] * this.e1[0];
    }

    /** L'arene n'est plus dans le monde : un vide violet, des etoiles, une nappe de brume qui rampe, la lumiere froide du disque. */
    private static void air(Canvas c, double time, double grow, double rage, double fall, double light, double size) {
        Mood m = c.mood;
        double k = smooth(0.05, 0.55, grow) * (1 - smooth(0.35, 1, fall));
        m.inside *= k;
        double beat = 0.92 + 0.08 * Math.sin(time * 0.9) + 0.25 * rage;
        Mood.set(m.low, 0.215 * beat, 0.075 * beat, 0.36 * beat);
        Mood.set(m.high, 0.020, 0.008, 0.050);
        Mood.set(m.dark, 0.050, 0.020, 0.100);
        Mood.set(m.lit, 0.34 * beat, 0.125 * beat, 0.58 * beat);
        m.clouds = 0.62F;
        m.speed = 1.4F;
        m.stars = 0.9F;
        Mood.set(m.fog, 0.120 * beat, 0.052 * beat, 0.215 * beat);
        m.thick = 0.0042F;
        Mood.set(m.mist, 0.34 * beat, 0.155 * beat, 0.60 * beat);
        m.mistK = 0.62F;
        m.mistTop = 3.4F;
        m.exposure = (float) lerp(m.sunlit, 0.95, 0.44);
        m.saturation = 0.78F;
        m.contrast = 1.08F;
        m.vignette = 0.42F;
        Mood.set(m.tint, 0.93, 0.86, 1.13);
        c.lamp(0, HIGH, 0, 190, (float) (0.52 * light), (float) (0.25 * light), (float) (0.98 * light));
        if (size > 0.2) {
            c.lens(0, HIGH, 0, size * 13, size * 4.4, smooth(0.15, 0.7, grow) * (1 - fall));
        }
        double end = smooth(0.52, 0.74, fall) * smooth(1, 0.78, fall) + smooth(0, 0.10, grow) * smooth(0.36, 0.14, grow);
        Mood.set(m.flash, 0.5 * end, 0.35 * end, 0.8 * end);
        double q = clamp((grow - 0.13) / 0.40);
        if (q > 0 && q < 1) {
            c.ripple(0, HIGH, 0, 620, q, 0.12, 2.6 * (1 - q));
        }
        q = clamp((fall - END) / 0.30);
        if (q > 0 && q < 1) {
            c.ripple(0, HIGH, 0, 760, q, 0.14, 3.4 * (1 - q));
        }
    }

    /** La nuit autour : sans elle, de jour, une lumiere qui s'ajoute a un ciel clair ne se voit pas. */
    private void night(Canvas c, double time, double k) {
        double r = 1 + 0.03 * Math.sin(time * 0.31);
        // l'ombre prend sa profondeur : coupee net a la distance du trou, elle barrait la mer d'une ligne droite
        c.soft = 300;
        c.light(Canvas.VEIL, Canvas.SOFT, 0, HIGH + 40, 0, 1050 * r, 900 * r, time * 0.01, 0.040F, 0.016F, 0.100F, (float) (0.80 * k));
        c.light(Canvas.VEIL, Canvas.SOFT, 0, HIGH, 0, 600 * r, 520 * r, -time * 0.013, 0.020F, 0.007F, 0.055F, (float) (0.92 * k));
        c.light(Canvas.VEIL, Canvas.SOFT, 0, HIGH, 0, 300, 280, time * 0.02, 0.006F, 0.002F, 0.018F, (float) (0.90 * k));
        c.soft = 2;
        c.glow(Canvas.BACK, 0, HIGH, 0, 230 * r, 0.42F, 0.12F, 0.85F, (float) (0.42 * k));
    }

    /** Sa naissance : un point de lumiere qui s'effondre. Sa mort : un dernier eclat. */
    private void birth(Canvas c, double time, double grow, double fall) {
        double k = smooth(0, 0.10, grow) * smooth(0.36, 0.14, grow);
        if (k > 0) {
            flare(c, k, 1);
        }
        wave(c, clamp((grow - 0.13) / 0.45), 900, 0.7);
        double end = smooth(0.52, 0.74, fall) * smooth(1, 0.78, fall);
        if (end > 0) {
            flare(c, end, 1.7);
        }
        wave(c, clamp((fall - END) / (1 - END)), 1300, 1);
    }

    /** Un eclat d'objectif de cinema : une ligne de lumiere, pas une etoile a quatre branches. */
    private static void flare(Canvas c, double k, double big) {
        float a = (float) k;
        // d'en dessous, la ligne barrait le ciel comme un trait : elle ne se voit que de loin
        float far = (float) smooth(90, 240, Math.hypot(c.ex, c.ez));
        c.glow(Canvas.FRONT, 0, HIGH, 0, 120 * big * (0.6 + 0.4 * k), 0.75F, 0.40F, 1.35F, a);
        c.glow(Canvas.FRONT, 0, HIGH, 0, 38 * big, 1.6F, 1.4F, 1.8F, a);
        c.light(Canvas.FRONT, Canvas.STREAK, 0, HIGH, 0, 420 * big * k, 9 * big, 0, 1.0F, 0.75F, 1.7F, a * far);
        c.light(Canvas.FRONT, Canvas.STREAK, 0, HIGH, 0, 190 * big * k, 20 * big, 0, 0.7F, 0.35F, 1.5F, a * 0.7F * far);
    }

    /** L'onde court a l'horizontale, au-dessus des rochers. */
    private static void wave(Canvas c, double t, double reach, double force) {
        if (t > 0 && t < 1) {
            double r = 30 + reach * (1 - Math.pow(1 - t, 1.8));
            c.flat(Canvas.FRONT, Canvas.SHOCK, 0, HIGH, 0, r, 0.4, 0.75F, 0.42F, 1.35F, (float) (force * Math.pow(1 - t, 1.3)));
        }
    }

    private void shadow(Canvas c, double size) {
        c.light(Canvas.MASS, Canvas.DISC, this.atX, this.atY, this.atZ, size * 3.62, size * 3.62, 0, 0.012F, 0.004F, 0.030F, 0.86F);
        c.light(Canvas.MASS, Canvas.DISC, this.atX, this.atY, this.atZ, size * 2.70, size * 2.70, 0, 0, 0, 0, 1);
    }

    /** Le disque, tel que la lumiere courbee nous le montre. */
    private void disc(Canvas c, double time, double size, double light, double ox, double oy, double oz) {
        // deux axes de l'image, face a l'oeil
        double ax = -oz;
        double ay = 0;
        double az = ox;
        double k = Math.sqrt(ax * ax + az * az);
        if (k < 0.05) {
            ax = 1;
            az = 0;
            k = 1;
        }
        ax /= k;
        az /= k;
        double bx = ay * oz - az * oy;
        double by = az * ox - ax * oz;
        double bz = ax * oy - ay * ox;
        double last = 0;
        for (int i = 0; i <= this.sectors; i++) {
            double t = Math.PI * 2 * i / this.sectors;
            double x = ax * Math.cos(t) + bx * Math.sin(t);
            double y = ay * Math.cos(t) + by * Math.sin(t);
            double z = az * Math.cos(t) + bz * Math.sin(t);
            // la droite du disque que l'on voit dans cette direction de l'image : (o x t) x n
            double px = oy * z - oz * y;
            double py = oz * x - ox * z;
            double pz = ox * y - oy * x;
            double dx = py * this.n[2] - pz * this.n[1];
            double dy = pz * this.n[0] - px * this.n[2];
            double dz = px * this.n[1] - py * this.n[0];
            double l = Math.max(1.0e-9, Math.sqrt(dx * dx + dy * dy + dz * dz));
            if (dx * x + dy * y + dz * z < 0) {
                l = -l;
            }
            dx /= l;
            dy /= l;
            dz /= l;
            this.tx[i] = x;
            this.ty[i] = y;
            this.tz[i] = z;
            this.cos[i] = dx * ox + dy * oy + dz * oz;
            double angle = Math.atan2(dx * this.e2[0] + dy * this.e2[1] + dz * this.e2[2], dx * this.e1[0] + dy * this.e1[1] + dz * this.e1[2]) / (Math.PI * 2);
            if (i > 0) {
                angle += Math.rint(last - angle);            // sans saut d'un tour entre deux secteurs
            }
            last = angle;
            this.phi[i] = angle;
            // la vitesse le long de l'orbite, vers nous ou loin de nous
            this.toward[i] = (this.n[1] * dz - this.n[2] * dy) * ox + (this.n[2] * dx - this.n[0] * dz) * oy + (this.n[0] * dy - this.n[1] * dx) * oz;
        }
        Canvas.Cell s = Canvas.SWIRL;
        for (int j = 0; j < this.rings; j++) {
            double q0 = (double) j / this.rings;
            double q1 = (double) (j + 1) / this.rings;
            double r0 = INNER + (OUTER - INNER) * Math.pow(q0, 1.25);
            double r1 = INNER + (OUTER - INNER) * Math.pow(q1, 1.25);
            // chaque anneau tourne a sa vitesse, la plus grande dedans
            double turn = time * 0.30 * Math.pow(INNER / r0, 1.5);
            float v0 = (float) lerp(frac(j * 0.618) * 0.94, s.v0(), s.v1());
            float v1 = v0 + (s.v1() - s.v0()) * 0.055F;
            for (int i = 0; i < this.sectors; i++) {
                corner(0, i, r0, size);
                corner(1, i + 1, r0, size);
                corner(2, i + 1, r1, size);
                corner(3, i, r1, size);
                colour(0, i, r0, q0, light);
                colour(1, i + 1, r0, q0, light);
                colour(2, i + 1, r1, q1, light);
                colour(3, i, r1, q1, light);
                // trois fois la planche par tour ; l'image se repete, on ramene le debut dans la case
                double u0 = this.phi[i] * 3 - turn * 3 + j * 0.37;
                double u1 = this.phi[i + 1] * 3 - turn * 3 + j * 0.37;
                double base = Math.floor(Math.min(u0, u1));
                u0 -= base;
                u1 -= base;
                if (Math.max(u0, u1) > 1) {                  // a cheval sur le raccord : on glisse d'un cheveu
                    double shift = Math.max(u0, u1) - 1;
                    u0 -= shift;
                    u1 -= shift;
                }
                c.patch(Canvas.FRONT, this.corners, (float) lerp(u0, s.u0(), s.u1()), v1, (float) lerp(u1, s.u0(), s.u1()), v0, this.tints);
            }
        }
        // la lumiere prise au piege, au bord de l'ombre : un croissant du cote qui vient, rien de l'autre -- egale partout, elle
        // devenait un cercle trace au compas
        for (int i = 0; i < this.sectors; i++) {
            ring(c, i, size * 2.50, size * 2.98, crescent(i) * light, crescent(i + 1) * light, Canvas.STREAK);
        }
    }

    private double crescent(int i) {
        return 0.03 + 0.97 * Math.pow(clamp(0.5 + 0.55 * this.toward[i]), 2.4);
    }

    private void ring(Canvas c, int i, double b0, double b1, double g0, double g1, Canvas.Cell cell) {
        put(0, i, b0);
        put(1, i + 1, b0);
        put(2, i + 1, b1);
        put(3, i, b1);
        for (int k = 0; k < 4; k++) {
            double g = k == 0 || k == 3 ? g0 : g1;
            // blanc la ou elle brule, violette la ou elle meurt
            this.tints[k * 4] = (float) lerp(g, 0.70, 1.30);
            this.tints[k * 4 + 1] = (float) lerp(g, 0.28, 1.08);
            this.tints[k * 4 + 2] = (float) lerp(g, 1.20, 1.48);
            this.tints[k * 4 + 3] = (float) g;
        }
        float mid = (cell.u0() + cell.u1()) / 2;
        c.patch(Canvas.FRONT, this.corners, mid - 0.004F, cell.v0(), mid + 0.004F, cell.v1(), this.tints);
    }

    private void put(int corner, int i, double b) {
        this.corners[corner * 3] = this.atX + this.tx[i] * b;
        this.corners[corner * 3 + 1] = this.atY + this.ty[i] * b;
        this.corners[corner * 3 + 2] = this.atZ + this.tz[i] * b;
    }

    /** Ou l'on voit le point du disque au rayon r (en rayons du trou) dans la direction du secteur i. */
    private void corner(int corner, int i, double r, double size) {
        double cosA = 1 - (1 - this.cos[i]) * (1 - 1 / r);
        double b = r * Math.sqrt(Math.max(0, 1 - cosA * cosA) / (1 - 1 / r));
        put(corner, i, b * size);
    }

    /** Blanc brulant dedans, violet, puis magenta sombre au bord ; et plus clair du cote qui vient vers nous. */
    private void colour(int corner, int i, double r, double q, double light) {
        double beta = 0.62 * Math.pow(INNER / r, 0.5);
        double beam = Math.pow(Math.sqrt(1 - beta * beta) / (1 - beta * this.toward[i]), 2.3);
        double body = smooth(0, 0.05, q) * Math.pow(1 - q, 1.15) * (0.62 + 2.1 * Math.exp(-q * 4.5));
        double k = clamp(body * beam * light * 0.95);
        double hot = clamp(Math.exp(-q * 4.2) * (0.55 + 0.55 * beam));
        this.tints[corner * 4] = (float) lerp(hot, 0.62, 1.55);
        this.tints[corner * 4 + 1] = (float) lerp(hot, 0.16, 1.18);
        this.tints[corner * 4 + 2] = (float) lerp(hot, 1.20, 1.70);
        this.tints[corner * 4 + 3] = (float) k;
    }

    /** Des etoiles, dans la nuit qu'il fait ; celles qui passent derriere s'etirent en arcs autour de l'ombre. */
    private void stars(Canvas c, double time, double size, double light, double ox, double oy, double oz) {
        double ax = -oz;
        double az = ox;
        double k = Math.max(1.0e-6, Math.sqrt(ax * ax + az * az));
        ax /= k;
        az /= k;
        double bx = -az * oy;
        double by = az * ox - ax * oz;
        double bz = ax * oy;
        double einstein = size * 4.2;
        for (int i = 0; i < STARS; i++) {
            // le champ d'etoiles glisse lentement derriere le trou
            double px = (frac(hash(i, 61) + time * 0.0016) - 0.5) * 860;
            double py = (hash(i, 62) - 0.5) * 700;
            double beta = Math.hypot(px, py);
            double shown = (beta + Math.sqrt(beta * beta + 4 * einstein * einstein)) / 2;
            if (shown < size * 3.0 || shown > 420) {
                continue;
            }
            double cs = px / Math.max(1.0e-6, beta);
            double sn = py / Math.max(1.0e-6, beta);
            double arc = Math.min(26, 0.9 * shown / Math.max(beta, 4)) + 0.8;
            double x = (ax * cs + bx * sn) * shown;
            double y = HIGH + by * sn * shown;
            double z = (az * cs + bz * sn) * shown;
            double wx = (-ax * sn + bx * cs) * arc;
            double wy = by * cs * arc;
            double wz = (-az * sn + bz * cs) * arc;
            float a = (float) (light * smooth(420, 230, shown) * (0.45 + 0.55 * hash(i, 63)) * (0.8 + 0.2 * Math.sin(time * 3 + i)));
            double w = 0.8 + 1.2 * hash(i, 64) * hash(i, 65);
            if (arc < 2.6) {
                c.light(Canvas.FRONT, Canvas.EMBER, x, y, z, w * 1.5, w * 1.5, 0, 1.0F, 0.94F, 1.2F, a);
            } else {
                c.strip(Canvas.FRONT, Canvas.STREAK, x - wx * 1.6, y - wy * 1.6, z - wz * 1.6, x + wx * 1.6, y + wy * 1.6, z + wz * 1.6, w * 1.5, w * 1.5,
                        1.0F, 0.92F, 1.2F, a, 1.0F, 0.92F, 1.2F, a);
            }
        }
    }

    /** Un point de la spirale qui monte des rochers au bord du disque ; s de 0 (le sol) a 1 (le disque). */
    private void path(double s, double a0, double size, double[] out) {
        double a = a0 + 5.2 * Math.pow(s, 1.25);
        double r = lerp(smooth(0, 0.55, s), 62, 40) + smooth(0.45, 1, s) * (size * OUTER * 0.60 - 40);
        double x = Math.cos(a) * r;
        double z = Math.sin(a) * r;
        double flat = 52 + (HIGH - 52) * Math.pow(s, 0.85);
        double plane = HIGH - (this.n[0] * x + this.n[2] * z) / this.n[1];
        out[0] = x;
        out[1] = lerp(smooth(0.62, 1, s), flat, plane);
        out[2] = z;
    }

    private final double[] here = new double[3];
    private final double[] next = new double[3];

    /** La matiere que l'arene perd : des centaines de filets de lumiere montent en spirale se jeter dans le disque. */
    private void streams(Canvas c, double time, double size, double light, double rage) {
        if (size < RS * 0.4) {
            return;
        }
        int n = (int) (THREADS * (0.8 + 0.5 * rage));
        for (int i = 0; i < n; i++) {
            double span = 6.5 + 4.5 * hash(i, 81);
            double t = frac(time / span + hash(i, 82));
            double s = Math.pow(t, 1.45);
            // trois bras, et de la poussiere entre eux
            double arm = i % 4 == 3 ? hash(i, 83) * Math.PI * 2 : (i % 3) * Math.PI * 2 / 3 + (hash(i, 84) - 0.5) * 0.55;
            double a0 = arm + time * 0.10;
            double len = 0.020 + 0.028 * s;
            path(s, a0, size, this.here);
            path(Math.min(1, s + len), a0, size, this.next);
            double jx = (hash(i, 85) - 0.5) * 13 * (1.1 - s);
            double jy = (hash(i, 86) - 0.5) * 12 * (1.1 - s);
            double jz = (hash(i, 87) - 0.5) * 13 * (1.1 - s);
            float a = (float) (light * smooth(0, 0.10, t) * smooth(1, 0.94, t) * (0.35 + 0.65 * s) * (0.5 + 0.5 * hash(i, 88)));
            double w = 0.45 + 0.95 * s * hash(i, 89);
            a *= (float) c.near(this.here[0], this.here[1], this.here[2], 40, 120);
            float hot = (float) smooth(0.45, 1, s);
            c.strip(Canvas.FRONT, Canvas.STREAK, this.here[0] + jx, this.here[1] + jy, this.here[2] + jz, this.next[0] + jx, this.next[1] + jy, this.next[2] + jz,
                    w * 2.2, w * 2.2, 0.62F, 0.18F, 1.15F, a * 0.8F, 0.80F + 0.5F * hot, 0.38F + 0.6F * hot, 1.35F, a);
        }
    }

    /** Les blocs arraches : ils montent lentement, puis la spirale les prend. */
    /** @param freed les secondes depuis que plus rien ne les tire : ils retombent */
    private void rocks(Canvas c, double time, double k, double freed) {
        if (k <= 0) {
            return;
        }
        for (int i = 0; i < ROCKS; i++) {
            double span = 17 + 9 * hash(i, 71);
            double t = frac(time / span + hash(i, 72));
            if (t * span < freed) {
                continue;
            }
            double s = Math.pow(t, 1.7);
            path(s, hash(i, 73) * Math.PI * 2 + time * 0.02, RS * k, this.here);
            double off = (1 - s) * 16;
            double x = this.here[0] + (hash(i, 74) - 0.5) * off * 2;
            double y = this.here[1] + (hash(i, 75) - 0.5) * off * 1.4 - (1 - smooth(0, 0.12, t)) * 14 - 16 * freed * freed;
            if (y < -8) {
                continue;
            }
            double z = this.here[2] + (hash(i, 76) - 0.5) * off * 2;
            double big = (0.8 + 2.9 * Math.pow(hash(i, 77), 2.2)) * (1 - 0.65 * smooth(0.6, 1, s));
            float a = (float) (smooth(0, 0.10, t) * smooth(1, 0.93, t) * k);
            float under = (float) (0.35 + 0.8 * s);
            c.cube(Canvas.ROCKS[1], x, y, z, big, time * (0.3 + hash(i, 78)) + i, time * 0.4 * hash(i, 79) + i * 2,
                    0.95F, 0.95F, 0.95F, a, 0.34F * under, 0.12F * under, 0.62F * under);
        }
    }
}
