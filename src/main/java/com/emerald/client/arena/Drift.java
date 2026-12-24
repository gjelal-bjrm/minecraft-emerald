package com.emerald.client.arena;

import static com.emerald.client.arena.Canvas.frac;
import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.lerp;
import static com.emerald.client.arena.Canvas.smooth;
import static com.emerald.client.arena.Canvas.wave;

/**
 * CE QUI VOLE DANS L'AIR DE L'ARENE (cahier §133), tout autour de l'oeil : braises et cendre, poussiere du vide, etincelles
 * de forge, sable. Une boite suit l'oeil ; ce qui en sort d'un cote rentre de l'autre, si bien que cent grains en font des milliers.
 *
 * LEUR VITESSE NE DEPEND JAMAIS DE L'OEIL : multipliee par l'heure du monde, une vitesse qui change d'un rien ferait sauter
 * tous les grains a chaque pas.
 */
final class Drift {

    private double x;
    private double y;
    private double z;
    private double seen;

    /** Pose un grain ; faux quand il est trop pres, trop loin, ou sous le sol. */
    private boolean put(Canvas c, double wide, double tall, double bx, double by, double bz) {
        this.x = c.ex + (frac((bx - c.ex) / wide + 0.5) - 0.5) * wide;
        this.y = c.ey + (frac((by - c.ey) / tall + 0.5) - 0.5) * tall;
        this.z = c.ez + (frac((bz - c.ez) / wide + 0.5) - 0.5) * wide;
        double dx = this.x - c.ex;
        double dy = this.y - c.ey;
        double dz = this.z - c.ez;
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        this.seen = smooth(0.9, 3.0, d) * smooth(wide * 0.5, wide * 0.36, Math.hypot(dx, dz)) * smooth(tall * 0.5, tall * 0.38, Math.abs(dy));
        return this.seen > 0.01;
    }

    /** Des braises qui montent en tournant, et de la cendre qui retombe. */
    void embers(Canvas c, double time, double k, double rage) {
        if (k < 0.02) {
            return;
        }
        float before = c.soft;
        c.soft = 0.15F;
        int n = (int) (340 + 160 * rage);
        for (int i = 0; i < n; i++) {
            double up = 1.0 + 3.2 * hash(i, 211);
            double pull = 1.2 + 1.6 * hash(i, 212);
            double w = 0.7 + 1.1 * hash(i, 213);
            if (!put(c, 44, 26, 44 * hash(i, 214) + pull * c.windX * time + 0.9 * Math.sin(time * w + i), 26 * hash(i, 215) + up * time,
                    44 * hash(i, 216) + pull * c.windZ * time + 0.9 * Math.cos(time * w * 0.83 + i * 2.1))) {
                continue;
            }
            // une braise respire : elle s'avive au vent, elle s'eteint
            double hot = wave(time * (0.9 + hash(i, 217)) + i * 7.3, 218);
            double a = k * this.seen * smooth(0.18, 0.60, hot);
            double s = 0.035 + 0.085 * hash(i, 219) * hash(i, 220);
            float g = (float) lerp(hot, 0.22, 0.95);
            c.light(Canvas.FRONT, Canvas.EMBER, this.x, this.y, this.z, s * 1.5, s * 1.5, i, 1.7F, g, 0.10F + 0.25F * g * g, (float) a);
            if (i % 5 == 0) {
                c.glow(Canvas.FRONT, this.x, this.y, this.z, s * 9, 1.1F, 0.34F, 0.06F, (float) (0.22 * a));
            }
        }
        for (int i = 0; i < 170; i++) {
            double down = 0.7 + 1.1 * hash(i, 221);
            if (!put(c, 40, 24, 40 * hash(i, 222) + 1.5 * c.windX * time + 0.7 * Math.sin(time * 0.9 + i), 24 * hash(i, 223) - down * time,
                    40 * hash(i, 224) + 1.5 * c.windZ * time + 0.7 * Math.sin(time * 1.1 + i * 1.7))) {
                continue;
            }
            float v = (float) (0.13 + 0.20 * hash(i, 225));
            double s = 0.030 + 0.045 * hash(i, 226);
            c.light(Canvas.MASS, Canvas.PLAIN, this.x, this.y, this.z, s, s * (0.35 + 0.65 * Math.abs(Math.sin(time * 1.7 + i))), time * 0.8 + i,
                    v * 1.25F, v * 0.92F, v * 0.82F, (float) (0.9 * k * this.seen));
        }
        c.soft = before;
    }

    /** La poussiere du vide : elle ne tombe pas, elle monte vers le trou, de plus en plus vite avec la colere. */
    void dust(Canvas c, double time, double k, double rage) {
        if (k < 0.02) {
            return;
        }
        float before = c.soft;
        c.soft = 0.15F;
        for (int i = 0; i < 360; i++) {
            double up = 0.35 + 1.9 * hash(i, 231) * hash(i, 232);
            if (!put(c, 46, 26, 46 * hash(i, 233) + 1.6 * Math.sin(time * 0.31 + i), 26 * hash(i, 234) + up * time, 46 * hash(i, 235) + 1.6 * Math.cos(time * 0.27 + i * 1.9))) {
                continue;
            }
            double beat = 0.35 + 0.65 * wave(time * 0.7 + i * 3.1, 236);
            double a = k * this.seen * beat;
            double s = 0.028 + 0.075 * Math.pow(hash(i, 237), 3);
            float pale = (float) hash(i, 238);
            if (i % 4 == 0) {
                // les plus rapides s'etirent vers le haut
                c.strip(Canvas.FRONT, Canvas.DART, this.x, this.y - s * 9, this.z, this.x, this.y + s * 9, this.z, s * 0.6, s * 1.2,
                        0.55F, 0.25F, 1.1F, 0, 0.95F, 0.60F, 1.5F, (float) a);
            } else {
                c.light(Canvas.FRONT, Canvas.EMBER, this.x, this.y, this.z, s * 1.5, s * 1.5, i, 0.75F + 0.6F * pale, 0.38F + 0.75F * pale, 1.55F, (float) a);
            }
        }
        c.soft = before;
    }

    /** Les etincelles de la forge du ciel : bleues, elles tombent sans arret ; rouges, elles pleuvent a chaque coup. */
    void sparks(Canvas c, double time, double k, double blow, double rage) {
        if (k < 0.02) {
            return;
        }
        float before = c.soft;
        c.soft = 0.15F;
        int cold = (int) (230 + 110 * rage);
        int n = cold + (blow > 0.03 ? 240 : 0);
        for (int i = 0; i < n; i++) {
            boolean red = i >= cold;
            double down = 5 + 7 * hash(i, 241);
            double lean = 0.12 + 0.10 * hash(i, 242);
            if (!put(c, 46, 26, 46 * hash(i, 243) + down * lean * c.windX * time, 26 * hash(i, 244) - down * time, 46 * hash(i, 245) + down * lean * c.windZ * time)) {
                continue;
            }
            double blink = smooth(0.25, 0.65, wave(time * 3 + i * 5.7, 246));
            double a = k * this.seen * blink * (red ? Math.min(1, blow * 1.6) : 0.75);
            double len = 0.045 * down * (red ? 1.2 : 0.8);
            double s = 0.018 + 0.022 * hash(i, 247);
            float r = red ? 1.8F : 0.42F;
            float g = red ? 0.75F : 0.92F;
            float b = red ? 0.18F : 1.55F;
            c.strip(Canvas.FRONT, Canvas.DART, this.x - lean * len * c.windX, this.y + len, this.z - lean * len * c.windZ,
                    this.x + lean * len * c.windX, this.y - len, this.z + lean * len * c.windZ, s, s * 2, r * 0.7F, g * 0.6F, b * 0.7F, 0, r, g, b, (float) a);
        }
        c.soft = before;
    }

    /** Le sable qui file dans le vent, et des voiles de poussiere au ras du sol. */
    void sand(Canvas c, double time, double k, double light, double rage) {
        if (k < 0.02) {
            return;
        }
        float before = c.soft;
        float hides = c.solid;
        c.soft = 0.25F;
        c.solid = 0.8F;
        float r = (float) (0.98 * light);
        float g = (float) (0.79 * light);
        float b = (float) (0.50 * light);
        for (int i = 0; i < 380; i++) {
            double fast = (13 + 15 * hash(i, 251)) * 1.0;
            double lift = 0.5 * Math.sin(time * 1.3 + i);
            if (!put(c, 50, 20, 50 * hash(i, 252) + fast * c.windX * time, 20 * hash(i, 253) - 0.5 * time + lift, 50 * hash(i, 254) + fast * c.windZ * time)) {
                continue;
            }
            double len = 0.028 * fast * (0.7 + 0.9 * hash(i, 255));
            double s = 0.012 + 0.022 * hash(i, 256);
            float a = (float) (k * this.seen * (0.35 + 0.45 * hash(i, 257)) * (0.8 + 0.4 * rage));
            c.strip(Canvas.FRONT, Canvas.DART, this.x - c.windX * len, this.y, this.z - c.windZ * len, this.x + c.windX * len, this.y - 0.02, this.z + c.windZ * len,
                    s, s * 1.6, r, g, b, 0, r, g, b, a);
        }
        c.soft = 2.5F;
        for (int i = 0; i < 16; i++) {
            double fast = 9 + 6 * hash(i, 261);
            if (!put(c, 70, 400, 70 * hash(i, 262) + fast * c.windX * time, 1.4 + 2.2 * hash(i, 263), 70 * hash(i, 264) + fast * c.windZ * time)) {
                continue;
            }
            double far = Math.sqrt((this.x - c.ex) * (this.x - c.ex) + (this.z - c.ez) * (this.z - c.ez));
            double size = 5 + 5 * hash(i, 265);
            c.light(Canvas.FRONT, Canvas.DUST, this.x, this.y, this.z, size, size * 0.30, 0.06 * Math.sin(time + i), r, g, b,
                    (float) (k * this.seen * smooth(7, 17, far) * (0.26 + 0.22 * rage)));
        }
        c.soft = before;
        c.solid = hides;
    }
}
