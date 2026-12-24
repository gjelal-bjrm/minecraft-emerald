package com.emerald.client;

import com.emerald.fx.WeaponFx;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.weapons.ArcenciumScepterItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * LE GESTE DU SCEPTRE (24 dec. 2026, cahier §120) : « quand on tire, il reste statique ».
 *
 * Le tir : le sceptre se cabre, fouette vers l'avant, puis revient ; le huitieme est plus ample. L'onde (clic
 * droit) : il se leve, puis s'abat. Un tir qui en suit un autre repart de la ou etait le bras, sans saccade.
 * Le joueur voit son geste des le clic ; celui des autres part avec l'effet que le serveur envoie.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ScepterGesture {

    private static final float SHOT = 9.0F;
    private static final float WAVE = 20.0F;
    /** Le bras reste leve entre deux tirs, puis retombe. */
    private static final float GUARD = 12.0F;

    /** Un geste en cours ; whip et lift : la pose d'ou il repart. */
    private record Gesture(double start, boolean wave, float force, float side, float whip, float lift, float guard) {
    }

    /** L'instant d'un geste : l'elan vers l'avant (negatif : cabre), la levee, la garde du bras, le cote. */
    private record Pose(float whip, float lift, float guard, float side) {
    }

    private static final Pose REST = new Pose(0, 0, 0, 0);
    private static final Map<Integer, Gesture> LIVE = new HashMap<>();

    private ScepterGesture() {
    }

    private static double now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
    }

    /** Le clic du joueur : rien si la cadence n'est pas ecoulee, le serveur refusera aussi ce tir. */
    static void shoot(LocalPlayer player) {
        Gesture last = LIVE.get(player.getId());
        if (last == null || last.wave || now() - last.start >= ArcenciumScepterItem.BOLT_COOLDOWN - 0.5) {
            begin(player.getId(), false, 1.0F);
        }
    }

    /** Un effet du serveur : le geste des autres, et l'ampleur du huitieme tir pour tous. */
    static void onEffect(WeaponFx.Kind kind, int entity, float scale) {
        LocalPlayer own = Minecraft.getInstance().player;
        if (entity < 0 || kind != WeaponFx.Kind.CAST && kind != WeaponFx.Kind.CONCORD) {
            return;
        }
        boolean wave = kind == WeaponFx.Kind.CONCORD;
        Gesture g = LIVE.get(entity);
        if (own == null || own.getId() != entity || wave || WeaponFx.photoAge >= 0) {
            begin(entity, wave, scale > 1.3F ? 1.45F : 1.0F);
        } else if (scale > 1.3F && g != null && !g.wave) {
            LIVE.put(entity, new Gesture(g.start, false, 1.45F, g.side, g.whip, g.lift, g.guard));
        }
    }

    private static void begin(int entity, boolean wave, float force) {
        Pose from = pose(entity);
        Gesture last = LIVE.get(entity);
        double now = now();
        LIVE.values().removeIf(g -> now - g.start > 60 || g.start > now + 1);
        LIVE.put(entity, new Gesture(now, wave, wave ? 1.0F : force, last != null && last.side > 0 ? -1 : 1, from.whip, from.lift, from.guard));
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Une suite de poses cles (instant, valeur), en douceur de l'une a l'autre. */
    private static float keys(float t, float... k) {
        for (int i = 2; i < k.length; i += 2) {
            if (t < k[i]) {
                return Mth.lerp(ease((t - k[i - 2]) / (k[i] - k[i - 2])), k[i - 1], k[i + 1]);
            }
        }
        return k[k.length - 1];
    }

    private static Pose pose(int entity) {
        Gesture g = LIVE.get(entity);
        if (g == null) {
            return REST;
        }
        float t = WeaponFx.photoAge >= 0 ? WeaponFx.photoAge : (float) (now() - g.start);
        if (t < 0 || t > WAVE + GUARD) {
            return REST;
        }
        if (g.wave) {
            return new Pose(keys(t, 0, g.whip, 4, -0.55F, 7, 1.25F, 11, 1.0F, WAVE, 0),
                    keys(t, 0, g.lift, 4, 1, 7, -0.35F, 11, -0.25F, WAVE, 0),
                    keys(t, 0, g.guard, 2, 1, 13, 1, WAVE, 0), 0);
        }
        float f = g.force;
        return new Pose(keys(t, 0, g.whip, 0.9F, -0.35F * f, 2.4F, f, 4.2F, 0.45F * f, 5.6F, -0.10F * f, SHOT, 0),
                keys(t, 0, g.lift, 0.9F, 0.18F * f, 2.4F, 0, SHOT, 0),
                keys(t, 0, g.guard, 1, 1, GUARD, 1, GUARD + 8, 0),
                g.side * keys(t, 0, 0, 2.4F, 1, SHOT, 0));
    }

    private static boolean uses(LivingEntity entity, HumanoidArm arm) {
        boolean main = entity.getMainHandItem().getItem() instanceof ArcenciumScepterItem;
        if (!main && !(entity.getOffhandItem().getItem() instanceof ArcenciumScepterItem)) {
            return false;
        }
        return main == (arm == entity.getMainArm());
    }

    /** Vu de dehors : appele a la fin de la pose du modele (mixin/HumanoidModelMixin). */
    public static void arms(HumanoidModel<?> model, LivingEntity entity) {
        if (LIVE.isEmpty() || !LIVE.containsKey(entity.getId())) {
            return;
        }
        Pose p = pose(entity.getId());
        if (p.guard <= 0) {
            return;
        }
        for (HumanoidArm arm : HumanoidArm.values()) {
            if (!uses(entity, arm)) {
                continue;
            }
            ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
            int side = arm == HumanoidArm.RIGHT ? 1 : -1;
            float x = -1.25F + 0.62F * p.whip - 0.95F * p.lift + 0.8F * model.head.xRot;
            float y = model.head.yRot - side * 0.12F + 0.10F * p.side;
            part.xRot = Mth.lerp(p.guard, part.xRot, x);
            part.yRot = Mth.lerp(p.guard, part.yRot, y);
            part.zRot = Mth.lerp(p.guard, part.zRot, 0.06F * p.side);
        }
    }

    private static final IClientItemExtensions EXTENSIONS = new IClientItemExtensions() {
        @Override
        public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                               float partial, float equip, float swing) {
            int side = arm == HumanoidArm.RIGHT ? 1 : -1;
            // le point de la main du jeu (ItemInHandRenderer.applyItemArmTransform)
            pose.translate(side * 0.56F, -0.52F - 0.6F * equip, -0.72F);
            Pose p = uses(player, arm) ? pose(player.getId()) : REST;
            // vers l'avant : la tete du sceptre va vers le viseur, et la main avance
            pose.translate(-side * 0.10F * p.whip, 0.04F * p.whip + 0.30F * p.lift, -0.20F * p.whip + 0.06F * p.lift);
            pose.mulPose(Axis.XP.rotationDegrees(-40.0F * p.whip + 14.0F * p.lift));
            pose.mulPose(Axis.ZP.rotationDegrees(side * 13.0F * p.whip + 5.0F * p.side));
            return true;
        }
    };

    @SubscribeEvent
    public static void onExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(EXTENSIONS, com.emerald.item.ModItems.ARCENCIUM_SCEPTER.get());
    }
}
