import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/**
 * LES MATIERES DU CIEL DE L'ARENE (cahier §133) : java tools/ArenaClouds.java
 *
 * Le Faisceau etait fait de quads d'une couleur : « moche, basique et enfantin » (le joueur, 24 dec.).
 * Ici la fumee est CALCULEE EN VOLUME : chaque bouffee est un nuage de densite (bruit « pyroclastique »),
 * traverse par des rayons, avec l'ombre qu'il se fait a lui-meme. Le jeu n'a plus qu'a poser des centaines
 * de ces images, triees de la plus loin a la plus proche.
 *
 * Deux planches, une par facon de melanger :
 *   arena_mass.png   2048 x 2560, ce qui CACHE : 8 x 8 bouffees de 256 (16 de cendre, les 16 memes incandescentes,
 *                    16 d'orage, 16 de sable), puis les nappes de sable, l'acier des chaines, l'ombre du trou noir
 *   arena_light.png  2048 x 2048, ce qui S'AJOUTE : le feu et le feu d'ame (16 images chacun), les lueurs, les
 *                    fissures, l'onde, les trainees du disque, quatre eclairs
 */
public class ArenaClouds {

    static final String OUT = "src/main/resources/assets/emeraldweapons/textures/fx/";
    static final int CELL = 256;
    static final BufferedImage MASS = new BufferedImage(2048, 2560, BufferedImage.TYPE_INT_ARGB);
    static final BufferedImage LIGHT = new BufferedImage(2048, 2048, BufferedImage.TYPE_INT_ARGB);
    static final int N = 176;                         // la grille de densite d'une bouffee

    // ================================================================ le bruit

    static final int[] PERM = new int[512];

    static {
        Random r = new Random(20261224L);
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) p[i] = i;
        for (int i = 255; i > 0; i--) {
            int j = r.nextInt(i + 1);
            int t = p[i]; p[i] = p[j]; p[j] = t;
        }
        for (int i = 0; i < 512; i++) PERM[i] = p[i & 255];
    }

    static double fade(double t) { return t * t * t * (t * (t * 6 - 15) + 10); }

    static double lerp(double t, double a, double b) { return a + t * (b - a); }

    static double grad(int h, double x, double y, double z) {
        h &= 15;
        double u = h < 8 ? x : y;
        double v = h < 4 ? y : h == 12 || h == 14 ? x : z;
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    /** Bruit de Perlin ; « px » : la periode en x (0 : aucune), pour les images sans raccord. */
    static double noise(double x, double y, double z, int px) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        double xf = x - xi, yf = y - yi, zf = z - zi;
        int x0 = px > 0 ? Math.floorMod(xi, px) : xi, x1 = px > 0 ? Math.floorMod(xi + 1, px) : xi + 1;
        x0 &= 255; x1 &= 255;
        int y0 = yi & 255, z0 = zi & 255;
        double u = fade(xf), v = fade(yf), w = fade(zf);
        int a = PERM[x0] + y0, b = PERM[x1] + y0;
        int aa = PERM[a & 255] + z0, ab = PERM[a + 1 & 255] + z0, ba = PERM[b & 255] + z0, bb = PERM[b + 1 & 255] + z0;
        return lerp(w, lerp(v, lerp(u, grad(PERM[aa & 511], xf, yf, zf), grad(PERM[ba & 511], xf - 1, yf, zf)),
                        lerp(u, grad(PERM[ab & 511], xf, yf - 1, zf), grad(PERM[bb & 511], xf - 1, yf - 1, zf))),
                lerp(v, lerp(u, grad(PERM[aa + 1 & 511], xf, yf, zf - 1), grad(PERM[ba + 1 & 511], xf - 1, yf, zf - 1)),
                        lerp(u, grad(PERM[ab + 1 & 511], xf, yf - 1, zf - 1), grad(PERM[bb + 1 & 511], xf - 1, yf - 1, zf - 1))));
    }

    static double fbm(double x, double y, double z, int octaves, double gain, int px) {
        double s = 0, a = 1, n = 0;
        for (int i = 0; i < octaves; i++) {
            s += a * noise(x, y, z + i * 17.3, px);
            n += a;
            a *= gain; x *= 2; y *= 2; z *= 2; px *= 2;
        }
        return s / n;
    }

    static double smooth(double a, double b, double x) {
        double t = clamp((x - a) / (b - a));
        return t * t * (3 - 2 * t);
    }

    static double clamp(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    // ================================================================ les bouffees

    /** Une grille de densite, et sa lecture entre les mailles. */
    static final class Grid {
        final float[] d = new float[N * N * N];

        float at(double x, double y, double z) {
            double gx = (x * 0.5 + 0.5) * (N - 1), gy = (y * 0.5 + 0.5) * (N - 1), gz = (z * 0.5 + 0.5) * (N - 1);
            if (gx < 0 || gy < 0 || gz < 0 || gx >= N - 1 || gy >= N - 1 || gz >= N - 1) return 0;
            int i = (int) gx, j = (int) gy, k = (int) gz;
            float fx = (float) (gx - i), fy = (float) (gy - j), fz = (float) (gz - k);
            int o = (k * N + j) * N + i;
            float a = d[o] + fx * (d[o + 1] - d[o]), b = d[o + N] + fx * (d[o + N + 1] - d[o + N]);
            int q = o + N * N;
            float c = d[q] + fx * (d[q + 1] - d[q]), e = d[q + N] + fx * (d[q + N + 1] - d[q + N]);
            float f = a + fy * (b - a), g = c + fy * (e - c);
            return f + fz * (g - f);
        }
    }

    enum Kind { ASH, STORM, SAND }

    static Grid grow(Kind kind, int seed) {
        Grid g = new Grid();
        Random r = new Random(seed * 7919L + kind.ordinal() * 104729L);
        double ox = r.nextDouble() * 90, oy = r.nextDouble() * 90, oz = r.nextDouble() * 90;
        double squash = kind == Kind.STORM ? 1.45 : kind == Kind.SAND ? 1.25 : 0.96 + r.nextDouble() * 0.18;
        // quelques lobes : une bouffee n'est pas une boule
        int lobes = 5;
        double[][] lobe = new double[lobes][];
        for (int i = 0; i < lobes; i++) {
            double a = r.nextDouble() * Math.PI * 2, b = (r.nextDouble() - 0.4) * 1.6;
            double d = i == 0 ? 0 : 0.20 + 0.13 * r.nextDouble();
            lobe[i] = new double[]{Math.cos(a) * Math.cos(b) * d, Math.sin(b) * d, Math.sin(a) * Math.cos(b) * d * 0.8,
                    i == 0 ? 0.40 : 0.26 + 0.12 * r.nextDouble()};
        }
        double wide = kind == Kind.ASH ? 1.08 : 1.45;
        for (int k = 0; k < N; k++) {
            double z = k * 2.0 / (N - 1) - 1;
            for (int j = 0; j < N; j++) {
                double y = (j * 2.0 / (N - 1) - 1) * squash;
                for (int i = 0; i < N; i++) {
                    double x = i * 2.0 / (N - 1) - 1;
                    double rr = Math.sqrt(x * x + y * y + z * z);
                    if (rr > 0.97) continue;
                    double body = -9;
                    for (double[] l : lobe) {
                        body = Math.max(body, l[3] * wide - Math.sqrt((x - l[0]) * (x - l[0]) + (y - l[1]) * (y - l[1]) + (z - l[2]) * (z - l[2])));
                    }
                    double v;
                    if (kind == Kind.ASH) {
                        // le chou-fleur : des bosses rondes separees par des plis nets
                        double s = 0, a = 0.34, f = 1.9;
                        for (int o = 0; o < 5; o++) {
                            s += a * Math.abs(noise(x * f + ox, y * f + oy + o * 9.1, z * f + oz, 0)) * 1.75;
                            a *= 0.56; f *= 2.05;
                        }
                        v = body + s - 0.135;
                        v = smooth(0.0, 0.05, v) * (0.75 + 0.6 * clamp(v * 3));
                    } else {
                        // des bords effiloches ; le sable file a l'horizontale
                        double sx = kind == Kind.SAND ? 0.55 : 0.8;
                        double wx = fbm(x * 1.7 + ox, y * 1.7 + oy, z * 1.7 + oz, 3, 0.5, 0) * 0.5;
                        double s = fbm((x + wx) * 2.6 * sx + ox, (y - wx) * 2.6 + oy, z * 2.6 + oz, 6, kind == Kind.SAND ? 0.62 : 0.56, 0);
                        v = body + s * (kind == Kind.SAND ? 1.05 : 0.85) + 0.02;
                        v = smooth(0.0, 0.32, v) * (kind == Kind.SAND ? 0.5 : 0.62);
                    }
                    v *= smooth(0.97, 0.78, rr);        // rien ne touche le bord de la case
                    g.d[(k * N + j) * N + i] = (float) v;
                }
            }
        }
        return g;
    }

    static double depth(Grid g, double x, double y, double z, double dx, double dy, double dz, double step, int n) {
        double s = 0;
        for (int i = 1; i <= n; i++) {
            double t = step * (i - 0.4);
            s += g.at(x + dx * t, y + dy * t, z + dz * t);
        }
        return s * step;
    }

    /** Traverse la bouffee : la lumiere (blanche, a teinter), puis la meme avec la braise dans ses plis. */
    static void bake(Kind kind, Grid g, int[] plain, int[] hot) {
        double sigma = kind == Kind.ASH ? 26 : kind == Kind.STORM ? 11 : 9;
        double shade = kind == Kind.ASH ? 9.5 : kind == Kind.STORM ? 5.2 : 4.0;
        double lx = -0.55, ly = 0.74, lz = 0.39;
        int steps = 84;
        double ds = 2.0 / steps;
        float[][] acc = new float[CELL * CELL][];
        IntStream.range(0, CELL).parallel().forEach(py -> {
            for (int px = 0; px < CELL; px++) {
                double x = (px + 0.5) * 2 / CELL - 1, y = 1 - (py + 0.5) * 2 / CELL;
                double tr = 1, lum = 0, er = 0, eg = 0, eb = 0, lumHot = 0;
                for (int s = 0; s < steps && tr > 0.01; s++) {
                    double z = 1 - (s + 0.5) * ds;
                    double d = g.at(x, y, z);
                    if (d < 0.004) continue;
                    double a = 1 - Math.exp(-d * sigma * ds);
                    double key = Math.exp(-shade * depth(g, x, y, z, lx, ly, lz, 0.055, 13));
                    double sky = Math.exp(-shade * 0.8 * depth(g, x, y, z, 0.1, 0.98, 0.17, 0.07, 6));
                    double fill = 0.5 + 0.5 * y;
                    double l = kind == Kind.ASH ? 0.05 + 0.82 * key + 0.16 * sky * (0.4 + 0.6 * fill)
                            : 0.13 + 0.62 * key + 0.25 * sky * (0.4 + 0.6 * fill);
                    lum += tr * a * l;
                    if (hot != null) {
                        // la braise : la ou la matiere est jeune -- dans les plis, et par-dessous
                        double under = Math.exp(-shade * 0.75 * depth(g, x, y, z, 0.15, -0.95, 0.27, 0.06, 9));
                        double fold = 1 - Math.exp(-shade * 0.55 * depth(g, x, y, z, 0, 0, 1, 0.045, 5));
                        double heat = clamp(0.95 * under * (0.62 - 0.45 * y) + 0.85 * fold * fold * (0.55 - 0.45 * y));
                        heat = Math.pow(heat, 1.25);
                        er += tr * a * clamp(heat * 2.3);
                        eg += tr * a * clamp(Math.pow(heat, 1.75) * 1.45);
                        eb += tr * a * clamp(Math.pow(heat, 3.6) * 1.1);
                        lumHot += tr * a * l * 0.42;
                    }
                    tr *= 1 - a;
                }
                double al = 1 - tr;
                acc[py * CELL + px] = new float[]{(float) al, (float) (al > 0.002 ? lum / al : 0),
                        (float) (al > 0.002 ? (er + lumHot) / al : 0), (float) (al > 0.002 ? (eg + lumHot * 0.86) / al : 0),
                        (float) (al > 0.002 ? (eb + lumHot * 0.80) / al : 0)};
            }
        });
        spread(acc);
        for (int i = 0; i < acc.length; i++) {
            float[] c = acc[i];
            plain[i] = argb(c[0], c[1], c[1], c[1]);
            if (hot != null) hot[i] = argb(c[0], c[2], c[3], c[4]);
        }
    }

    /** Les pixels vides prennent la couleur de leurs voisins : sans cela, un lisere sombre au lissage. */
    static void spread(float[][] a) {
        boolean[] known = new boolean[a.length];
        for (int i = 0; i < a.length; i++) known[i] = a[i][0] > 0.02;
        for (int pass = 0; pass < 24; pass++) {
            boolean[] next = known.clone();
            for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++) {
                int i = y * CELL + x;
                if (known[i]) continue;
                float[] sum = new float[5];
                int n = 0;
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                    int u = x + dx, v = y + dy;
                    if (u < 0 || v < 0 || u >= CELL || v >= CELL || !known[v * CELL + u]) continue;
                    for (int c = 1; c < 5; c++) sum[c] += a[v * CELL + u][c];
                    n++;
                }
                if (n > 0) {
                    for (int c = 1; c < 5; c++) a[i][c] = sum[c] / n;
                    next[i] = true;
                }
            }
            known = next;
        }
    }

    static int argb(double a, double r, double g, double b) {
        return (int) Math.round(clamp(a) * 255) << 24 | (int) Math.round(clamp(r) * 255) << 16
                | (int) Math.round(clamp(g) * 255) << 8 | (int) Math.round(clamp(b) * 255);
    }

    static void clouds() {
        for (int i = 0; i < 16; i++) {
            int[] plain = new int[CELL * CELL], hot = new int[CELL * CELL];
            bake(Kind.ASH, grow(Kind.ASH, i), plain, hot);
            put(MASS, i, plain);
            put(MASS, 16 + i, hot);
            bake(Kind.STORM, grow(Kind.STORM, i), plain, null);
            put(MASS, 32 + i, plain);
            bake(Kind.SAND, grow(Kind.SAND, i), plain, null);
            put(MASS, 48 + i, plain);
        }
    }

    static void put(BufferedImage sheet, int cell, int[] px) {
        sheet.setRGB(cell % 8 * CELL, cell / 8 * CELL, CELL, CELL, px, 0, CELL);
    }

    // ================================================================ le feu

    /** Seize images qui bouclent : le bruit monte d'une periode entiere pendant le film. */
    static void fire() {
        int w = 128, h = 256, frames = 16;
        IntStream.range(0, frames).parallel().forEach(f -> {
            double t = f / (double) frames;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / w * 2 - 1, v = 1 - (y + 0.5) / h;               // v : 0 au pied, 1 a la cime
                double heat = 0;
                // deux couches de vitesses differentes, chacune en boucle (le bruit se repete en y tous les 4)
                double warp = loop(u * 1.1, v * 1.8, t, 1) * 0.95 * (0.18 + v);
                double lick = loop(u * 2.6 + 7, v * 3.4, t, 2) * 0.55 * (0.15 + v);
                double uu = u + warp + lick;
                double wide = 0.60 * Math.pow(1 - v * 0.97, 0.75) * (0.55 + 0.45 * smooth(0, 0.22, v)) + 0.03;
                double core = 1 - Math.abs(uu) / wide;
                double tear = 0.5 + 1.1 * loop(u * 2.8 + 3, v * 3.2, t, 2);
                heat = clamp(core * 1.35 - v * 0.95 * (1.05 - tear) - (1 - tear) * v * 1.1 + 0.10);
                heat *= smooth(1.0, 0.72, Math.abs(u)) * smooth(0.99, 0.80, v) * smooth(0.0, 0.16, v);
                double a = clamp(heat * 1.7);
                double r = clamp(0.55 + heat * 1.6), g = clamp(Math.pow(heat, 1.25) * 1.35), b = clamp(Math.pow(heat, 3.0) * 1.2);
                LIGHT.setRGB(f * w + x, y, argb(a, r, g, b));
                LIGHT.setRGB(f * w + x, h + y, argb(a, clamp(Math.pow(heat, 2.6) * 1.1), clamp(0.20 + heat * 1.15), clamp(0.45 + heat * 1.1)));
            }
        });
    }

    /** Un bruit qui defile vers le bas de sa table et revient exactement a son depart en t = 1. */
    static double loop(double x, double y, double t, int speed) {
        double shift = t * 4 * speed;
        double a = fbm(x + 40, y - shift + 64, 3.7, 4, 0.55, 0), b = fbm(x + 40, y - shift + 64 + 4 * speed, 3.7, 4, 0.55, 0);
        return lerp(t, a, b);
    }

    // ================================================================ la lumiere

    static void light() {
        BufferedImage img = LIGHT.getSubimage(0, 512, 1024, 1024);
        // 0,0 : la lueur
        cell(img, 0, 0, 256, 256, (u, v) -> { double r = Math.hypot(u, v); return Math.pow(clamp(1 - r), 2.4); });
        // 256,0 : l'eclat, une etoile a longues branches
        cell(img, 256, 0, 256, 256, (u, v) -> {
            double r = Math.hypot(u, v), out = clamp(1 - r);
            double x = Math.exp(-Math.abs(v) * 34) * Math.pow(clamp(1 - Math.abs(u)), 2.2), y = Math.exp(-Math.abs(u) * 40) * Math.pow(clamp(1 - Math.abs(v) * 1.35), 2.4) * 0.7;
            return clamp((x + y) * out + Math.pow(out, 7) * 1.2);
        });
        // 512,0 : la trainee horizontale (512 x 128)
        cell(img, 512, 0, 512, 128, (u, v) -> Math.pow(clamp(1 - Math.abs(u)), 1.6) * Math.exp(-v * v * 26) );
        // 512,128 : l'etincelle et sa queue (256 x 64), une braise ronde (64 x 64)
        cell(img, 512, 128, 256, 64, (u, v) -> { double t = (u + 1) / 2; double wd = 0.10 + 0.75 * t; return Math.pow(t, 1.7) * smooth(1.0, 0.93, u) * Math.exp(-v * v / (wd * wd) * 5); });
        cell(img, 768, 128, 64, 64, (u, v) -> { double r = Math.hypot(u, v); return clamp(Math.pow(clamp(1 - r), 1.4) * 1.5); });
        // 0,256 : le rayon de lumiere (256 x 512), strie, fondu des quatre cotes
        cell(img, 0, 256, 256, 512, (u, v) -> {
            double ray = 0.55 + 0.75 * fbm(u * 5 + 20, v * 0.35, 2.2, 5, 0.6, 0);
            return clamp(ray) * Math.pow(clamp(1 - Math.abs(u)), 1.35) * smooth(1.0, 0.45, Math.abs(v));
        });
        // 256,256 et 512,256 : les fissures (256 x 256), trois dessins ; 256,512 : l'onde (512 x 512)
        for (int i = 0; i < 3; i++) cracks(img, 256 + i * 256, 256, 256, i);
        cell(img, 256, 512, 512, 512, (u, v) -> {
            double r = Math.hypot(u, v), a = Math.atan2(v, u);
            double cx = Math.cos(a), cy = Math.sin(a);
            double rag = fbm(cx * 2.6 + 9, cy * 2.6 + 9, 1.4, 5, 0.6, 0);
            double edge = 0.80 + rag * 0.16;
            double front = Math.exp(-Math.pow((r - edge) / (r > edge ? 0.022 : 0.10), 2));
            double rays = 0.45 + 0.9 * clamp(0.5 + fbm(cx * 9, cy * 9, r * 1.2, 4, 0.6, 0));
            double wake = smooth(0.15, 0.8, r) * smooth(edge + 0.02, edge - 0.1, r) * 0.34;
            return clamp((front + wake) * rays) * smooth(1.0, 0.95, r);
        });
        // 768,512 : le voile de poussiere au ras du sol (256 x 128) ; 768,640 : la colonne (256 x 384)
        cell(img, 768, 512, 256, 128, (u, v) -> clamp((0.55 + 1.1 * fbm(u * 3 + 5, v * 2, 7.7, 5, 0.6, 0)) * Math.pow(clamp(1 - Math.abs(u)), 0.8) * smooth(-1.0, 0.7, -v) * smooth(1.0, 0.8, Math.abs(v))));
        cell(img, 768, 640, 256, 384, (u, v) -> {
            double swirl = 0.5 + 0.8 * fbm(u * 2.2 + 3, v * 3.0 + u * 1.2, 5.1, 5, 0.6, 0);
            return clamp(swirl * Math.exp(-u * u * 7) * 1.3) * smooth(1.0, 0.7, Math.abs(v));
        });
    }

    interface Field { double at(double u, double v); }

    static void cell(BufferedImage img, int x0, int y0, int w, int h, Field f) {
        for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) {
            double i = clamp(f.at((x + 0.5) * 2 / w - 1, (y + 0.5) * 2 / h - 1));
            // le coeur vire au blanc : la teinte vient du jeu, la chaleur de l'image
            img.setRGB(x0 + x, y0 + y, argb(i, 1, 1, 1));
        }
    }

    /** Des fissures qui partent du centre, se ramifient et s'amincissent. */
    static void cracks(BufferedImage img, int x0, int y0, int size, int seed) {
        Random r = new Random(991 + seed * 31L);
        java.util.List<double[]> seg = new java.util.ArrayList<>();
        int arms = 6 + r.nextInt(3);
        for (int i = 0; i < arms; i++) {
            arm(seg, r, 0, 0, Math.PI * 2 * (i + r.nextDouble() * 0.6) / arms, 0.055, 0.86 * (0.75 + 0.25 * r.nextDouble()), 0);
        }
        for (int y = 2; y < size - 2; y++) for (int x = 2; x < size - 2; x++) {
            double u = (x + 0.5) * 2 / size - 1, v = (y + 0.5) * 2 / size - 1, core = 0, halo = 0;
            for (double[] s : seg) {
                double dx = s[2] - s[0], dy = s[3] - s[1], t = clamp(((u - s[0]) * dx + (v - s[1]) * dy) / (dx * dx + dy * dy));
                double d = Math.hypot(u - s[0] - t * dx, v - s[1] - t * dy), w = s[4];
                core = Math.max(core, smooth(w, w * 0.35, d));
                halo = Math.max(halo, Math.exp(-d / (w * 2.2 + 0.012)) * 0.5);
            }
            double i = clamp(core + halo) * smooth(1.0, 0.75, Math.hypot(u, v));
            img.setRGB(x0 + x, y0 + y, argb(i, 1, 1, 1));
        }
    }

    static void arm(java.util.List<double[]> seg, Random r, double x, double y, double a, double w, double reach, int deep) {
        double done = 0;
        while (done < reach && w > 0.004) {
            double len = 0.05 + r.nextDouble() * 0.06;
            a += (r.nextDouble() - 0.5) * 0.95;
            double nx = x + Math.cos(a) * len, ny = y + Math.sin(a) * len;
            seg.add(new double[]{x, y, nx, ny, w * (0.7 + 0.5 * r.nextDouble()) * 0.5});
            x = nx; y = ny; done += len; w *= 0.90;
            if (deep < 2 && r.nextInt(4) == 0) arm(seg, r, x, y, a + (r.nextBoolean() ? 1 : -1) * (0.6 + r.nextDouble() * 0.7), w * 0.62, (reach - done) * 0.55, deep + 1);
        }
    }

    // ================================================================ le disque, le sable, l'acier

    static void disc() {
        int w = 1024, h = 256;
        BufferedImage img = LIGHT.getSubimage(1024, 512, w, h);
        IntStream.range(0, h).parallel().forEach(y -> {
            double v = (y + 0.5) / h;
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / w;
                double warp = fbm(u * 6, v * 4, 1.1, 3, 0.5, 6) * 0.07;
                double a = fbm(u * 7, (v + warp) * 22, 4.2, 5, 0.62, 7), b = fbm(u * 13, (v + warp) * 58, 8.8, 4, 0.6, 13);
                double i = clamp(0.40 + 1.15 * a + 0.55 * b);
                i = Math.pow(i, 1.5);
                double knots = Math.pow(clamp(0.5 + 1.2 * fbm(u * 9, v * 12, 12.5, 4, 0.55, 9)), 4) * 0.9;
                img.setRGB(x, y, argb(clamp(i + knots), 1, 1, 1));
            }
        });
    }

    static void sand() {
        int w = 1024, h = 512;
        BufferedImage img = MASS.getSubimage(0, 2048, w, h);
        IntStream.range(0, h).parallel().forEach(y -> {
            double v = (y + 0.5) / h;
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / w;
                double wx = fbm(u * 5, v * 5, 2.2, 3, 0.5, 5) * 0.10, wy = fbm(u * 5, v * 5, 6.1, 3, 0.5, 5) * 0.10;
                double body = fbm(u * 6 + wx * 6, (v + wy) * 9, 3.3, 6, 0.58, 6);
                double thread = fbm(u * 9, (v + wy * 0.6) * 60, 9.4, 4, 0.6, 9);
                double d = clamp(0.60 + 1.20 * body + 0.42 * thread);
                double a = 0.10 + 0.90 * smooth(0.14, 0.82, d);
                double l = clamp(0.66 + 0.95 * body + 0.50 * thread - 0.18 * wy * 8);
                img.setRGB(x, y, argb(a, l, l, l));
            }
        });
    }

    /** L'acier noir des chaines : 64 x 64 au grain du jeu (peu de teintes, aretes nettes), agrandi quatre fois sans lissage. */
    static void chain() {
        int s = 64;
        Random r = new Random(5);
        for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) {
            int bx = x % 16;
            double n = fbm(x * 0.21, y * 0.13, 1.5, 4, 0.6, 0), g = r.nextDouble() * 0.05;
            double l = 0.42 + n * 0.30 + g;
            if (bx == 0 || bx == 1) l += 0.24; else if (bx == 15) l -= 0.18; else if (bx == 14) l -= 0.10;
            if (fbm(x * 0.35 + 30, y * 0.35, 8, 3, 0.6, 0) > 0.26) l += 0.16;                  // un eclat de metal vif
            double rust = clamp(fbm(x * 0.28 + 9, y * 0.07, 4, 3, 0.6, 0) * 3 - 0.45);
            double q = Math.round(clamp(l) * 18) / 18.0;
            int c = argb(1, q * (1 + rust * 0.45), q * (1 + rust * 0.04), q * (1.06 - rust * 0.25));
            for (int j = 0; j < 4; j++) for (int i = 0; i < 4; i++) MASS.setRGB(1024 + x * 4 + i, 2048 + y * 4 + j, c);
        }
        rocks();
        // le voile rond (sombre, fondu), l'ombre du trou noir (nette), un aplat
        for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) {
            double u = (x + 0.5) / 128 - 1, v = (y + 0.5) / 128 - 1, d = Math.hypot(u, v);
            double soft = Math.pow(clamp(1 - d), 1.6), grain = 1 + 0.10 * fbm(u * 4 + 9, v * 4 + 9, 2.2, 4, 0.55, 0);
            MASS.setRGB(1280 + x, 2048 + y, argb(clamp(soft * grain), 1, 1, 1));
            MASS.setRGB(1024 + x, 2304 + y, argb(smooth(0.985, 0.955, d), 1, 1, 1));
            MASS.setRGB(1280 + x, 2304 + y, 0xFFFFFFFF);
        }
        magma();
    }

    /** Quatre roches de 16 x 16, dessinees au pixel, agrandies seize fois : basalte, pierre du vide, ardoise ferree, gres. */
    static void rocks() {
        double[][][] tones = {
                {{.20, .19, .21}, {.26, .25, .27}, {.32, .31, .33}, {.38, .36, .38}, {.62, .30, .12}},
                {{.10, .06, .16}, {.15, .09, .24}, {.21, .13, .33}, {.29, .18, .44}, {.62, .34, .95}},
                {{.20, .20, .23}, {.26, .26, .30}, {.33, .33, .37}, {.42, .42, .47}, {.30, .62, .72}},
                {{.62, .50, .32}, {.72, .59, .39}, {.80, .67, .46}, {.88, .76, .55}, {.52, .33, .18}}};
        for (int k = 0; k < 4; k++) {
            Random r = new Random(400 + k);
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                double n = fbm(x * 0.33 + k * 9, y * (k == 3 ? 0.62 : 0.33), k, 3, 0.6, 0) * 1.5 + 0.5 + (r.nextDouble() - 0.5) * 0.28;
                int t = (int) Math.max(0, Math.min(3, n * 4));
                if (x == 0 || y == 0) t = Math.min(3, t + 1);
                if (x == 15 || y == 15) t = Math.max(0, t - 1);
                if (Math.abs(fbm(x * 0.22 + 40 + k * 7, y * 0.22, 5, 2, 0.5, 0)) < 0.022) t = 4;             // une veine
                int c = argb(1, tones[k][t][0], tones[k][t][1], tones[k][t][2]);
                for (int j = 0; j < 16; j++) for (int i = 0; i < 16; i++) MASS.setRGB(1536 + k % 2 * 256 + x * 16 + i, 2048 + k / 2 * 256 + y * 16 + j, c);
            }
        }
    }

    /** La lave prise en bloc : une croute sombre, ouverte sur le vif. 16 x 16, agrandi huit fois, dans l'aplat blanc. */
    static void magma() {
        double[][] t = {{.42, .12, .04}, {.72, .20, .04}, {.96, .42, .06}, {1, .70, .20}, {1, .94, .62}};
        Random r = new Random(77);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double n = 1 - Math.abs(fbm(x * 0.21 + 3, y * 0.21, 6.4, 3, 0.55, 0)) * 4.2 + (r.nextDouble() - 0.5) * 0.22;
            double[] c = t[(int) Math.max(0, Math.min(4, n * 5))];
            for (int j = 0; j < 8; j++) for (int i = 0; i < 8; i++) MASS.setRGB(1404 + x * 8 + i, 2428 + y * 8 + j, argb(1, c[0], c[1], c[2]));
        }
    }

    /** Quatre eclairs de 256 x 768 : un trait brise, ses branches, sa lueur. */
    static void bolts() {
        IntStream.range(0, 4).parallel().forEach(k -> {
            Random r = new Random(77 + k * 13L);
            java.util.List<double[]> seg = new java.util.ArrayList<>();
            strike(seg, r, 128, 6, 128 + (r.nextDouble() - 0.5) * 90, 760, 3.0, 0);
            for (int y = 0; y < 768; y++) for (int x = 0; x < 256; x++) {
                double core = 0, halo = 0;
                for (double[] s : seg) {
                    double dx = s[2] - s[0], dy = s[3] - s[1], t = clamp(((x - s[0]) * dx + (y - s[1]) * dy) / (dx * dx + dy * dy + 1e-9));
                    double d = Math.hypot(x - s[0] - t * dx, y - s[1] - t * dy);
                    core = Math.max(core, smooth(s[4] * 1.25, s[4] * 0.45, d));
                    halo = Math.max(halo, (0.30 * Math.exp(-d / (s[4] * 2.0)) + 0.22 * Math.exp(-d / (s[4] * 9))) * Math.min(1, s[4] / 1.6));
                }
                double edge = smooth(0, 26, x) * smooth(255, 229, x) * smooth(0, 14, y) * smooth(767, 740, y);
                LIGHT.setRGB(1024 + k * 256 + x, 1024 + y, argb(clamp(core + halo) * edge, 1, 1, 1));
            }
        });
    }

    static void strike(java.util.List<double[]> seg, Random r, double x0, double y0, double x1, double y1, double w, int deep) {
        int n = Math.max(3, (int) (Math.hypot(x1 - x0, y1 - y0) / 17));
        double x = x0, y = y0, drift = 0;
        for (int i = 1; i <= n; i++) {
            double t = i / (double) n;
            drift = drift * 0.72 + (r.nextDouble() - 0.5) * 30;
            double nx = i == n ? x1 : lerp(t, x0, x1) + drift, ny = i == n ? y1 : lerp(t, y0, y1) + (r.nextDouble() - 0.5) * 7;
            double thin = w * (deep == 0 ? 1 - 0.35 * t : 1 - 0.8 * t);
            seg.add(new double[]{x, y, nx, ny, Math.max(0.7, thin)});
            x = nx; y = ny;
            if (deep < 2 && r.nextInt(deep == 0 ? 5 : 4) == 0 && t < 0.85) {
                double side = r.nextBoolean() ? 1 : -1, len = (1 - t) * (y1 - y0) * (0.25 + 0.35 * r.nextDouble()) + 20;
                strike(seg, r, x, y, Math.max(18, Math.min(238, x + side * len * (0.35 + 0.5 * r.nextDouble()))), y + len, thin * 0.5, deep + 1);
            }
        }
    }

    static void write(BufferedImage img, String name) throws Exception {
        File f = new File(OUT + name + ".png");
        f.getParentFile().mkdirs();
        ImageIO.write(img, "png", f);
        System.out.println(f + " " + img.getWidth() + "x" + img.getHeight() + " " + f.length() / 1024 + " Ko");
    }

    public static void main(String[] args) throws Exception {
        long t = System.nanoTime();
        String what = args.length == 0 ? "tout" : args[0];
        if (what.equals("detail")) {                       // le sable, l'acier et les roches seuls : les bouffees restent
            MASS.setData(ImageIO.read(new File(OUT + "arena_mass.png")).getData());
            sand();
            chain();
            write(MASS, "arena_mass");
        } else if (!what.equals("lumiere")) {
            clouds();
            sand();
            chain();
            write(MASS, "arena_mass");
        }
        if (!what.equals("matiere") && !what.equals("detail")) {
            fire();
            light();
            disc();
            bolts();
            write(LIGHT, "arena_light");
        }
        System.out.printf("%.1f s%n", (System.nanoTime() - t) / 1e9);
    }
}
