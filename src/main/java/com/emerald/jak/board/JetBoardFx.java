package com.emerald.jak.board;

import com.emerald.client.RideSounds;
import com.emerald.init.ModSounds;
import com.emerald.jak.vehicle.VehicleParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Ce qu'on voit et ce qu'on entend du JET-Board (cahier §125) : son souffle, sa flamme, les etincelles du rail, l'ecume. */
final class JetBoardFx {
    private JetBoardFx() {
    }

    static void tick(JetBoardEntity board, boolean rail) {
        if (!(board.level() instanceof ClientLevel level)) {
            return;
        }
        boolean mine = board.getControllingPassenger() == Minecraft.getInstance().player;
        Vec3 motion = board.position().subtract(board.xo, board.yo, board.zo);
        double speed = Math.hypot(motion.x, motion.z);
        float share = (float) Math.min(1.35, speed / 1.75);
        boolean boost = board.boosting();
        RideSounds.hold(board, 0, ModSounds.RIDE_BOARD.get(), (rail ? 0.12F : 0.30F) + 0.25F * share, 0.85F + 0.55F * share + (boost ? 0.2F : 0.0F));
        if (rail) {
            RideSounds.hold(board, 2, ModSounds.RIDE_GRIND.get(), 0.25F + 0.45F * share, 0.75F + 0.45F * share);
        }
        if (mine && share > 0.3F) {
            RideSounds.hold(board, 1, ModSounds.RIDE_WIND.get(), 0.7F * (share - 0.3F), 0.8F + 0.45F * share);
        }
        RandomSource random = board.getRandom();
        double yaw = Math.toRadians(board.getYRot());
        Vec3 ahead = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 left = new Vec3(Math.cos(yaw), 0.0, Math.sin(yaw));
        if (share > 0.08F) {
            for (int i = 0; i < (boost ? 4 : 1); i++) {
                Vec3 at = board.position().subtract(ahead.scale(0.75)).add(motion.scale(random.nextDouble()));
                Vec3 out = motion.scale(0.7).subtract(ahead.scale((boost ? 0.35 : 0.1) * (0.7 + 0.6 * random.nextDouble())));
                VehicleParticles.flame(level, at.x, at.y - 0.05, at.z, out.x, out.y, out.z, boost && i > 1 ? 0x7A5CFF : 0x3AA0FF, boost ? 0.34F : 0.15F);
            }
        }
        if (rail && speed > 0.1) {
            for (int i = 0; i < 2 + (int) (3 * share); i++) {
                double side = random.nextBoolean() ? 1.0 : -1.0;
                level.addParticle(com.emerald.particles.ModParticles.JAK_VEHICLE_SPARK.get(), board.getX() + (random.nextDouble() - 0.5) * 0.4, board.getY() - 0.2,
                        board.getZ() + (random.nextDouble() - 0.5) * 0.4, left.x * side * 0.18 - motion.x * 0.25, 0.10 + 0.22 * random.nextDouble(), left.z * side * 0.18 - motion.z * 0.25);
            }
        }
        if (speed > 0.25 && !rail && level.getFluidState(BlockPos.containing(board.getX(), board.getY() - 0.9, board.getZ())).is(FluidTags.WATER)) {
            double y = Math.floor(board.getY() - 0.9) + 0.95;
            for (int i = 0; i < 3 + (int) (4 * share); i++) {
                double side = (i & 1) == 0 ? 1.0 : -1.0;
                Vec3 at = board.position().subtract(motion.scale(random.nextDouble())).subtract(ahead.scale(0.5)).add(left.scale(side * 0.35));
                level.addParticle(i % 4 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, at.x, y, at.z,
                        left.x * side * 0.10 + motion.x * 0.2, 0.08 + 0.12 * random.nextDouble(), left.z * side * 0.10 + motion.z * 0.2);
            }
        }
    }
}
