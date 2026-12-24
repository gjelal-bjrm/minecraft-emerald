package com.emerald.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

import java.util.Iterator;
import java.util.Map;
import java.util.HashMap;

/**
 * LE MOUVEMENT DES AILES (cahier §123). Avant, tout se calculait d'apres l'heure : passer de l'arret a la course
 * changeait le battement d'une image a l'autre, et rien ne repondait au corps. Desormais chaque joueur garde
 * l'etat de ses ailes, et tout y passe par des ressorts : elles prennent de l'elan, depassent un peu et se posent.
 *
 *   - elles s'OUVRENT en descendant et se resserrent en remontant, comme une aile d'oiseau ;
 *   - elles se levent quand on tombe, s'abattent quand on saute, trainent quand on tourne, se couchent quand on
 *     file, et se replient quand on s'accroupit.
 */
final class WingMotion {

    private static final Map<Integer, WingMotion> ALL = new HashMap<>();

    private float last = Float.NaN;
    /** Les formes de cette image : l'ombre, le monde et l'inventaire dessinent les memes. */
    WingsLayer.Shape[] shapes;
    final WingPieces.Mesh[] meshes = new WingPieces.Mesh[2];
    /** L'aile gauche, la droite, et le dos (WingAura). */
    final WingAura[] auras = {new WingAura(), new WingAura()};
    float shapesAt = Float.NaN;
    int shapesKey;
    /** La phase du battement, en radians : elle avance plus ou moins vite, elle ne saute jamais. */
    float phase;
    /** De 0 (au repos) a 1 (en pleine course) ; de 0 a 1, le vol d'elytre. */
    private final Spring effort = new Spring(0.05F, 0.42F, 0);
    private final Spring flight = new Spring(0.05F, 0.40F, 0);
    /** L'ouverture de l'eventail : 1, celle de la peinture. */
    private final Spring open = new Spring(0.07F, 0.34F, 1);
    /** En degres : les pointes qui montent, l'aile qui traine d'un cote, l'aile couchee vers l'arriere. */
    private final Spring raise = new Spring(0.08F, 0.26F, 0);
    private final Spring drag = new Spring(0.07F, 0.24F, 0);
    private final Spring back = new Spring(0.05F, 0.34F, 0);

    static WingMotion of(AbstractClientPlayer player, float age, float speed) {
        WingMotion m = ALL.computeIfAbsent(player.getId(), k -> new WingMotion());
        m.update(player, age, speed);
        if (ALL.size() > 64) {
            for (Iterator<Integer> it = ALL.keySet().iterator(); it.hasNext(); ) {
                if (player.level().getEntity(it.next()) == null) {
                    it.remove();
                }
            }
        }
        return m;
    }

    private void update(AbstractClientPlayer player, float age, float tempo) {
        float dt = age - last;
        last = age;
        if (!(dt > 0) || dt > 40) {
            return;                                                // la meme image (ombre, inventaire), ou un retour
        }
        boolean flying = player.isFallFlying();
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        float rush = (float) Math.min(1.2, Math.sqrt(dx * dx + dz * dz));
        float rise = player.onGround() ? 0 : (float) Mth.clamp(player.getY() - player.yo, -1.2, 1.2);
        float turn = Mth.wrapDegrees(player.yBodyRot - player.yBodyRotO);
        float want = flying ? 0 : WingsFlightClient.gliding(player) ? 0.75F : !player.onGround() ? 0.65F : Math.min(1, rush * 3.2F);
        for (float left = Math.min(dt, 4); left > 0; left -= 0.5F) {
            float d = Math.min(0.5F, left);
            effort.step(want, d);
            flight.step(flying ? 1 : 0, d);
            open.step(flying ? 1.10F : player.isCrouching() ? 0.66F : 0.95F + 0.07F * want, d);
            raise.step(flying ? 0 : Mth.clamp(-rise * 42, -16, 26), d);
            drag.step(Mth.clamp(turn * 1.3F, -20, 20), d);
            back.step(flying ? 0 : player.onGround() ? Math.min(13, rush * 30) : -12, d);     // en l'air, elles s'ecartent
            phase += d * tempo * Mth.lerp(effort.at, 0.075F, 0.36F) * (1 - 0.35F * flight.at);
        }
        phase %= Mth.TWO_PI * 64;
    }

    /** Le battement : il descend vite et remonte lentement. Le retard (lag) sert a la pointe, qui suit. */
    float stroke(float lag) {
        float p = phase - lag;
        return Mth.sin(p + 0.38F * Mth.sin(p));
    }

    float effort() {
        return Mth.clamp(effort.at, 0, 1.1F);
    }

    float flight() {
        return Mth.clamp(flight.at, 0, 1.1F);
    }

    /** L'ouverture de l'eventail, a cette distance de l'omoplate (0 a 1) : elle suit le battement, la pointe apres. */
    float open(float r) {
        float up = 0.5F + 0.5F * Mth.cos(phase - 0.9F * r);
        return open.at - (0.03F + 0.17F * effort()) * (1 - flight()) * up;
    }

    float raise() {
        return raise.at;
    }

    float drag() {
        return drag.at;
    }

    float back() {
        return back.at;
    }

    /** Un ressort amorti, par tique. */
    private static final class Spring {
        private final float pull;
        private final float brake;
        private float at;
        private float speed;

        Spring(float pull, float brake, float at) {
            this.pull = pull;
            this.brake = brake;
            this.at = at;
        }

        void step(float want, float d) {
            speed += ((want - at) * pull - speed * brake) * d;
            at += speed * d;
        }
    }
}
