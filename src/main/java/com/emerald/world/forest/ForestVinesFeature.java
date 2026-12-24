package com.emerald.world.forest;

import com.emerald.block.ForestBlocks;
import com.emerald.block.LightVineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Les lianes de lumiere, une fois les arbres debout : sous les feuillages hauts, jamais a hauteur de tete. */
public class ForestVinesFeature extends Feature<NoneFeatureConfiguration> {
    public ForestVinesFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        int x0 = context.origin().getX() & ~15, z0 = context.origin().getZ() & ~15;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 18; k++) {
            int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16);
            int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            pos.set(x, top, z);
            // du ciel vers le sol : la premiere feuille qui a du vide dessous
            for (int y = top; y > level.getMinBuildHeight() + 8; y--) {
                pos.setY(y);
                if (level.getBlockState(pos).is(BlockTags.LEAVES) && level.isEmptyBlock(pos.below())) {
                    int free = 0;
                    while (free < 14 && level.isEmptyBlock(pos.below(free + 1))) {
                        free++;
                    }
                    int length = Math.min(free - 3, 1 + random.nextInt(6));
                    if (length > 0 && level.getBiome(pos).is(ArcenciumForest.BIOME)) {
                        for (int i = 1; i <= length; i++) {
                            level.setBlock(pos.move(Direction.DOWN), ForestBlocks.LIGHT_VINE.get().defaultBlockState().setValue(LightVineBlock.TIP, i == length), 2);
                        }
                    }
                    break;
                }
                if (top - y > 40) {
                    break;
                }
            }
        }
        return true;
    }
}
