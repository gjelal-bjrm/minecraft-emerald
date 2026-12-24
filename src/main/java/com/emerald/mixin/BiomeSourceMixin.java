package com.emerald.mixin;

import com.emerald.world.forest.ArcenciumForest;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/**
 * La Foret d'Arcencium parmi les biomes possibles : sans quoi rien n'y pousse, et « /locate » l'ignore. A la LECTURE de la
 * liste, pas a sa construction : elle se dresse une fois pour toutes, parfois avant que le serveur ne connaisse nos biomes.
 */
@Mixin(BiomeSource.class)
public abstract class BiomeSourceMixin {
    @Unique
    private Set<Holder<Biome>> emeraldweapons$with;

    @Inject(method = "possibleBiomes", at = @At("RETURN"), cancellable = true)
    private void emeraldweapons$possible(CallbackInfoReturnable<Set<Holder<Biome>>> callback) {
        if ((Object) this instanceof MultiNoiseBiomeSource) {
            if (this.emeraldweapons$with == null) {
                this.emeraldweapons$with = ArcenciumForest.among(callback.getReturnValue());
            }
            if (this.emeraldweapons$with != null) {
                callback.setReturnValue(this.emeraldweapons$with);
            }
        }
    }
}
