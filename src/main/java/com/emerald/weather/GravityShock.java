package com.emerald.weather;

import com.emerald.network.WeatherFxPayload;
import com.emerald.network.WeatherPulsePayload;
import com.emerald.particles.ModParticles;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * LE CHOC DE GRAVITE (cahier §115) : ce qui rend la Dechirure dangereuse.
 *
 * Elle allegeait tout le monde et ne reprochait rien a personne : la plus douce des tempetes. La
 * gravite revient donc par a-coups. Trois secondes d'annonce -- un son grave qui monte, les rochers
 * suspendus qui tremblent, un mot a l'ecran -- puis elle RETOMBE : ce qui est en l'air est plaque au
 * sol et le paie, jusqu'a un quart de la vie selon la hauteur. Qui a les pieds par terre ne sent
 * qu'une secousse. On saute toujours pour les eclats ; il faut choisir quand.
 */
public final class GravityShock {

    /** L'annonce, en tiques. */
    public static final int WARN = 60;
    /** Combien de temps la gravite reste entiere apres le choc. */
    private static final int HEAVY = 40;
    private static final int GAP_MIN = 500;
    private static final int GAP_SPAN = 260;
    /** A cette hauteur au-dessus du sol, le coup vaut un quart de la vie. */
    private static final double FULL_HEIGHT = 9.0;

    private static long shockAt = -1;
    private static long heavyUntil;
    /** Ceux qui tombent : la part de vie qu'ils paieront en touchant le sol. */
    private static final Map<UUID, Float> falling = new HashMap<>();

    private GravityShock() {
    }

    static void begin(ServerLevel level) {
        shockAt = level.getGameTime() + 400;
        heavyUntil = 0;
        falling.clear();
    }

    /** Pour les essais : le prochain choc s'annonce tout de suite. */
    public static void debugSoon(ServerLevel level) {
        shockAt = level.getGameTime() + WARN + 1;
    }

    static void clear() {
        shockAt = -1;
        heavyUntil = 0;
        falling.clear();
    }

    /** Vrai tant que la gravite est revenue : la tempete n'allege plus personne. */
    static boolean heavy(ServerLevel level) {
        return level.getGameTime() < heavyUntil;
    }

    static void tick(ServerLevel level, int remaining) {
        long now = level.getGameTime();
        if (shockAt < 0) {
            begin(level);
        }
        // LE DERNIER CHOC EST LA FIN : la gravite revient pour de bon, une seconde et demie avant que
        // la tempete cesse, et cela s'annonce comme les autres
        long last = now + remaining - 30;
        if (shockAt > last && last - WARN >= now) {
            shockAt = last;
        }
        if (now == shockAt - WARN) {
            warn(level);
        }
        if (now >= shockAt) {
            shockAt = now + GAP_MIN + level.random.nextInt(GAP_SPAN);
            shock(level);
        }
        land(level);
    }

    private static void warn(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, new WeatherFxPayload(WeatherFxPayload.GRAVITY_WARN,
                    player.getX(), player.getY(), player.getZ(), 0.0, 0.0, WARN));
            player.displayClientMessage(Component.translatable("game.emeraldweapons.gravity.warn")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), true);
            player.playNotifySound(SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.WEATHER, 1.4F, 0.55F);
            player.playNotifySound(SoundEvents.BEACON_POWER_SELECT, SoundSource.WEATHER, 0.8F, 0.5F);
        }
    }

    static void shock(ServerLevel level) {
        heavyUntil = level.getGameTime() + HEAVY;
        WeatherEffects.releaseGravity(level);
        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, new WeatherFxPayload(WeatherFxPayload.GRAVITY_SHOCK,
                    player.getX(), player.getY(), player.getZ(), 0.0, 0.0, HEAVY));
            PacketDistributor.sendToPlayer(player, new WeatherPulsePayload(0xB060FF, 34, 130));
            player.playNotifySound(SoundEvents.WARDEN_SONIC_BOOM, SoundSource.WEATHER, 1.0F, 0.6F);
            player.playNotifySound(SoundEvents.GENERIC_EXPLODE.value(), SoundSource.WEATHER, 0.8F, 0.45F);
            slam(level, player);
            for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48.0),
                    m -> m.isAlive() && !m.isNoGravity() && !m.onGround())) {
                slam(level, mob);
            }
        }
    }

    /** Plaque au sol qui est en l'air. Rend la part de vie qu'il paiera, zero s'il a les pieds par terre. */
    public static float slam(ServerLevel level, LivingEntity entity) {
        // qui redescend d'une faille bleue est porte : le ciel l'a pris, il le repose (Rifts)
        if (entity.onGround() || entity.isInWater() || entity.isPassenger() || falling.containsKey(entity.getUUID()) || Rifts.aloft(entity)
                || entity instanceof ServerPlayer player && (player.isCreative() || player.isSpectator())) {
            return 0.0F;
        }
        double height = height(level, entity);
        if (height < 1.0) {
            return 0.0F;                        // une marche, un petit saut : rien
        }
        if (entity instanceof ServerPlayer player && player.isFallFlying()) {
            player.stopFallFlying();
        }
        entity.setDeltaMovement(new Vec3(0.0, -2.4, 0.0));
        entity.hurtMarked = true;
        float share = (float) Math.min(StormRules.DIRECT, 0.08 + (StormRules.DIRECT - 0.08) * height / FULL_HEIGHT);
        falling.put(entity.getUUID(), share);
        return share;
    }

    private static double height(ServerLevel level, LivingEntity entity) {
        net.minecraft.core.BlockPos.MutableBlockPos pos = entity.blockPosition().mutable();
        int down = 0;
        while (down < 24 && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
            pos.move(0, -1, 0);
            down++;
        }
        return entity.getY() - (pos.getY() + 1);
    }

    private static void land(ServerLevel level) {
        Iterator<Map.Entry<UUID, Float>> it = falling.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Float> entry = it.next();
            if (!(level.getEntity(entry.getKey()) instanceof LivingEntity entity) || !entity.isAlive()
                    || entity.isInWater() || level.getGameTime() > heavyUntil + 40) {
                it.remove();
                continue;
            }
            if (!entity.onGround()) {
                continue;
            }
            it.remove();
            hit(level, entity, entry.getValue());
        }
    }

    /** L'arrivee au sol : le coup, la poussiere, le bruit. */
    public static void hit(ServerLevel level, LivingEntity entity, float share) {
        entity.fallDistance = 0.0F;
        StormRules.hurt(entity, level.damageSources().fall(), share, 3.0F);
        level.sendParticles(ModParticles.QUAKE_DUST.get(), entity.getX(), entity.getY() + 0.1, entity.getZ(),
                26, 1.1, 0.1, 1.1, 0.0);
        level.playSound(null, entity.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.WEATHER,
                1.0F, 0.8F);
    }
}
