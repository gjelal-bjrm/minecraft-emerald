package com.emerald.client.arena;

/**
 * UN PHENOMENE GEANT PAR BOSS (cahier §133), a la place du Faisceau : « moche, basique et enfantin, pas du tout
 * professionnel [...] il faut que ca soit beau, avec un effet dramatique et un effet waouh » (le joueur, 24 dec.).
 *
 * L'origine est le centre du sol de l'arene ; ses rochers montent a soixante-douze blocs et son toit s'ouvre sur une
 * soixantaine au-dessus du boss. Tout se calcule depuis l'heure : rien a garder d'une image a l'autre.
 */
public interface Phenomenon {

    /** La cime des rochers de l'arene. */
    double RIM = 66;

    /**
     * @param time  l'heure, en secondes
     * @param grow  de 0 (rien) a 1 (entier) : il se leve en une dizaine de secondes
     * @param rage  de 0 a 1 : la colere du boss, quand sa vie baisse
     * @param fall  de 0 a 1 : il s'effondre, le boss vaincu
     */
    void draw(Canvas c, double time, double grow, double rage, double fall);
}
