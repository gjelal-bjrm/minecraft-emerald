package com.emerald.entity;

import com.emerald.fx.WeaponFx;
import com.emerald.init.Jak3Registry;
import com.emerald.init.ModSounds;
import com.emerald.weapons.ArcenciumScepterItem;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Le trait du Sceptre d'Arcencium.
 *
 * Chaque tir porte une NOTE, de zero a sept : sa couleur du prisme ; la huitieme
 * est l'accord, aux sept couleurs. Elle ne change ni les
 * degats ni le soin. Le dessin est dans client/ArcFx (cahier §120).
 *
 * Sur un ennemi il blesse peu ; sur un allie il soigne. C'est ce double
 * comportement qui fait du sceptre une arme de soutien et non une troisieme
 * arme offensive : viser juste rapporte plus que viser fort.
 */
public class PrismaticBoltEntity extends ThrowableProjectile {

    public static final float DAMAGE = 2.5F;
    public static final float HEAL = 2.0F;

    /** Un meme allie ne peut etre soigne qu'a cet intervalle. */
    public static final int ALLY_HEAL_COOLDOWN = 30;      // 1,5 s

    private static final String TAG_LAST_HEAL = "ArcenciumLastHeal";

    private static final String TAG_POWER = "ArcenciumPower";

    private static final EntityDataAccessor<Byte> NOTE =
            SynchedEntityData.defineId(PrismaticBoltEntity.class, EntityDataSerializers.BYTE);
    /**
     * Part de degats que porte ce trait, de 0,6 a 1. Elle baisse quand le
     * joueur enchaine les tirs (voir ArcenciumScepterItem) et se lit sur le
     * trait lui-meme : affaibli, il est plus pale et plus petit.
     */
    private static final EntityDataAccessor<Float> POWER =
            SynchedEntityData.defineId(PrismaticBoltEntity.class, EntityDataSerializers.FLOAT);

    /** Client : par ou il est passe, le plus recent d'abord. */
    private final List<Vec3> trail = new ArrayList<>();

    public void setPower(float power) {
        this.entityData.set(POWER, power);
    }

    public float getPower() {
        return this.entityData.get(POWER);
    }

    public void setNote(int note) {
        this.entityData.set(NOTE, (byte) note);
    }

    public int note() {
        return this.entityData.get(NOTE);
    }

    public List<Vec3> trail() {
        return this.trail;
    }

    /**
     * Il part de l'oeil, pour toucher ce que l'on vise, mais se DESSINE sorti du sceptre : l'ecart se referme
     * en six ticks.
     */
    public Vec3 drawnFrom(Vec3 at, double age) {
        Vec3 dir = getDeltaMovement();
        double left = 1.0 - age / 6.0;
        if (left <= 0.0 || dir.lengthSqr() < 1.0e-6) {
            return at;
        }
        return at.add(ArcenciumScepterItem.toHand(dir).scale(left));
    }

    public PrismaticBoltEntity(EntityType<? extends PrismaticBoltEntity> type, Level level) {
        super(type, level);
    }

    public PrismaticBoltEntity(Level level, LivingEntity shooter) {
        super(Jak3Registry.PRISMATIC_BOLT.get(), shooter, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(NOTE, (byte) 0);
        builder.define(POWER, 1.0F);
    }

    @Override
    protected double getDefaultGravity() {
        return 0.003;                 // presque plat, mais pas tout a fait
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            this.trail.add(0, drawnFrom(new Vec3(this.xo, this.yo, this.zo), this.tickCount - 1));
            if (this.trail.size() > 7) {
                this.trail.remove(7);
            }
        }
        if (this.tickCount > 80) {
            this.discard();           // quatre secondes de vol au maximum
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (this.level().isClientSide || !(result.getEntity() instanceof LivingEntity target)) {
            return;
        }
        Entity owner = this.getOwner();
        if (isAlly(target, owner)) {
            heal(target);
        } else {
            target.hurt(this.damageSources().indirectMagic(this, owner), DAMAGE * getPower());
        }
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat(TAG_POWER, getPower());
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains(TAG_POWER)) {
            setPower(tag.getFloat(TAG_POWER));
        }
    }

    /** Un allie : le tireur lui-meme, un autre joueur, ou une creature apprivoisee. */
    private static boolean isAlly(LivingEntity target, Entity owner) {
        if (target instanceof Player) {
            return true;
        }
        return target instanceof TamableAnimal tame && tame.isTame()
                && owner instanceof LivingEntity living && tame.isOwnedBy(living);
    }

    /**
     * Le soin est plafonne dans le temps par cible, sinon un tir soutenu sur
     * un coequipier le rendrait invulnerable a peu de frais.
     */
    private void heal(LivingEntity target) {
        long now = target.level().getGameTime();
        long last = target.getPersistentData().getLong(TAG_LAST_HEAL);
        if (last != 0 && now - last < ALLY_HEAL_COOLDOWN) {
            return;
        }
        target.getPersistentData().putLong(TAG_LAST_HEAL, now);
        target.heal(HEAL);

        // LE CALICE DE CONCORDE rend au porteur la moitie de ce qu'il donne.
        //
        // La moitie et non la totalite : le Sceptre doit rester une arme qui
        // soigne LES AUTRES. Un soin plein ferait du tir sur coequipier la
        // meilleure facon de se soigner soi-meme, et le role de soutien
        // deviendrait un role d'egoiste.
        if (getOwner() instanceof net.minecraft.world.entity.player.Player caster
                && caster != target
                && com.emerald.artifact.Artifacts.wearing(caster,
                        com.emerald.artifact.Artifact.CALICE_DE_CONCORDE)) {
            caster.heal(HEAL * 0.5F);
        }
        if (this.level() instanceof ServerLevel server) {
            WeaponFx.send(server, WeaponFx.Kind.HEAL, target.position(), Vec3.ZERO, 3, 1.0F, target);
            WeaponFx.sound(server, target.position(), ModSounds.SCEPTER_HEAL.get(), 0.8F, 1.0F);
        }
    }

    /**
     * L'impact compte autant que le trajet : sans eclat a l'arrivee, le rayon
     * parait s'eteindre au lieu de frapper.
     */
    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (this.level() instanceof ServerLevel server) {
            Vec3 face = result instanceof BlockHitResult block ? Vec3.atLowerCornerOf(block.getDirection().getNormal())
                    : getDeltaMovement().scale(-1.0);
            boolean chord = note() == WeaponFx.RAINBOW;
            WeaponFx.send(server, WeaponFx.Kind.BOLT_HIT, result.getLocation(), face, note(),
                    (chord ? 1.5F : 0.9F) * (0.6F + 0.4F * getPower()), null);
            WeaponFx.sound(server, result.getLocation(), ModSounds.SCEPTER_HIT.get(), chord ? 1.0F : 0.75F, (chord ? 0.85F : 1.0F) * ArcenciumScepterItem.vary(server));
        }
        this.discard();
    }
}
