package com.emerald.client.arena;

/**
 * CE QUI ABRITE (cahier §134) : autour de l'oeil, colonne par colonne, la hauteur du premier bloc sous le ciel. Le ciel peint se
 * dessine apres le jeu, il ne sait rien des toits ; sans ce releve, sa pluie tombait dans la maison et sa cendre volait dans la mine.
 *
 * Soixante-quatre blocs de cote ; la case d'une colonne ne depend que d'elle (ses coordonnees modulo soixante-quatre) : un pas du
 * joueur n'en deplace aucune.
 */
public final class Roof {

    public static final int SIDE = 64;

    /** Ou la pluie s'arrete : le feuillage la retient. */
    public final float[] rain = new float[SIDE * SIDE];
    /** Ou s'arrete ce qui flotte -- grains d'or, givre, cendre : le feuillage le laisse passer, un toit et la terre non. */
    public final float[] solid = new float[SIDE * SIDE];
    /** Combien de fois le releve a change ; 0 : rien n'est releve, rien n'abrite. */
    public int stamp;

    public static int at(int x, int z) {
        return (z & SIDE - 1) * SIDE + (x & SIDE - 1);
    }

    /** Vrai si ce point est sous un toit, ou sous la terre. */
    boolean covers(double x, double y, double z) {
        return this.stamp > 0 && y < this.solid[at((int) Math.floor(x), (int) Math.floor(z))];
    }
}
