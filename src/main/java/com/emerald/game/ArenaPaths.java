package com.emerald.game;

/**
 * CE QUE LE SERVEUR ET L'IMAGE DOIVENT CALCULER PAREIL (cahier §133) : les sortes de dangers de l'arene, leurs temps, la
 * ronde des diables de sable. Aucune classe de Minecraft : le banc d'images (tools/ArenaBench.java) s'en sert aussi.
 *
 * Toutes les places sont donnees par rapport au centre du sol de l'arene, en blocs ; les temps en tiques.
 */
public final class ArenaPaths {

    /** Une bombe de lave tombee de la colonne (ou, sous un plafond, le sol qui creve). */
    public static final int BOMB = 0;
    /** Une fosse de lave qui jaillit. */
    public static final int GEYSER = 1;
    /** Un petit trou noir : il tire, puis il creve. */
    public static final int HOLE = 2;
    /** Une fissure de feu d'ame, a chaque coup de marteau. */
    public static final int LINE = 3;
    /** L'entree en scene du boss : une onde, sans degats. */
    public static final int ARRIVAL = 4;

    /** A quel moment de la chute (de 0 a 1) le ciel du boss eclate ; le trou noir, lui, se referme d'abord. */
    public static final double BREAK = 0.14;
    public static final double VOID_BREAK = 0.62;

    /** Combien de temps chaque danger s'annonce avant de frapper. */
    public static final int BOMB_WARN = 38;
    public static final int GEYSER_WARN = 44;
    public static final int HOLE_LAST = 84;
    /** Un multiple de cinq : l'arene decide toutes les cinq tiques, et le feu doit partir pile au coup de marteau. */
    public static final int LINE_WARN = 35;
    /** Combien de temps une fosse jaillit. */
    public static final int GEYSER_LAST = 40;

    /** Jusqu'ou chacun touche, en blocs. */
    public static final double BOMB_REACH = 3.4;
    public static final double GEYSER_REACH = 4.6;
    public static final double HOLE_REACH = 5.0;
    public static final double HOLE_PULL = 13.0;
    public static final double LINE_REACH = 1.3;
    public static final double DEVIL_REACH = 2.3;
    public static final double DEVIL_HIGH = 9.0;

    /** Les huit fosses de lave du volume. */
    public static final int[][] PITS = {{-21, -49}, {20, -49}, {-49, -20}, {48, -20}, {-49, 20}, {48, 20}, {-21, 49}, {20, 49}};

    private ArenaPaths() {
    }

    /** Combien de diables de sable courent dans l'arene. */
    public static int devils(double rage) {
        return 3 + (int) (2.99 * Math.max(0, Math.min(1, rage)));
    }

    /**
     * Ou est le i-eme diable de sable, a cette heure (en secondes) : une ronde qui ne se repete pas, toujours sur le
     * sol plat, au sud du grand rocher.
     */
    public static void devil(int i, double time, double[] out) {
        double w = 0.105 + 0.017 * i;
        double p = i * 2.1;
        out[0] = 25 * Math.sin(w * time + p) + 4 * Math.sin(0.53 * time + i);
        out[1] = 12 + 16 * Math.sin(0.73 * w * time + p * 1.7) + 4 * Math.cos(0.47 * time + i);
    }
}
