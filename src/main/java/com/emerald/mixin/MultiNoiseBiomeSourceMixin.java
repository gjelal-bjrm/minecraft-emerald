package com.emerald.mixin;

import com.emerald.world.forest.ArcenciumForest;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** La Foret d'Arcencium prend sa place dans la carte des biomes, quel que soit le mod qui l'a dressee (cahier §124). */
@Mixin(MultiNoiseBiomeSource.class)
public abstract class MultiNoiseBiomeSourceMixin {

    @Inject(method = "getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;", at = @At("RETURN"), cancellable = true)
    private void emeraldweapons$forest(int x, int y, int z, Climate.Sampler sampler, CallbackInfoReturnable<Holder<Biome>> callback) {
        Holder<Biome> original = callback.getReturnValue();
        Holder<Biome> forest = ArcenciumForest.at(original, x, z);
        if (forest != original) {
            callback.setReturnValue(forest);
        }
    }
}
