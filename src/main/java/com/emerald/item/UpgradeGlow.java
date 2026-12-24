package com.emerald.item;

import net.minecraft.world.item.ItemStack;

/**
 * Ce que l'amelioration MONTRE, cran par cran (cahier §116).
 *
 * Le PALIER se lit a la forme, le CRAN a sa couleur, qui n'appartient qu'a lui :
 *
 *    +1 a +3   un filet de lumiere au bord         givre, cyan, bleu
 *    +4 a +6   une aura, les creux qui s'allument  lilas, violet, magenta
 *    +7 a +9   des flammes                         or pale, or, ambre
 *    +10       des flammes arc-en-ciel
 *
 * Dans un palier, la lueur s'elargit a chaque cran. Des cubes comptaient les crans dans la premiere
 * version : le joueur ne les a pas compris, ils ont disparu.
 *
 * Une amelioration AJOUTE, elle n'efface jamais la piece. Tout lit cette table.
 */
public final class UpgradeGlow {

    /**
     * @param level  le cran, de 0 a 10
     * @param tier   le palier : 0 rien, 1 azur, 2 violet, 3 or, 4 arc-en-ciel
     * @param step   ou l'on en est dans le palier : 0, un demi, 1
     * @param colour la couleur du cran (le rose de l'arc-en-ciel au +10)
     */
    public record Aura(int level, int tier, float step, int colour) {

        public float red() {
            return (this.colour >> 16 & 0xFF) / 255.0F;
        }

        public float green() {
            return (this.colour >> 8 & 0xFF) / 255.0F;
        }

        public float blue() {
            return (this.colour & 0xFF) / 255.0F;
        }

        /** Le dernier tour (+8 et plus) : l'onde du coup existe. */
        public boolean large() {
            return this.level >= 8;
        }

        /**
         * La couleur a cet endroit et a cet instant. Au +10, l'arc-en-ciel s'etale le long de la piece
         * (« along », de zero a un) et la remonte lentement ; ailleurs, la couleur du cran.
         */
        public int at(float along, float time) {
            if (this.tier < 4) {
                return this.colour;
            }
            float hue = along * 0.85F - time / 110.0F;
            return java.awt.Color.HSBtoRGB(hue - (float) Math.floor(hue), 0.78F, 1.0F) & 0xFFFFFF;
        }
    }

    private static final int[] COLOURS = {0,
            0x86CEFF, 0x20C4F0, 0x2460FF,
            0xC79BFF, 0x8A3DFF, 0xF02CE0,
            0xFFE040, 0xFFB000, 0xFF8A00,
            0xFF7AD9};

    private static final Aura[] AURAS = new Aura[Upgrade.MAX + 1];

    static {
        for (int level = 0; level <= Upgrade.MAX; level++) {
            int tier = level == 0 ? 0 : Math.min(4, (level + 2) / 3);
            AURAS[level] = new Aura(level, tier, tier == 4 ? 1.0F : level == 0 ? 0.0F : (level - 1) % 3 * 0.5F, COLOURS[level]);
        }
    }

    private UpgradeGlow() {
    }

    public static Aura of(int level) {
        return AURAS[Math.max(0, Math.min(Upgrade.MAX, level))];
    }

    /** L'aura d'une piece. */
    public static Aura of(ItemStack stack) {
        return of(Upgrade.of(stack));
    }

    /** Vrai si la piece a quelque chose a montrer. */
    public static boolean glows(ItemStack stack) {
        return Upgrade.of(stack) > 0;
    }
}
