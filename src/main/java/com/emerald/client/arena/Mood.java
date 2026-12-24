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

    void clear() {
        this.inside = 0;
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
    }

    public static void set(float[] c, double r, double g, double b) {
        c[0] = (float) r;
        c[1] = (float) g;
        c[2] = (float) b;
    }
}
