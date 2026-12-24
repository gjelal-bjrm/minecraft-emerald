package com.emerald.client.arena;

/**
 * L'AIR DE L'ARENE (cahier §133) : son ciel, sa brume, ses tons. Le moteur (Stage) l'applique a l'image finie du jeu, a la
 * place exacte de chaque chose -- la profondeur du monde dit ou elle est.
 *
 * Les couleurs se donnent telles qu'on veut les voir.
 */
public final class Mood {

    /** Combien cet air prend l'oeil : 0 dehors, 1 dans l'arene. */
    public double inside;

    /** Sous un toit, ses tons lachent ce qui est pres ; le ciel, par la fenetre, reste le sien. 1 : dehors. */
    public double home = 1;

    /** Le jour du dehors, tel qu'il eclaire encore les blocs du jeu (0 : la nuit). */
    public float sunlit;

    /** La brume : sa couleur, son epaisseur par bloc ; au-dela de quatre-vingts blocs, elle ferme la vue. */
    public final float[] fog = new float[3];
    public float thick;
    /** Une nappe au ras du sol : sa couleur, sa force, sa hauteur en blocs. */
    public final float[] mist = new float[3];
    public float mistK;
    public float mistTop = 4;

    /** Le ciel : a l'horizon, au zenith ; ses nuages : leur ombre, leur clarte, leur part (0 a 1), leur allure. */
    public final float[] low = new float[3];
    public final float[] high = new float[3];
    public final float[] dark = new float[3];
    public final float[] lit = new float[3];
    public float clouds;
    public float speed = 1;
    /** Les etoiles, de 0 a 1. */
    public float stars;

    /** Les tons du monde : la clarte, la saturation, le contraste, l'ombre des bords, une teinte. */
    public float exposure = 1;
    public float saturation = 1;
    public float contrast = 1;
    public float vignette;
    public final float[] tint = {1, 1, 1};
    /** En plus, dans les ombres seulement : celles du jeu sont bleues, et sous un air orange elles viraient au vert. */
    public final float[] shade = {1, 1, 1};
    /** Un eclair : ce qu'il ajoute a tout. */
    public final float[] flash = new float[3];

    // ---- le pays ouvert (les meteos, cahier §134) ; les valeurs de depart sont celles de l'arene

    /** Le programme qui peint le ciel (« dechirure » : sky.glsl + dechirure.fsh), ou null : le degrade ci-dessus. */
    public String paint;
    /** Ce programme a-t-il une seconde passe, a pleine taille, pour ses aretes ? */
    public boolean fine;
    /** Ses reglages : huit fois quatre nombres. */
    public final float[] knobs = new float[32];
    /** La brume commence a tant de blocs, prend la couleur du ciel de tant a tant, et ferme la vue de tant a tant (et a quel point). */
    public float hazeFrom = 10;
    public float skyFrom = 70;
    public float skyTo = 170;
    public float shutFrom = 88;
    public float shutTo = 165;
    public float shut = 1;
    /** Le pied de la nappe de brume, en hauteur. */
    public float mistBase;
    /** Une lumiere qui vient du ciel tout entier : d'ou, et sa couleur. */
    public final float[] keyAt = {0, 1, 0};
    public final float[] key = new float[3];
    /** Jusqu'ou les lampes eclairent le decor. */
    public float lampReach = 420;
    /** Des rayons qui coulent d'un point du ciel entre les cimes : d'ou, leur couleur. */
    public final float[] shaftAt = {0, 1, 0};
    public final float[] shaft = new float[3];
    /** La pluie : sa force, sa vitesse (blocs par seconde), son inclinaison (vers x et z) ; sa couleur, et ce qu'elle a d'irise. */
    public float rain;
    public float rainFall = 30;
    public float rainX;
    public float rainZ;
    public final float[] rainTint = {1, 1, 1};
    public float rainPrism;

    void clear() {
        this.inside = 0;
        this.home = 1;
        this.thick = 0;
        this.mistK = 0;
        this.mistTop = 4;
        this.clouds = 0;
        this.speed = 1;
        this.stars = 0;
        this.exposure = 1;
        this.saturation = 1;
        this.contrast = 1;
        this.vignette = 0;
        set(this.tint, 1, 1, 1);
        set(this.shade, 1, 1, 1);
        set(this.fog, 0, 0, 0);
        set(this.mist, 0, 0, 0);
        set(this.low, 0, 0, 0);
        set(this.high, 0, 0, 0);
        set(this.dark, 0, 0, 0);
        set(this.lit, 0, 0, 0);
        set(this.flash, 0, 0, 0);
        this.paint = null;
        this.fine = false;
        java.util.Arrays.fill(this.knobs, 0);
        this.hazeFrom = 10;
        this.skyFrom = 70;
        this.skyTo = 170;
        this.shutFrom = 88;
        this.shutTo = 165;
        this.shut = 1;
        this.mistBase = 0;
        set(this.key, 0, 0, 0);
        set(this.shaft, 0, 0, 0);
        this.lampReach = 420;
        this.rain = 0;
        this.rainFall = 30;
        this.rainX = 0;
        this.rainZ = 0;
        this.rainPrism = 0;
        set(this.rainTint, 1, 1, 1);
    }

    /** Un reglage du ciel peint : quatre nombres, au rang « i ». */
    public void knob(int i, double a, double b, double c, double d) {
        this.knobs[i * 4] = (float) a;
        this.knobs[i * 4 + 1] = (float) b;
        this.knobs[i * 4 + 2] = (float) c;
        this.knobs[i * 4 + 3] = (float) d;
    }

    public static void set(float[] c, double r, double g, double b) {
        c[0] = (float) r;
        c[1] = (float) g;
        c[2] = (float) b;
    }
}
