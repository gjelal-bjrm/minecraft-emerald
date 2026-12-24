package com.emerald.client;

import com.emerald.game.ArenaTheme;
import com.emerald.network.ArenaSyncPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** L'arene du boss, telle que le client la connait : ou, quel theme, ou en est son phenomene (cahier §133). */
public final class ArenaClient {

    private static ArenaSyncPayload now = new ArenaSyncPayload(0L, 0, 0L, 0L, 0.0F, -1);
    /** La colere du boss, lissee : 0 a pleine vie, 1 a l'agonie. */
    private static float rage;

    private ArenaClient() {
    }

    public static void accept(ArenaSyncPayload payload) {
        now = payload;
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

    static void tick() {
        float goal = now.life() < 0 ? 0.0F : 1.0F - now.life() / 100.0F;
        rage += Mth.clamp(goal - rage, -0.01F, 0.01F);
    }

    /** De 0 (dehors) a 1 (au milieu de l'arene) : combien un point est pris par l'ambiance. */
    public static double inside(@Nullable Vec3 at) {
        if (at == null || !active()) {
            return 0.0;
        }
        Vec3 c = centre();
        double away = Math.hypot(at.x - c.x, at.z - c.z);
        return 1.0 - Mth.smoothstep(Mth.clamp((away - 76.0) / 110.0, 0.0, 1.0));
    }
}
