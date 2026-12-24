package com.emerald.mixin;

import com.emerald.client.ScepterGesture;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Le bras qui tient le sceptre, avant que les manches et l'armure ne copient sa pose. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void emeraldweapons$scepter(LivingEntity entity, float limbSwing, float limbSwingAmount, float age,
                                        float headYaw, float headPitch, CallbackInfo ci) {
        ScepterGesture.arms((HumanoidModel<?>) (Object) this, entity);
    }
}
