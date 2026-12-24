package com.emerald.client.arena;

import java.util.Arrays;

/**
 * LA TOILE DES PHENOMENES DE L'ARENE (cahier §133) : elle recoit des images posees dans le monde, l'arene pour origine,
 * et les range en quatre couches. AUCUNE CLASSE DE MINECRAFT ICI : tools/ArenaBench.java dessine les memes scenes hors
 * du jeu, sur de vraies images du jeu, en quelques secondes.
 *
 * Les couleurs se donnent telles qu'on veut les VOIR (0 a 1, plus de 1 pour ce qui eblouit) : le moteur (Stage) dessine
 * apres le pack de shaders, sur l'image finie, et rien ne les change plus.
 */
public final class Canvas {

    /** Ce qui assombrit le fond ; la lumiere derriere ; la matiere, triee ; la lumiere devant. */
    public static final int VEIL = 0;
    public static final int BACK = 1;
    public static final int MASS = 2;
    public static final int FRONT = 3;
    /** Ce qui courbe l'image : le trou noir, une onde de choc, l'air brulant. */
    public static final int WARP = 4;
    /** Un coin : place (3), image (2), couleur (4), douceur au contact du decor, ce qu'il cache, planche. */
    public static final int CORNER = 12;
    public static final int STRIDE = 4 * CORNER;
    /** Les lumieres posees dans l'arene qui eclairent la roche : huit nombres chacune. */
    public static final int LAMPS = 8;

    /** Une case d'une planche. */
    public record Cell(float u0, float v0, float u1, float v1) {
    }

    private static Cell mass(int x, int y, int w, int h) {
        return new Cell((x + 0.6F) / 2048F, (y + 0.6F) / 2560F, (x + w - 0.6F) / 2048F, (y + h - 0.6F) / 2560F);
    }

    private static Cell light(int x, int y, int w, int h) {
        return new Cell((x + 0.6F) / 2048F, (y + 0.6F) / 2048F, (x + w - 0.6F) / 2048F, (y + h - 0.6F) / 2048F);
    }

    // la planche qui cache (arena_mass.png)
    public static final int ASH = 0;
    public static final int HOT = 16;
    public static final int STORM = 32;
    public static final int SAND = 48;
    private static final Cell[] PUFFS = new Cell[64];
    public static final Cell SHEET = mass(0, 2048, 1024, 512);
    public static final Cell STEEL = mass(1024, 2048, 256, 256);
    public static final Cell SOFT = mass(1280, 2048, 256, 256);
    public static final Cell DISC = mass(1024, 2304, 256, 256);
    public static final Cell PLAIN = mass(1300, 2324, 64, 64);
    /** Quatre roches au grain du jeu : basalte, pierre du vide, ardoise ferree, gres. */
    public static final Cell[] ROCKS = {mass(1536, 2048, 256, 256), mass(1792, 2048, 256, 256), mass(1536, 2304, 256, 256), mass(1792, 2304, 256, 256)};

    /** La lave prise en bloc. */
    public static final Cell MAGMA = mass(1404, 2428, 128, 128);

    // la planche qui s'ajoute (arena_light.png)
    public static final Cell GLOW = light(0, 512, 256, 256);
    public static final Cell STAR = light(256, 512, 256, 256);
    public static final Cell STREAK = light(512, 512, 512, 128);
    public static final Cell DART = light(512, 640, 256, 64);
    public static final Cell EMBER = light(768, 640, 64, 64);
    public static final Cell RAY = light(0, 768, 256, 512);
    public static final Cell[] CRACKS = {light(256, 768, 256, 256), light(512, 768, 256, 256), light(768, 768, 256, 256)};
    public static final Cell SHOCK = light(256, 1024, 512, 512);
    public static final Cell DUST = light(768, 1024, 256, 128);
    public static final Cell PILLAR = light(768, 1152, 256, 384);
    public static final Cell SWIRL = light(1024, 512, 1024, 256);
    public static final Cell[] BOLTS = {light(1024, 1024, 256, 768), light(1280, 1024, 256, 768), light(1536, 1024, 256, 768), light(1792, 1024, 256, 768)};
    private static final Cell[] FLAMES = new Cell[32];

    static {
        for (int i = 0; i < 64; i++) {
            PUFFS[i] = mass(i % 8 * 256, i / 8 * 256, 256, 256);
        }
        for (int i = 0; i < 32; i++) {
            FLAMES[i] = light(i % 16 * 128, i / 16 * 256, 128, 256);
        }
    }

    /** L'image du feu (ou du feu d'ame) a un instant, en secondes ; « seed » decale le film. */
    public static Cell flame(double time, int seed, boolean soul) {
        int f = Math.floorMod((int) Math.floor(time * 15 + seed * 5), 16);
        return FLAMES[soul ? 16 + f : f];
    }

    // ---------------------------------------------------------------- l'oeil, la lumiere du moment

    /** L'oeil, par rapport au centre du sol de l'arene. */
    public double ex;
    public double ey;
    public double ez;
    /** De nuit 0, en plein jour 1. */
    public float day = 1;
    /** D'ou vient la lumiere (le soleil, ou la lune). */
    public double sunX = 0.5;
    public double sunY = 0.8;
    public double sunZ = 0.3;
    /** Le soleil la ou il est vraiment, celui des ombres portees (Daylight.path) : un ciel peint le met a cette place. */
    public double trueX;
    public double trueY = 1;
    public double trueZ;
    /** Sa couleur, et celle du ciel, telles qu'on les voit sur un objet blanc. */
    public final float[] sun = {1, 1, 1};
    public final float[] sky = {0.5F, 0.6F, 0.8F};
    /** Le vent : en travers du regard de qui vient du village, pour que le panache se voie de profil. */
    public double windX = 0.70;
    public double windZ = 0.714;
    /** Rien de ce qui cache ne vient plus pres de l'oeil que cela : le combat reste visible. */
    public double clear = 14;
    /** La hauteur du sol ou se tient l'oeil : une nappe de brume dort plus bas que lui, jamais sur lui. */
    public double ground = 100;
    /** Sur combien de blocs, au-dela, elle revient. Les dangers du sol, eux, se voient de tout pres (Strikes). */
    public double fade = 22;

    /** Sur combien de blocs une image s'efface au contact du decor : une fumee ne se coupe pas net contre un rocher. */
    public float soft = 2;
    /**
     * Ce qu'une lumiere cache de ce qui est derriere : 0, elle s'ajoute ; 1, elle le remplace. De jour une flamme cache un
     * peu le ciel -- ajoutee a du bleu clair, elle devenait rose et blanche.
     */
    public float solid;
    /** L'air de l'arene. */
    public final Mood mood = new Mood();
    /** Ce qui abrite de la pluie et de la cendre autour de l'oeil ; null : rien. */
    public Roof roof;
    /** Place par rapport a l'oeil, portee, couleur, rien. */
    public final float[] lamps = new float[LAMPS * 8];
    public int lampCount;

    /** Les failles du sol (cahier §134) : place par rapport a l'oeil, sorte, trou, fissures, age, graine, taille, eclat. */
    public static final int GATES = 8;
    public static final int GATE = 10;
    public final float[] gates = new float[GATES * GATE];
    /** Ce qu'on voit au travers de chacune ; null : une lumiere. Et sous quel ciel : sa lumiere, son horizon, son zenith. */
    public final Sight[] sights = new Sight[GATES];
    public final float[] placeLight = {0.62F, 0.56F, 0.80F};
    public final float[] placeAir = {0.44F, 0.25F, 0.60F};
    public final float[] placeTop = {0.10F, 0.05F, 0.22F};
    public int gateCount;

    /** Les fentes du sol (cahier §134, les Meteores) : des lignes brisees que la carte graphique peint sur le relief. */
    public static final int CLEFTS = 3;
    public static final int CLEFT_POINTS = 54;
    /** Par point : sa place depuis l'oeil et sa demi-largeur ; puis quand la fente y passe, et si un autre trait y commence. */
    public final float[][] cleftAt = new float[CLEFTS][CLEFT_POINTS * 4];
    public final float[][] cleftWhen = new float[CLEFTS][CLEFT_POINTS * 2];
    public final int[] cleftPoints = new int[CLEFTS];
    /** Jusqu'ou elle a couru, sa chaleur, celle du fond, ce qu'il reste d'elle ; sa graine, la profondeur du trou, l'eclat du bout qui court. */
    public final float[][] cleftIs = new float[CLEFTS][8];
    public int cleftCount;

    private final float[][] data = new float[5][STRIDE * 256];
    private final int[] count = new int[5];
    private long[] order = new long[256];

    public void begin(double x, double y, double z) {
        this.ex = x;
        this.ey = y;
        this.ez = z;
        Arrays.fill(this.count, 0);
        this.soft = 2;
        this.solid = 0.6F * this.day;
        this.lampCount = 0;
        this.gateCount = 0;
        this.cleftCount = 0;
        this.roof = null;
        this.mood.clear();
        this.mood.sunlit = this.day;
    }

    /**
     * Une faille dans l'air, son pied pose en (x, y, z). A donner de la plus lointaine a la plus proche.
     *
     * @param kind  0 un lieu utile, 1 un repaire, 2 le ciel, 3 le retour
     * @param open  le trou, de 0 a 1 ; « crack » les fissures ; « flash » l'instant ou elle cede
     * @param age   depuis combien de secondes elle est ouverte
     * @param tall  1 : quatre blocs et demi de haut
     * @param sight ce qu'on voit au travers, ou null
     */
    public void gate(int kind, double x, double y, double z, double open, double crack, double flash, double age, double seed, double tall,
                     Sight sight) {
        if (this.gateCount >= GATES || open < 0.004 && crack < 0.004) {
            return;
        }
        this.sights[this.gateCount] = sight;
        int i = this.gateCount++ * GATE;
        float[] d = this.gates;
        d[i] = (float) (x - this.ex);
        d[i + 1] = (float) (y + 2.12 * tall - this.ey);
        d[i + 2] = (float) (z - this.ez);
        d[i + 3] = kind;
        d[i + 4] = (float) open;
        d[i + 5] = (float) crack;
        d[i + 6] = (float) age;
        d[i + 7] = (float) seed;
        d[i + 8] = (float) tall;
        d[i + 9] = (float) flash;
    }

    /** Commence une fente : ses points se donnent ensuite, trait par trait ({@link #cleft}). Faux : il y en a deja trop. */
    public boolean cleave(double reach, double heat, double floor, double left, double seed, double depth, double front) {
        if (this.cleftCount >= CLEFTS || left < 0.004) {
            return false;
        }
        int i = this.cleftCount++;
        this.cleftPoints[i] = 0;
        float[] k = this.cleftIs[i];
        k[0] = (float) reach;
        k[1] = (float) heat;
        k[2] = (float) floor;
        k[3] = (float) left;
        k[4] = (float) seed;
        k[5] = (float) depth;
        k[6] = (float) front;
        return true;
    }

    /** Un point de la fente commencee ; « when » : quand elle y passe, de 0 a 1 ; « first » : un autre trait commence ici. */
    public void cleft(double x, double y, double z, double half, double when, boolean first) {
        int i = this.cleftCount - 1;
        int n = this.cleftPoints[i];
        if (n >= CLEFT_POINTS) {
            return;
        }
        this.cleftPoints[i]++;
        float[] at = this.cleftAt[i];
        at[n * 4] = (float) (x - this.ex);
        at[n * 4 + 1] = (float) (y - this.ey);
        at[n * 4 + 2] = (float) (z - this.ez);
        at[n * 4 + 3] = (float) half;
        this.cleftWhen[i][n * 2] = (float) when;
        this.cleftWhen[i][n * 2 + 1] = first ? 1 : 0;
    }

    /** Une lumiere qui eclaire vraiment la roche, les murs et les creatures autour d'elle. */
    public void lamp(double x, double y, double z, double reach, float r, float g, float b) {
        if (this.lampCount >= LAMPS || r + g + b < 0.004F) {
            return;
        }
        int i = this.lampCount++ * 8;
        this.lamps[i] = (float) (x - this.ex);
        this.lamps[i + 1] = (float) (y - this.ey);
        this.lamps[i + 2] = (float) (z - this.ez);
        this.lamps[i + 3] = (float) reach;
        this.lamps[i + 4] = r;
        this.lamps[i + 5] = g;
        this.lamps[i + 6] = b;
    }

    /**
     * Sous le ciel de l'arene, le jour du dehors n'entre plus : la matiere prend la lumiere d'ici. Sans quoi une fumee
     * blanchie par le soleil montait dans un ciel de braise.
     *
     * @param keep ce qui reste du soleil
     */
    public void under(double k, double keep, double r, double g, double b) {
        float left = (float) lerp(k, 1, keep);
        for (int i = 0; i < 3; i++) {
            this.sun[i] *= left;
        }
        this.sky[0] = (float) lerp(k, this.sky[0], r);
        this.sky[1] = (float) lerp(k, this.sky[1], g);
        this.sky[2] = (float) lerp(k, this.sky[2], b);
        this.day *= left;
        this.solid = 0.6F * this.day;
    }

    public int count(int layer) {
        return this.count[layer];
    }

    public float[] data(int layer) {
        return this.data[layer];
    }

    /** L'ordre de dessin d'une couche : la matiere, du plus loin au plus pres. Le rang est dans les 32 bits du bas. */
    public long[] order(int layer) {
        int n = this.count[layer];
        if (this.order.length < n) {
            this.order = new long[n * 2];
        }
        float[] d = this.data[layer];
        for (int i = 0; i < n; i++) {
            double far = 0;
            if (layer == MASS) {
                double x = 0;
                double y = 0;
                double z = 0;
                for (int c = 0; c < 4; c++) {
                    x += d[i * STRIDE + c * CORNER];
                    y += d[i * STRIDE + c * CORNER + 1];
                    z += d[i * STRIDE + c * CORNER + 2];
                }
                far = Math.sqrt(x * x + y * y + z * z) / 4;
            }
            this.order[i] = (long) (4.0e6 - Math.min(far, 3.9e6) * 256) << 32 | i;
        }
        if (layer == MASS) {
            Arrays.sort(this.order, 0, n);
        }
        return this.order;
    }

    // ---------------------------------------------------------------- les images

    private float[] now;
    private int at;
    private float contact;
    private float hides;
    private float sheet;

    private void open(int layer) {
        int i = this.count[layer]++;
        if (this.data[layer].length < (i + 1) * STRIDE) {
            this.data[layer] = Arrays.copyOf(this.data[layer], this.data[layer].length * 2);
        }
        this.now = this.data[layer];
        this.at = i * STRIDE;
        this.contact = this.soft;
        this.sheet = layer == VEIL || layer == MASS ? 0 : 1;
        this.hides = layer == VEIL || layer == MASS ? 1 : this.solid;
    }

    private void put(double x, double y, double z, float u, float v, float r, float g, float b, float a) {
        float[] d = this.now;
        int i = this.at;
        d[i] = (float) (x - this.ex);
        d[i + 1] = (float) (y - this.ey);
        d[i + 2] = (float) (z - this.ez);
        d[i + 3] = u;
        d[i + 4] = v;
        d[i + 5] = Math.max(0, r);
        d[i + 6] = Math.max(0, g);
        d[i + 7] = Math.max(0, b);
        d[i + 8] = Math.max(0, Math.min(1, a));
        d[i + 9] = this.contact;
        d[i + 10] = this.hides;
        d[i + 11] = this.sheet;
        this.at = i + CORNER;
    }

    /** Un quad quelconque, une couleur a chaque bout (« 0 » : cote u0, « 1 » : cote u1). */
    public void quad(int layer, double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz,
                     double dx, double dy, double dz, float u0, float v0, float u1, float v1,
                     float r0, float g0, float b0, float a0, float r1, float g1, float b1, float a1) {
        if (a0 < 0.004F && a1 < 0.004F) {
            return;
        }
        open(layer);
        put(ax, ay, az, u0, v1, r0, g0, b0, a0);
        put(bx, by, bz, u1, v1, r1, g1, b1, a1);
        put(cx, cy, cz, u1, v0, r1, g1, b1, a1);
        put(dx, dy, dz, u0, v0, r0, g0, b0, a0);
    }

    /** Comme « quad », une couleur a chaque coin (rouge, vert, bleu, opacite, dans l'ordre a b c d). */
    public void patch(int layer, double[] p, float u0, float v0, float u1, float v1, float[] c) {
        open(layer);
        put(p[0], p[1], p[2], u0, v1, c[0], c[1], c[2], c[3]);
        put(p[3], p[4], p[5], u1, v1, c[4], c[5], c[6], c[7]);
        put(p[6], p[7], p[8], u1, v0, c[8], c[9], c[10], c[11]);
        put(p[9], p[10], p[11], u0, v0, c[12], c[13], c[14], c[15]);
    }

    // les deux axes d'une image tournee vers l'oeil
    private double rx;
    private double ry;
    private double rz;
    private double ux;
    private double uy;
    private double uz;

    /**
     * Les axes d'une image qui regarde l'oeil. Au-dessus de la tete, « le haut » n'a plus de sens : l'image prend peu a peu
     * un axe a elle (« own »), sans quoi toutes tourneraient ensemble quand on passe dessous.
     */
    private double axes(double x, double y, double z, double roll, double own) {
        double dx = x - this.ex;
        double dy = y - this.ey;
        double dz = z - this.ez;
        double d = Math.max(1.0e-6, Math.sqrt(dx * dx + dy * dy + dz * dz));
        dx /= d;
        dy /= d;
        dz /= d;
        double w = smooth(0.80, 0.97, Math.abs(dy));
        double sx = -dz * (1 - w) + Math.cos(own) * w;
        double sy = 0;
        double sz = dx * (1 - w) + Math.sin(own) * w;
        double k = sx * dx + sz * dz;
        sx -= k * dx;
        sy -= k * dy;
        sz -= k * dz;
        double n = Math.max(1.0e-6, Math.sqrt(sx * sx + sy * sy + sz * sz));
        sx /= n;
        sy /= n;
        sz /= n;
        double tx = sy * dz - sz * dy;
        double ty = sz * dx - sx * dz;
        double tz = sx * dy - sy * dx;
        double c = Math.cos(roll);
        double s = Math.sin(roll);
        this.rx = sx * c + tx * s;
        this.ry = sy * c + ty * s;
        this.rz = sz * c + tz * s;
        this.ux = tx * c - sx * s;
        this.uy = ty * c - sy * s;
        this.uz = tz * c - sz * s;
        return d;
    }

    private void facing(int layer, Cell c, double x, double y, double z, double half, double tall, boolean flip,
                        float r, float g, float b, float a) {
        double wx = this.rx * half;
        double wy = this.ry * half;
        double wz = this.rz * half;
        double hx = this.ux * tall;
        double hy = this.uy * tall;
        double hz = this.uz * tall;
        quad(layer, x - wx - hx, y - wy - hy, z - wz - hz, x + wx - hx, y + wy - hy, z + wz - hz,
                x + wx + hx, y + wy + hy, z + wz + hz, x - wx + hx, y - wy + hy, z - wz + hz,
                flip ? c.u1 : c.u0, c.v0, flip ? c.u0 : c.u1, c.v1, r, g, b, a, r, g, b, a);
    }

    /**
     * Une bouffee de fumee. Sa lumiere est peinte a gauche : l'image se retourne pour que le cote clair soit celui du soleil.
     *
     * @param kind {@link #ASH}, {@link #HOT}, {@link #STORM} ou {@link #SAND}
     */
    public void puff(int kind, int shape, double x, double y, double z, double radius, double flat, double roll,
                     float r, float g, float b, float a) {
        if (a < 0.004F) {
            return;
        }
        double d = axes(x, y, z, roll, shape * 2.399);
        // trop pres, elle s'efface : on se bat dessous, on ne vit pas dedans
        a *= (float) smooth(this.clear, this.clear + this.fade, d - radius * 0.55);
        if (a < 0.004F) {
            return;
        }
        boolean flip = this.rx * this.sunX + this.rz * this.sunZ > 0;
        float before = this.soft;
        this.soft = (float) Math.max(Math.min(1.5, radius * 0.8), radius * 0.45);
        // un puits de forme : la case de 256 garde un bord vide
        facing(MASS, PUFFS[kind + (shape & 15)], x, y, z, radius * 1.28, radius * 1.28 * flat, flip, r, g, b, a);
        this.soft = before;
    }

    /** Une image de lumiere tournee vers l'oeil. */
    public void light(int layer, Cell c, double x, double y, double z, double half, double tall, double roll,
                      float r, float g, float b, float a) {
        axes(x, y, z, roll, 0);
        facing(layer, c, x, y, z, half, tall, false, r, g, b, a);
    }

    /** Une image posee a plat : une onde qui court a l'horizontale. */
    public void flat(int layer, Cell c, double x, double y, double z, double radius, double roll, float r, float g, float b, float a) {
        double s = Math.sin(roll) * radius;
        double k = Math.cos(roll) * radius;
        quad(layer, x - k + s, y, z - s - k, x + k + s, y, z + s - k, x + k - s, y, z + s + k, x - k - s, y, z - s + k,
                c.u0, c.v0, c.u1, c.v1, r, g, b, a, r, g, b, a);
    }

    /** Nul contre l'oeil, entier plus loin : une nappe ne doit pas barrer la vue de qui la traverse. */
    public double near(double x, double y, double z, double from, double to) {
        x -= this.ex;
        y -= this.ey;
        z -= this.ez;
        return smooth(from, to, Math.sqrt(x * x + y * y + z * z));
    }

    public void glow(int layer, double x, double y, double z, double radius, float r, float g, float b, float a) {
        light(layer, GLOW, x, y, z, radius, radius, 0, r, g, b, a);
    }

    /** Une image debout sur son pied, qui ne tourne vers l'oeil qu'autour de la verticale : une flamme, un rayon. */
    public void standing(int layer, Cell c, double x, double y, double z, double half, double tall, float r, float g, float b, float a) {
        double dx = x - this.ex;
        double dz = z - this.ez;
        double d = Math.max(1.0e-6, Math.sqrt(dx * dx + dz * dz));
        double wx = -dz / d * half;
        double wz = dx / d * half;
        quad(layer, x - wx, y, z - wz, x + wx, y, z + wz, x + wx, y + tall, z + wz, x - wx, y + tall, z - wz,
                c.u0, c.v0, c.u1, c.v1, r, g, b, a, r, g, b, a);
    }

    /** Une bande d'un point a l'autre, tournee vers l'oeil ; u0 au depart, u1 a l'arrivee. */
    public void strip(int layer, Cell c, double ax, double ay, double az, double bx, double by, double bz, double wa, double wb,
                      float r0, float g0, float b0, float a0, float r1, float g1, float b1, float a1) {
        strip(layer, c.u0, c.v0, c.u1, c.v1, ax, ay, az, bx, by, bz, wa, wb, r0, g0, b0, a0, r1, g1, b1, a1);
    }

    public void strip(int layer, float u0, float v0, float u1, float v1, double ax, double ay, double az, double bx, double by, double bz,
                      double wa, double wb, float r0, float g0, float b0, float a0, float r1, float g1, float b1, float a1) {
        double dx = bx - ax;
        double dy = by - ay;
        double dz = bz - az;
        double mx = (ax + bx) / 2 - this.ex;
        double my = (ay + by) / 2 - this.ey;
        double mz = (az + bz) / 2 - this.ez;
        double sx = dy * mz - dz * my;
        double sy = dz * mx - dx * mz;
        double sz = dx * my - dy * mx;
        double n = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (n < 1.0e-9) {
            return;
        }
        sx /= n;
        sy /= n;
        sz /= n;
        quad(layer, ax - sx * wa, ay - sy * wa, az - sz * wa, bx - sx * wb, by - sy * wb, bz - sz * wb,
                bx + sx * wb, by + sy * wb, bz + sz * wb, ax + sx * wa, ay + sy * wa, az + sz * wa,
                u0, v0, u1, v1, r0, g0, b0, a0, r1, g1, b1, a1);
    }

    /** Un eclair d'un point a l'autre : une des quatre images, sa longueur dans la hauteur de l'image. */
    public void bolt(int shape, double ax, double ay, double az, double bx, double by, double bz, double half,
                     float r, float g, float b, float a) {
        Cell c = BOLTS[shape & 3];
        double dx = bx - ax;
        double dy = by - ay;
        double dz = bz - az;
        double mx = (ax + bx) / 2 - this.ex;
        double my = (ay + by) / 2 - this.ey;
        double mz = (az + bz) / 2 - this.ez;
        double sx = dy * mz - dz * my;
        double sy = dz * mx - dx * mz;
        double sz = dx * my - dy * mx;
        double n = Math.max(1.0e-9, Math.sqrt(sx * sx + sy * sy + sz * sz)) / half;
        sx /= n;
        sy /= n;
        sz /= n;
        quad(FRONT, bx - sx, by - sy, bz - sz, bx + sx, by + sy, bz + sz, ax + sx, ay + sy, az + sz, ax - sx, ay - sy, az - sz,
                c.u0, c.v0, c.u1, c.v1, r, g, b, a, r, g, b, a);
    }

    // ---------------------------------------------------------------- la lumiere du moment sur la matiere

    private final float[] lit = new float[3];

    /**
     * La couleur d'une matiere sous la lumiere du moment. La bouffee porte deja sa petite ombre ; ceci donne la GRANDE,
     * celle de toute la forme : un cote au soleil, un cote a l'ombre.
     *
     * @param nx vers ou regarde cette partie de la forme (longueur un)
     */
    public float[] lit(float r, float g, float b, double nx, double ny, double nz) {
        double k = nx * this.sunX + ny * this.sunY + nz * this.sunZ;
        float key = (float) (0.30 + 0.70 * clamp(0.5 + 0.62 * k));
        float amb = (float) (0.62 + 0.38 * ny);
        this.lit[0] = r * (this.sun[0] * key + this.sky[0] * amb);
        this.lit[1] = g * (this.sun[1] * key + this.sky[1] * amb);
        this.lit[2] = b * (this.sun[2] * key + this.sky[2] * amb);
        return this.lit;
    }

    // ---------------------------------------------------------------- les cubes

    private final double[] turn = new double[9];
    private final double[] face = new double[12];
    private final float[] tint = new float[16];

    /** Un bloc arrache qui tourne sur lui-meme ; ses faces prennent la lumiere du moment, et une lueur par-dessous. */
    public void cube(Cell c, double x, double y, double z, double half, double spin, double tilt, float r, float g, float b, float a,
                     float ur, float ug, float ub) {
        cube(c, x, y, z, half, spin, tilt, r, g, b, a, ur, ug, ub, 0);
    }

    public void cube(Cell c, double x, double y, double z, double half, double spin, double tilt, float r, float g, float b, float a,
                     float ur, float ug, float ub, double whole) {
        double cs = Math.cos(spin);
        double sn = Math.sin(spin);
        double ct = Math.cos(tilt);
        double st = Math.sin(tilt);
        double[] m = this.turn;
        m[0] = cs;
        m[1] = 0;
        m[2] = sn;
        m[3] = sn * st;
        m[4] = ct;
        m[5] = -cs * st;
        m[6] = -sn * ct;
        m[7] = st;
        m[8] = cs * ct;
        box(c, x, y, z, m, half, half, half, half * 2, r, g, b, a, ur, ug, ub, whole);
    }

    /**
     * Une boite : son centre, ses trois axes (lignes de « m »), ses demi-cotes.
     *
     * @param tile  la longueur que couvre une case entiere
     * @param whole la part de la lueur qui touche toutes les faces (0 : par-dessous seulement)
     */
    public void box(Cell c, double x, double y, double z, double[] m, double hx, double hy, double hz, double tile, float r, float g, float b, float a,
                    float ur, float ug, float ub, double whole) {
        double dx = x - this.ex;
        double dy = y - this.ey;
        double dz = z - this.ez;
        a *= (float) smooth(this.clear * 0.6, this.clear * 0.6 + this.fade * 0.45, Math.sqrt(dx * dx + dy * dy + dz * dz) - Math.min(hx, hz));
        if (a < 0.004F) {
            return;
        }
        float before = this.soft;
        this.soft = 0.12F;
        for (int f = 0; f < 6; f++) {
            int k = f / 2;
            double way = f % 2 == 0 ? 1 : -1;
            double hn = k == 0 ? hx : k == 1 ? hy : hz;
            double nx = m[k * 3] * way;
            double ny = m[k * 3 + 1] * way;
            double nz = m[k * 3 + 2] * way;
            if (nx * (dx + nx * hn) + ny * (dy + ny * hn) + nz * (dz + nz * hn) >= 0) {
                continue;                                    // une face qui tourne le dos
            }
            int p = (k + 1) % 3;
            int q = (k + 2) % 3;
            double hp = p == 0 ? hx : p == 1 ? hy : hz;
            double hq = q == 0 ? hx : q == 1 ? hy : hz;
            for (int i = 0; i < 4; i++) {
                double s = i == 0 || i == 3 ? -hp : hp;
                double t = i < 2 ? -hq : hq;
                this.face[i * 3] = x + nx * hn + m[p * 3] * s + m[q * 3] * t;
                this.face[i * 3 + 1] = y + ny * hn + m[p * 3 + 1] * s + m[q * 3 + 1] * t;
                this.face[i * 3 + 2] = z + nz * hn + m[p * 3 + 2] * s + m[q * 3 + 2] * t;
            }
            float[] l = lit(r, g, b, nx, ny, nz);
            float under = (float) lerp(whole, clamp(0.35 - 0.65 * ny), 1);
            for (int i = 0; i < 4; i++) {
                this.tint[i * 4] = l[0] + ur * under;
                this.tint[i * 4 + 1] = l[1] + ug * under;
                this.tint[i * 4 + 2] = l[2] + ub * under;
                this.tint[i * 4 + 3] = a;
            }
            float du = (float) Math.min(1, 2 * hp / tile);
            float dv = (float) Math.min(1, 2 * hq / tile);
            patch(MASS, this.face, c.u0, c.v0, c.u0 + (c.u1 - c.u0) * du, c.v0 + (c.v1 - c.v0) * dv, this.tint);
        }
        this.soft = before;
    }

    // ---------------------------------------------------------------- ce qui courbe l'image

    private static final Cell WHOLE = new Cell(0, 0, 1, 1);

    /** Une lentille : le vrai ciel, derriere, se courbe autour d'elle. « bend » : le rayon ou il fait un anneau, en blocs. */
    public void lens(double x, double y, double z, double half, double bend, double force) {
        axes(x, y, z, 0, 0);
        facing(WARP, WHOLE, x, y, z, half, half, false, 0, (float) (bend / half), 0, (float) force);
    }

    /** Une onde de choc : un anneau d'air qui s'elargit ; « at » de 0 (le centre) a 1 (le bord), « wide » sa largeur. */
    public void ripple(double x, double y, double z, double half, double at, double wide, double force) {
        axes(x, y, z, 0, 0);
        facing(WARP, WHOLE, x, y, z, half, half, false, 1, (float) wide, (float) at, (float) force);
    }

    /** La meme, couchee : elle court a l'horizontale. */
    public void rippleFlat(double x, double y, double z, double half, double at, double wide, double force) {
        flat(WARP, WHOLE, x, y, z, half, 0, 1, (float) wide, (float) at, (float) force);
    }

    /** L'air qui tremble au-dessus d'un feu. */
    public void heat(double x, double y, double z, double half, double tall, double force) {
        standing(WARP, WHOLE, x, y, z, half, tall, 2, 0, 0, (float) force);
    }

    // ---------------------------------------------------------------- l'outillage des scenes

    public static double clamp(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    public static double smooth(double from, double to, double x) {
        double t = clamp((x - from) / (to - from));
        return t * t * (3 - 2 * t);
    }

    public static double lerp(double t, double a, double b) {
        return a + (b - a) * t;
    }

    /** Un hasard fige : le meme pour la meme graine. */
    public static double hash(long i, long seed) {
        long h = i * 0x9E3779B97F4A7C15L ^ seed * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    /** Un bruit doux, de zero a un. */
    public static double wave(double x, long seed) {
        long i = (long) Math.floor(x);
        double f = x - i;
        f = f * f * (3 - 2 * f);
        return hash(i, seed) * (1 - f) + hash(i + 1, seed) * f;
    }

    public static double frac(double x) {
        return x - Math.floor(x);
    }
}
