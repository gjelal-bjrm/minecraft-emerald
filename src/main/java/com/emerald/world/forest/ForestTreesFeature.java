package com.emerald.world.forest;

import com.emerald.world.ModConfiguredFeatures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.fml.ModList;

import java.util.List;

/**
 * Les arbres, SEULEMENT SI DYNAMIC TREES N'EST PAS LA. Avec lui -- c'est le cas dans le modpack -- la foret est faite de ses
 * arbres vivants, troncs ronds et branches vraies (trees/emeraldweapons) ; sans lui, elle ne doit pas etre une prairie.
 */
public class ForestTreesFeature extends Feature<NoneFeatureConfiguration> {
    private static final List<ResourceKey<ConfiguredFeature<?, ?>>> KINDS = List.of(ModConfiguredFeatures.PRISM_TREE_TALL, ModConfiguredFeatures.PRISM_TREE_GRAND,
            ModConfiguredFeatures.VIOLET_TREE, ModConfiguredFeatures.VIOLET_TREE, ModConfiguredFeatures.AMBER_TREE, ModConfiguredFeatures.AZURE_TREE);

    public ForestTreesFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (ModList.get().isLoaded("dynamictrees")) {
            return false;
        }
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        int x0 = context.origin().getX() & ~15, z0 = context.origin().getZ() & ~15;
        for (int k = 0; k < 5; k++) {
            int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16);
            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), z);
            if (level.getBiome(pos).is(ArcenciumForest.BIOME)) {
                level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolder(KINDS.get(random.nextInt(KINDS.size())))
                        .ifPresent(tree -> tree.value().place(level, context.chunkGenerator(), random, pos));
            }
        }
        return true;
    }
}
