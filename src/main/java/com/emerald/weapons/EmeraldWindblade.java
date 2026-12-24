package com.emerald.weapons;

import com.emerald.artifact.Artifact;
import com.emerald.artifact.ArtifactEvents;
import com.emerald.artifact.Artifacts;
import com.emerald.effects.ModEffects;
import com.emerald.fx.WeaponFx;
import com.emerald.init.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public class EmeraldWindblade extends SwordItem {

    public EmeraldWindblade(Tier tier, Item.Properties properties) {
        super(tier, properties);
    }

    private static final Map<UUID, Long> colorEffectCooldowns = new WeakHashMap<>();
    private static final long COOLDOWN_MS = 5000;

    // Zone d'électrification : stocke la position du dernier impact et le timestamp
    // Clé = UUID de l'attaquant, valeur = [x, y, z, timestamp_ms]
    private static final Map<UUID, double[]> electrifiedZones = new WeakHashMap<>();
    private static final long ELECTRIFY_DURATION_MS = 3000; // 3 secondes
    private static final double ELECTRIFY_RADIUS     = 2.0;  // blocs

    public static float getCooldownProgress(UUID uuid) {
        long now = System.currentTimeMillis();
        long lastUse = colorEffectCooldowns.getOrDefault(uuid, 0L);
        long elapsed = now - lastUse;
        if (elapsed >= COOLDOWN_MS) return 0f;
        return 1f - (elapsed / (float) COOLDOWN_MS);
    }

    /**
     * Synergie arc -> epee : une cible portant la Marque Prismatique (posee par
     * la Fleche Prismatique de l'Arcencium Bow) voit les chances de proc de
     * l'epee DOUBLEES : cooldown des cristaux divise par 2, chances d'Aura et
     * de Thunder multipliees par 2.
     */
    public static double procMultiplier(LivingEntity target) {
        return target.hasEffect(ModEffects.PRISMATIC_MARK) ? 2.0 : 1.0;
    }

    /**
     * Multiplicateur applique a la montee de Fureur.
     *
     * Le Regulateur de Lame se cumule avec la synergie de la Marque : une cible
     * marquee frappee par une lame reglee monte quatre fois plus vite. C'est
     * volontaire -- c'est la recompense de qui joue les trois armes ensemble.
     */
    public static double furyMultiplier(LivingEntity attacker, LivingEntity target) {
        double mult = procMultiplier(target);
        if (Artifacts.has(attacker.getMainHandItem(), Artifact.REGULATEUR_DE_LAME)) {
            mult *= 2.0;
        }
        return mult;
    }

    /**
     * Lame de Chaine : le coup se propage aux ennemis colles a la cible.
     *
     * Les eclats sont volontairement plus faibles que le coup d'origine, sinon
     * l'epee balaierait un groupe entier pour le prix d'une frappe.
     */
    public static void chainStrike(LivingEntity attacker, LivingEntity target) {
        if (!Artifacts.has(attacker.getMainHandItem(), Artifact.LAME_DE_CHAINE)
                || attacker.level().isClientSide) {
            return;
        }
        double splash = (double) attacker.getAttributeValue(
                net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * 0.45;
        for (LivingEntity foe : attacker.level().getEntitiesOfClass(LivingEntity.class,
                target.getBoundingBox().inflate(2.5),
                e -> e != attacker && e != target && e.isAlive()
                        && e instanceof net.minecraft.world.entity.monster.Enemy)) {
            foe.hurt(attacker.damageSources().mobAttack(attacker), (float) splash);
            if (attacker.level() instanceof ServerLevel server) {
                Vec3 from = WeaponFx.middle(target);
                WeaponFx.send(server, WeaponFx.Kind.BEAM, from, WeaponFx.middle(foe).subtract(from),
                        server.random.nextInt(WeaponFx.RAINBOW), 1.0F, null);
            }
        }
    }

    private static boolean canTriggerColorEffect(LivingEntity attacker, double mult) {
        long now = System.currentTimeMillis();
        long cooldown = (long) (COOLDOWN_MS / mult);
        return colorEffectCooldowns.getOrDefault(attacker.getUUID(), 0L) + cooldown <= now;
    }

    private static void updateColorEffectCooldown(LivingEntity attacker) {
        colorEffectCooldowns.put(attacker.getUUID(), System.currentTimeMillis());
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    @Override
    public int getEnchantmentValue() {
        return 22;
    }

    private float applyCrystallineEffects(LivingEntity attacker) {
        float damageMultiplier = 1.0f;
        if (attacker instanceof Player player && player.hasEffect(ModEffects.CRYSTALLINE_AURA)) {
            if (Math.random() < 0.15) {
                damageMultiplier = 1.2f;
            }
            float realDamage = (float) player.getAttributeValue(
                    net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE
            ) * damageMultiplier;
            player.heal(realDamage * 0.05f);
        }
        return damageMultiplier;
    }

    private static final String TAG_HUE = "ArcenciumBladeHue";
    /** Feu, repulsion, aveuglement, poison, lenteur : l'indice de leur couleur dans le prisme. */
    private static final int[] GEMS = {0, 1, 2, 6, 3};

    private void procDamageType(LivingEntity target, LivingEntity attacker, ServerLevel serverLevel, Level level, double mult) {
        // le croissant du coup : la couleur suivante du prisme a chaque frappe
        int hue = attacker.getPersistentData().getInt(TAG_HUE) % WeaponFx.RAINBOW;
        attacker.getPersistentData().putInt(TAG_HUE, hue + 1);
        WeaponFx.send(serverLevel, WeaponFx.Kind.SLASH, WeaponFx.middle(target),
                WeaponFx.middle(target).subtract(attacker.getEyePosition()), hue, 1.0F, null);
        if (canTriggerColorEffect(attacker, mult)) {
            updateColorEffectCooldown(attacker);
            int colorIndex = level.random.nextInt(5);
            Vec3 p = target.position();
            WeaponFx.send(serverLevel, WeaponFx.Kind.GEM, p, p.subtract(attacker.position()), GEMS[colorIndex],
                    target.getBbHeight(), target);
            WeaponFx.sound(serverLevel, p, ModSounds.SWORD_ELEMENT.get(), 0.9F, 0.88F + 0.08F * colorIndex);

            switch (colorIndex) {
                case 0 -> {
                    target.setRemainingFireTicks(4 * 20);
                }
                case 1 -> {
                    Vec3 knock = p.subtract(attacker.position()).normalize().scale(1.5);
                    target.push(knock.x, 0.4, knock.z);
                }
                case 2 -> {
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 10 * 20));
                }
                case 3 -> {
                    target.addEffect(new MobEffectInstance(MobEffects.POISON, 15 * 20));
                }
                case 4 -> {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10 * 20, 1));
                }
            }
        } else {
            WeaponFx.sound(serverLevel, target.position(), ModSounds.SWORD_HIT.get(), 0.8F, 0.94F + 0.12F * level.random.nextFloat());
        }
    }

    /** Niveau maximal de la Fureur Cristalline (amplificateur 0 a 2). */
    public static final int MAX_FURY_AMPLIFIER = 2;

    private static final int FURY_TICKS = 20 * 20;

    /**
     * La Fureur monte d'un cran a chaque declenchement au lieu de simplement se
     * reamorcer : rester au contact vaut mieux que frapper de loin par a-coups.
     */
    private void applyCrystallineBuff(LivingEntity attacker, Level level, double mult) {
        if (!(attacker instanceof Player player) || Math.random() >= 0.08 * mult) {
            return;
        }
        MobEffectInstance current = player.getEffect(ModEffects.CRYSTALLINE_AURA);
        int amplifier = current == null ? 0
                : Math.min(current.getAmplifier() + 1, MAX_FURY_AMPLIFIER);
        player.addEffect(new MobEffectInstance(ModEffects.CRYSTALLINE_AURA, FURY_TICKS, amplifier));
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 1.0f, 1.2f + 0.15f * amplifier);
    }

    /*
     * Vérifie si des ennemis se trouvent dans la zone d'électrification d'un attaquant
     * et leur applique un mini-choc (2 dégâts + ralentissement court) s'ils y entrent.
     * Appelée à chaque hurtEnemy, pas uniquement lors du proc Thunder.
     *
     * La zone est active ELECTRIFY_DURATION_MS ms après le dernier impact Thunder.
     * Un trait de foudre part du sol fendu vers chaque ennemi touché.
     */
    private void tickElectrifiedZone(LivingEntity attacker, ServerLevel serverLevel, Level level) {
        double[] zone = electrifiedZones.get(attacker.getUUID());
        if (zone == null) return;

        long now = System.currentTimeMillis();
        if (now - (long) zone[3] > ELECTRIFY_DURATION_MS) {
            electrifiedZones.remove(attacker.getUUID()); // zone expirée
            return;
        }

        double zx = zone[0], zy = zone[1], zz = zone[2];

        // Cherche les ennemis dans la zone
        AABB zoneBox = new AABB(
                zx - ELECTRIFY_RADIUS, zy - 0.5, zz - ELECTRIFY_RADIUS,
                zx + ELECTRIFY_RADIUS, zy + 2.5, zz + ELECTRIFY_RADIUS
        );

        List<Entity> nearby = level.getEntities(attacker, zoneBox,
                e -> e instanceof LivingEntity le && le != attacker);

        for (Entity e : nearby) {
            if (e instanceof LivingEntity le) {
                Vec3 ep = le.position();
                double dist = Math.sqrt((ep.x - zx) * (ep.x - zx) + (ep.z - zz) * (ep.z - zz));
                if (dist <= ELECTRIFY_RADIUS) {
                    le.hurt(le.damageSources().magic(), 2.0F);
                    le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2 * 20, 0));

                    Vec3 from = new Vec3(zx, zy + 0.1, zz);
                    WeaponFx.send(serverLevel, WeaponFx.Kind.BEAM, from, WeaponFx.middle(le).subtract(from), WeaponFx.RAINBOW, 1.0F, null);
                    WeaponFx.sound(serverLevel, ep, ModSounds.SWORD_HIT.get(), 0.6F, 1.35F);
                }
            }
        }
    }

    /*
     * 3% de chance par coup de déclencher Crystalline Thunder.
     * Enregistrement de la zone d'électrification dans electrifiedZones après l'impact
     */
    private void summonCrystallineThunder(LivingEntity target, LivingEntity attacker, ServerLevel serverLevel, Level level, double mult) {
        if (attacker instanceof Player player && Math.random() < 0.03 * mult) { // FIX: 0.93 → 0.03
            Vec3 attackerPos = attacker.position();
            Vec3 lookVec = attacker.getLookAngle();

            List<Entity> targets = level.getEntities(attacker, attacker.getBoundingBox().inflate(6.0), e ->
                    e instanceof LivingEntity le &&
                            le != attacker &&
                            e.position().subtract(attackerPos).normalize().dot(lookVec) > 0.5
            );

            for (Entity e : targets) {
                if (e instanceof LivingEntity le) {

                    WeaponFx.send(serverLevel, WeaponFx.Kind.THUNDER, le.position(), Vec3.ZERO, WeaponFx.RAINBOW, 1.0F, null);

                    le.hurt(le.damageSources().magic(), 15.0F);

                    le.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 15 * 20, 0));
                    le.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 15 * 20, 1));
                    le.setRemainingFireTicks(4 * 20);
                    le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15 * 20, 1));
                    le.addEffect(new MobEffectInstance(MobEffects.POISON, 15 * 20));
                    le.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 10 * 20));

                    // Pitch aléatoire : chaque tonnerre sonne différent
                    WeaponFx.sound(serverLevel, le.position(), ModSounds.SWORD_THUNDER.get(), 2.5F, 0.85F + level.random.nextFloat() * 0.25F);

                    // Enregistre la zone d'électrification au point d'impact
                    Vec3 impactPos = le.position();
                    electrifiedZones.put(player.getUUID(), new double[]{
                            impactPos.x, impactPos.y, impactPos.z,
                            System.currentTimeMillis()
                    });
                }
            }
        }
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        Level level = attacker.level();
        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            double mult = procMultiplier(target);   // x2 si Marque Prismatique
            applyCrystallineEffects(attacker);
            procDamageType(target, attacker, serverLevel, level, mult);
            // la Fureur suit son propre multiplicateur : le Regulateur de Lame
            // s'y ajoute sans doper aussi les procs de degats elementaires
            applyCrystallineBuff(attacker, level, furyMultiplier(attacker, target));
            summonCrystallineThunder(target, attacker, serverLevel, level, mult);
            chainStrike(attacker, target);
            // Vérifie et applique la zone d'électrification active à chaque coup
            tickElectrifiedZone(attacker, serverLevel, level);
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    /** L'usure ou la Rage changent a chaque coup : sans ceci, le jeu ressortait l'arme de la poche a chaque fois. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack after, boolean slotChanged) {
        return slotChanged || !before.is(after.getItem());
    }
}
