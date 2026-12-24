package com.emerald.mixin;

import com.emerald.client.WeaponGlow;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * LA LUEUR DES ARMES (cahier §116) se dessine dans le rendu meme de l'objet, une fois celui-ci place. Les
 * calques d'avant rejouaient les gestes de la main (coup, equipement, Better Combat) pour deviner cette
 * place, et manquaient l'arc bande.
 */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"), require = 0)
    private void emeraldweapons$glow(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
                                     MultiBufferSource buffer, int light, int overlay, BakedModel model,
                                     CallbackInfo callback) {
        WeaponGlow.render(stack, context, pose, buffer, model);
    }
}
