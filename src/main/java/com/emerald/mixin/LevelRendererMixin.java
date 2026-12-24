package com.emerald.mixin;

import com.emerald.client.ArenaClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sans shader, les nuages plats du jeu passaient devant le ciel du boss (cahier §133) : tant qu'il est la, ils lui laissent la
 * place. Sodium dessine les siens des l'entree de la methode ; la priorite basse nous fait passer avant lui.
 */
@Mixin(value = LevelRenderer.class, priority = 500)
public abstract class LevelRendererMixin {

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true, require = 0)
    private void emeraldweapons$bossSky(PoseStack pose, Matrix4f view, Matrix4f projection, float partial, double x, double y, double z, CallbackInfo info) {
        if (ArenaClient.clearsClouds(x, z)) {
            info.cancel();
        }
    }
}
