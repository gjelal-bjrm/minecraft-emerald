package com.emerald.jak.vehicle;

import com.emerald.client.RideSounds;
import com.emerald.init.ModSounds;
import com.emerald.particles.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * CE QU'ON VOIT ET CE QU'ON ENTEND D'UN VEHICULE QUI ROULE (cahier §125), cote client : son moteur et le vent, la flamme de
 * ses propulseurs -- courte en croisiere, longue et bleue au turbo --, les etincelles de la glisse, et l'ecume qu'il leve en
 * rasant l'eau du port. Le trafic en a sa part : on l'entend passer.
 */
final class VehicleRideFx {
    private static final double RANGE = 72.0;
    private static final int CRUISE = 0x3AA0FF;
    private static final int TURBO = 0x7A5CFF;

    private VehicleRideFx() {
    }

    static void tick(JakVehicleEntity car) {
        Minecraft mc = Minecraft.getInstance();
        if (!(car.level() instanceof ClientLevel level) || mc.getCameraEntity() == null) {
            return;
        }
        Vec3 motion = car.position().subtract(car.xo, car.yo, car.zo);
        double speed = Math.hypot(motion.x, motion.z);
        boolean driven = car.getControllingPassenger() != null;
        boolean mine = driven && car.getControllingPassenger() == mc.player;
        boolean bike = car.spec().isBike();
        boolean boost = car.boosting();
        float share = (float) Math.min(1.35, speed / car.spec().maxSpeed);

        if (driven || speed > 0.05) {
            float pitch = (bike ? 1.12F : 0.78F) + 0.62F * share + (boost ? 0.18F : 0.0F);
            RideSounds.hold(car, 0, ModSounds.RIDE_ENGINE.get(), (mine ? 0.42F : 0.30F) + 0.28F * share, pitch);
        }
        if (mine && share > 0.25F) {
            RideSounds.hold(car, 1, ModSounds.RIDE_WIND.get(), 0.75F * (share - 0.25F), 0.75F + 0.45F * share);
        }
        if (boost && !car.wasBoosting) {
            level.playLocalSound(car, ModSounds.RIDE_TURBO.get(), SoundSource.NEUTRAL, 0.9F, bike ? 1.15F : 0.95F);
        }
        car.wasBoosting = boost;
        if (!driven && speed < 0.3 || mc.getCameraEntity().distanceToSqr(car) > RANGE * RANGE) {
            return;
        }

        RandomSource random = car.getRandom();
        double yaw = Math.toRadians(car.getYRot());
        Vec3 ahead = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 left = new Vec3(Math.cos(yaw), 0.0, Math.sin(yaw));
        VehicleSpec spec = car.spec();
        Vec3 tail = car.position().add(ahead.scale(spec.minZ + (bike ? 0.35 : 0.5))).add(0.0, bike ? -0.2 : 0.25, 0.0);
        if (driven && share > 0.05F) {
            int tongues = boost ? 3 : 1;
            for (int side = bike ? 0 : -1; side <= (bike ? 0 : 1); side += 2) {
                for (int i = 0; i < tongues; i++) {
                    // la flamme part avec la voiture, un peu moins vite : elle s'etire derriere au lieu de rester en l'air
                    Vec3 at = tail.add(left.scale(side * 0.8)).add(motion.scale(random.nextDouble()));
                    Vec3 out = motion.scale(0.72).subtract(ahead.scale((boost ? 0.55 : 0.14) * (0.7 + 0.6 * random.nextDouble())));
                    VehicleParticles.flame(level, at.x, at.y, at.z, out.x, out.y, out.z, boost && i > 0 ? TURBO : CRUISE, boost ? 0.62F : 0.26F);
                }
            }
        }
        if (car.drifting()) {
            for (int side = -1; side <= 1; side += 2) {
                Vec3 at = car.position().add(ahead.scale(spec.thrusterRearZ)).add(left.scale(side * (bike ? 0.5 : 1.6))).add(0.0, spec.minY * 0.8, 0.0);
                for (int i = 0; i < 3; i++) {
                    level.addParticle(ModParticles.JAK_VEHICLE_SPARK.get(), at.x, at.y, at.z,
                            motion.x * 0.5 + (random.nextDouble() - 0.5) * 0.5, 0.15 + 0.3 * random.nextDouble(), motion.z * 0.5 + (random.nextDouble() - 0.5) * 0.5);
                }
            }
        }
        if (speed > 0.5) {
            spray(level, car, motion, speed, left, random);
        }
    }

    /** L'ecume : deux gerbes qui s'ouvrent de part et d'autre, quand il rase l'eau. */
    private static void spray(ClientLevel level, JakVehicleEntity car, Vec3 motion, double speed, Vec3 left, RandomSource random) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(Mth.floor(car.getX()), Mth.floor(car.getY()), Mth.floor(car.getZ()));
        for (int k = 0; k < 6; k++) {
            if (level.getFluidState(pos).is(FluidTags.WATER)) {
                double y = pos.getY() + 0.95;
                for (int side = -1; side <= 1; side += 2) {
                    for (int i = 0; i < 2 + (int) (2 * speed); i++) {
                        Vec3 at = car.position().subtract(motion.scale(random.nextDouble())).add(left.scale(side * (0.9 + 0.8 * random.nextDouble())));
                        level.addParticle(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, at.x, y, at.z,
                                left.x * side * 0.12 * speed + motion.x * 0.15, 0.10 + 0.12 * speed * random.nextDouble(), left.z * side * 0.12 * speed + motion.z * 0.15);
                    }
                }
                return;
            }
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                return;
            }
            pos.move(0, -1, 0);
        }
    }
}
