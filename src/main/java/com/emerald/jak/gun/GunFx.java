package com.emerald.jak.gun;

import com.emerald.fx.WeaponFx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Ce qu'on VOIT d'un tir du Morph Gun (cahier §125), en plus de ses particules : l'eclair a la bouche du canon, l'eclat de
 * l'impact, l'explosion. A la couleur de la famille, dessines par client/ArcFx comme les armes d'Arcencium. Rien ne touche aux
 * degats ni aux cadences.
 */
final class GunFx {
    private GunFx() {
    }

    private static int colour(GunForm.Family family) {
        return switch (family) {
            case RED -> 0xFF5A2C;
            case YELLOW -> 0xFFC93A;
            case BLUE -> 0x46B4FF;
            case DARK -> 0xA85CFF;
        };
    }

    static void muzzle(ServerLevel level, ServerPlayer player, GunForm.Family family, float scale) {
        WeaponFx.send(level, WeaponFx.Kind.MUZZLE, GunPeaceBallEntity.muzzle(player), player.getLookAngle(), colour(family), scale, null);
    }

    static void hit(ServerLevel level, Vec3 at, Vec3 out, GunForm.Family family, float scale) {
        WeaponFx.send(level, WeaponFx.Kind.GUN_HIT, at, out, colour(family), scale, null);
    }

    static void blast(ServerLevel level, Vec3 at, GunForm.Family family, float scale) {
        WeaponFx.send(level, WeaponFx.Kind.GUN_BLAST, at, new Vec3(0.0, 1.0, 0.0), colour(family), scale, null);
    }
}
