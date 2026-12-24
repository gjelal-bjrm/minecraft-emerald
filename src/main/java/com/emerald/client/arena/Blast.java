package com.emerald.client.arena;

import com.emerald.game.ArenaPaths;

import static com.emerald.client.arena.Canvas.clamp;
import static com.emerald.client.arena.Canvas.hash;
import static com.emerald.client.arena.Canvas.smooth;

/**
 * LE DERNIER SOUFFLE (cahier §133). Le boss tombe : son ciel se crispe une seconde, puis eclate. Une onde part du coeur,
 * chasse devant elle la fumee, l'orage ou le sable, et le vrai ciel revient par le milieu. S'eteindre en fondu gachait la plus
 * belle seconde du combat.
 */
public final class Blast {

    /** A quel moment de la chute le ciel eclate (elle en dure huit secondes et demie). */
    private static final double START = ArenaPaths.BREAK;

    private double high;
    private double front;
    private double q;
    private double hold;
    private double flash;

    /** Ou l'onde a pousse la bouffee, de combien elle l'a gonflee, ce qu'il en reste, et la lumiere qu'elle y met. */
    double x;
    double y;
    double z;
    double fat;
    double left;
    float lit;

    void set(double fall, double high) {
        this.high = high;
        this.q = clamp((fall - START) / (1 - START));
        this.hold = this.q > 0 ? 0 : smooth(0, START, fall);
        this.front = this.q <= 0 ? 0 : 1500 * (1 - (1 - this.q) * (1 - this.q));
        this.flash = this.q <= 0 ? 0 : Math.exp(-this.q * 11);
    }

    /** Ce qui bat encore au coeur : 1, puis plus rien quand l'onde est partie. */
    double alive() {
        return 1 - smooth(0, 0.09, this.q);
    }

    /** L'ambiance de l'arene : le jour y revient en trois secondes. */
    double gloom() {
        return 1 - smooth(0.02, 0.42, this.q);
    }

    double hold() {
        return this.hold;
    }

    double flash() {
        return this.flash;
    }

    /** Les secondes depuis l'eclat, pour une chute de tant de secondes. */
    double since(double seconds) {
        return this.q * (1 - START) * seconds;
    }

    /** Ce que l'onde fait d'une bouffee posee la. */
    void push(double px, double py, double pz) {
        double dy = py - this.high;
        double d = Math.max(1, Math.sqrt(px * px + dy * dy + pz * pz));
        double late = this.front - d;
        this.lit = (float) (0.55 * this.hold * Math.exp(-d / 90));
        if (late <= 0) {
            double in = 1 - 0.13 * this.hold;                // elle se resserre avant d'eclater
            this.x = px * in;
            this.y = py;
            this.z = pz * in;
            this.fat = 1;
            this.left = 1;
            return;
        }
        double k = 1 - Math.exp(-late / 230);
        double far = 230 * k / d;
        this.x = px + px * far;
        this.y = py + dy * far * 0.45 + 16 * k;
        this.z = pz + pz * far;
        this.fat = 1 + 1.15 * k;
        this.left = 1 - smooth(40, 620, late);
        // une bande de lumiere court dans la matiere avec l'onde
        this.lit = (float) (1.5 * Math.exp(-late / 62) * (1 - this.q) * (1 - this.q));
    }

    /** L'eclat, l'onde et l'anneau de vapeur qu'elle souleve : il se voit du village, meme en plein jour. */
    void draw(Canvas c, float r, float g, float b) {
        if (this.hold > 0) {
            float k = (float) (this.hold * this.hold);
            c.glow(Canvas.FRONT, 0, this.high, 0, 90 + 50 * this.hold, r, g, b, 0.55F * k);
            c.glow(Canvas.FRONT, 0, this.high, 0, 26 + 16 * this.hold, 1.5F, 1.4F, 1.3F, 0.85F * k);
        }
        if (this.q <= 0 || this.q >= 1) {
            return;
        }
        float f = (float) this.flash;
        if (f > 0.004F) {
            c.glow(Canvas.FRONT, 0, this.high, 0, 420, r, g, b, f);
            c.glow(Canvas.FRONT, 0, this.high, 0, 150, 1.7F, 1.6F, 1.5F, f);
            // de loin seulement : d'en dessous, cette ligne de cinema barrait le ciel comme un trait
            float far = (float) smooth(90, 240, Math.hypot(c.ex, c.ez));
            c.light(Canvas.FRONT, Canvas.STREAK, 0, this.high, 0, 760 * Math.sqrt(f), 15, 0, 0.5F + r, 0.5F + g, 0.5F + b, f * far);
        }
        double out = 1 - this.q;
        c.flat(Canvas.FRONT, Canvas.SHOCK, 0, this.high, 0, 30 + this.front * 0.92, 0.4, r, g, b, (float) (0.95 * Math.pow(out, 1.7)));
        c.ripple(0, this.high, 0, 1150, clamp(0.03 + this.q * 1.15), 0.11, 3.4 * out);
        double ring = 40 + this.front * 0.62;
        for (int i = 0; i < 84; i++) {
            double a = Math.PI * 2 * (i + 0.6 * hash(i, 201)) / 84;
            double nx = Math.cos(a);
            double nz = Math.sin(a);
            double at = ring * (0.96 + 0.08 * hash(i, 202));
            float[] l = c.lit(0.82F, 0.83F, 0.86F, nx * 0.6, 0.45, nz * 0.6);
            float warm = (float) (0.8 * Math.exp(-this.front / 260));
            c.puff(Canvas.ASH, i, nx * at, this.high + 5 * (hash(i, 203) - 0.5), nz * at, 13 + ring * 0.085, 0.62, (hash(i, 204) - 0.5) * 0.6,
                    l[0] + r * warm, l[1] + g * warm, l[2] + b * warm, (float) (0.80 * smooth(0, 0.03, this.q) * Math.pow(out, 2.6)));
        }
    }
}
