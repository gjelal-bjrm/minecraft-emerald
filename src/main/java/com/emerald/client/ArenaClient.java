package com.emerald.client;

import com.emerald.client.arena.Strikes;
import com.emerald.game.ArenaPaths;
import com.emerald.game.ArenaTheme;
import com.emerald.network.ArenaFxPayload;
import com.emerald.network.ArenaSyncPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * L'arene du boss, telle que le client la connait : ou, quel theme, ou en est son phenomene, quels dangers s'annoncent
 * (cahier §133).
 *
 * LES DANGERS SE SENTENT DANS LE CORPS, pas seulement a l'ecran : la camera tremble a chaque coup selon sa distance, et un
 * trou noir tire le joueur a lui. Un joueur decide lui-meme de ses pas (le serveur ne fait que verifier) : c'est donc ici, et
 * pas la-bas, que l'attraction s'applique.
 */
public final class ArenaClient {

    private static ArenaSyncPayload now = new ArenaSyncPayload(0L, 0, 0L, 0L, 0.0F, -1, "");
    /** La colere du boss, lissee : 0 a pleine vie, 1 a l'agonie. */
    private static float rage;
    /** Le boss vaincu, son ciel a-t-il deja eclate ? */
    private static boolean burst;
    /** Ce qui s'annonce, ce qui frappe : a dessiner. */
    private static final Strikes STRIKES = new Strikes();
    /** Ce qui n'a pas encore frappe : a sentir. */
    private static final List<ArenaFxPayload> COMING = new ArrayList<>();

    private ArenaClient() {
    }

    public static void accept(ArenaSyncPayload payload) {
        if (payload.pos() != now.pos() || payload.won() != 0L && now.won() == 0L) {
            STRIKES.clear();
            COMING.clear();
        }
        now = payload;
    }

    /** D'un monde a l'autre, rien ne suit : ni l'arene, ni ses dangers, ni sa colere. */
    static void leave() {
        now = new ArenaSyncPayload(0L, 0, 0L, 0L, 0.0F, -1, "");
        rage = 0.0F;
        STRIKES.clear();
        COMING.clear();
        ArenaFar.clouds(false);
    }

    public static void accept(ArenaFxPayload p) {
        STRIKES.add(new Strikes.Strike(p.kind(), p.x(), p.y(), p.z(), p.size(), p.angle(), p.length(), p.born() / 20.0, p.hit() / 20.0,
                p.born() * 31L + Float.floatToIntBits(p.x()) + 7L * Float.floatToIntBits(p.z())));
        COMING.add(p);
    }

    static Strikes strikes() {
        return STRIKES;
    }

    /** Vrai tant qu'un phenomene est dans le ciel -- le boss vaincu, encore le temps qu'il s'effondre. */
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return now.pos() != 0L && mc.level != null && mc.level.dimension().equals(Level.OVERWORLD) && fall(0.0F) < 1.0;
    }

    /** Les prises d'images montrent les quatre ciels sur la meme arene (PhotoAutomaton) ; -1 : celui du boss. */
    public static volatile int forced = -1;

    public static ArenaTheme theme() {
        return ArenaTheme.at(forced >= 0 ? forced : now.theme());
    }

    /** Le centre du sol de l'arene. */
    public static Vec3 centre() {
        return Vec3.atBottomCenterOf(BlockPos.of(now.pos()));
    }

    public static float wind() {
        return now.wind();
    }

    /** La vie du boss en centiemes, ou -1 : il n'est pas encore la. */
    public static int life() {
        return now.life();
    }

    /** L'identifiant du boss : son nom s'affiche quand on l'approche. */
    public static String boss() {
        return now.boss();
    }

    /** L'heure de jeu ou le phenomene s'est leve : elle distingue une arene de la suivante. */
    public static long since() {
        return now.since();
    }

    public static boolean won() {
        return now.won() != 0L;
    }

    static double age(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0.0 : mc.level.getGameTime() - now.since() + partial;
    }

    /** De 0 a 1 : le phenomene se leve. */
    public static double grow(float partial) {
        return Mth.clamp(age(partial) / ArenaTheme.RISE, 0.0, 1.0);
    }

    /** De 0 a 1 : il s'effondre, le boss vaincu. */
    public static double fall(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return now.won() == 0L || mc.level == null ? 0.0 : Mth.clamp((mc.level.getGameTime() - now.won() + partial) / ArenaTheme.FALL, 0.0, 1.0);
    }

    public static float rage() {
        return rage;
    }

    /** Combien le centre de l'arene est loin, a plat. */
    static double away(Vec3 at) {
        Vec3 c = centre();
        return Math.hypot(at.x - c.x, at.z - c.z);
    }

    /** De 0 (dehors) a 1 (au milieu de l'arene) : combien un point est pris par l'ambiance. */
    public static double inside(@Nullable Vec3 at) {
        if (at == null || !active()) {
            return 0.0;
        }
        return 1.0 - Mth.smoothstep(Mth.clamp((away(at) - 76.0) / 110.0, 0.0, 1.0));
    }

    /**
     * Les nuages plats du jeu s'effacent sur tout le pays d'ou l'on voit le phenomene, et reviennent dans l'eclat de la fin
     * (LevelRendererMixin, et ArenaFar pour ceux de Distant Horizons).
     */
    public static boolean clearsClouds(double x, double z) {
        return WeatherSky.clearsClouds() || active() && grow(0.0F) > 0.06 && fall(0.0F) < theme().breaks() + 0.02 && away(new Vec3(x, 0.0, z)) < 1500.0;
    }

    static void tick() {
        float goal = now.life() < 0 ? 0.0F : 1.0F - now.life() / 100.0F;
        rage += Mth.clamp(goal - rage, -0.01F, 0.01F);
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        ArenaFar.clouds(clearsClouds(player.getX(), player.getZ()));
        if (!won()) {
            burst = false;
        } else if (!burst && active() && fall(0.0F) >= theme().breaks()) {
            burst = true;
            ArenaAmbience.burst(mc, theme(), away(player.position()));
        }
        if (COMING.isEmpty()) {
            return;
        }
        long time = mc.level.getGameTime();
        Vec3 at = player.position().subtract(centre());
        for (Iterator<ArenaFxPayload> it = COMING.iterator(); it.hasNext(); ) {
            ArenaFxPayload p = it.next();
            if (time >= p.hit() || time < p.born() - 100) {
                it.remove();
                if (time < p.hit() + 10) {
                    WeatherAtmosphere.shakeLocal(shake(p, at));
                }
            } else if (p.kind() == ArenaPaths.HOLE) {
                pull(player, p, at, (float) (time - p.born()) / (p.hit() - p.born()));
            }
        }
    }

    /** La secousse d'un coup, selon sa distance. */
    private static float shake(ArenaFxPayload p, Vec3 at) {
        double x = p.x();
        double z = p.z();
        if (p.kind() == ArenaPaths.LINE) {
            double along = Mth.clamp((at.x - x) * Math.cos(p.angle()) + (at.z - z) * Math.sin(p.angle()), 0.0, p.length());
            x += Math.cos(p.angle()) * along;
            z += Math.sin(p.angle()) * along;
        }
        double d = Math.sqrt((at.x - x) * (at.x - x) + (at.y - p.y()) * (at.y - p.y()) + (at.z - z) * (at.z - z));
        return switch (p.kind()) {
            case ArenaPaths.BOMB -> near(d, 28) * 0.80F;
            case ArenaPaths.GEYSER -> near(d, 40) * 0.60F;
            case ArenaPaths.HOLE -> near(d, 40) * 1.00F;
            case ArenaPaths.LINE -> near(d, 24) * 0.70F;
            default -> near(d, 220) * 1.40F;
        };
    }

    private static float near(double d, double reach) {
        double k = Mth.clamp(1.0 - d / reach, 0.0, 1.0);
        return (float) (k * k);
    }

    /** L'attraction : douce au bord, forte tout pres, et de plus en plus ; un joueur qui court en sort toujours. */
    private static void pull(LocalPlayer player, ArenaFxPayload p, Vec3 at, float age) {
        if (player.isSpectator() || player.isPassenger() || player.getAbilities().flying || age < 0.12F) {
            return;
        }
        Vec3 to = new Vec3(p.x() - at.x, p.y() - 0.9 - at.y, p.z() - at.z);
        double d = to.length();
        if (d > ArenaPaths.HOLE_PULL || d < 0.6) {
            return;
        }
        double k = (0.022 + 0.034 * age) * (0.35 + 0.65 * (1.0 - d / ArenaPaths.HOLE_PULL));
        // en l'air rien ne freine : la meme force y ferait un projectile
        if (!player.onGround()) {
            k *= 0.40;
        }
        player.setDeltaMovement(player.getDeltaMovement().add(to.x / d * k, to.y / d * k * 0.35, to.z / d * k));
    }
}
