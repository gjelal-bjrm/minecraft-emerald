package com.emerald.world.forest;

import com.emerald.block.ForestBlocks;
import com.emerald.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * LE SOL DE LA FORET, troncon par troncon. Des fleurs semees au hasard font un papier peint ; ici chaque espece a ses
 * NAPPES, dessinees par de grands bruits lents : une coulee de tulipes, une clairiere de marguerites, un sous-bois de
 * fougeres et de champignons, des herbes hautes ou l'on disparait. L'herbe de Prisme affleure en plaques.
 */
public class ForestFloorFeature extends Feature<NoneFeatureConfiguration> {
    private static final SimplexNoise SOIL = new SimplexNoise(RandomSource.create(11));
    private static final SimplexNoise DRIFT = new SimplexNoise(RandomSource.create(23));
    private static final SimplexNoise KIND = new SimplexNoise(RandomSource.create(37));
    private static final SimplexNoise WILD = new SimplexNoise(RandomSource.create(53));

    public ForestFloorFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        int x0 = context.origin().getX() & ~15, z0 = context.origin().getZ() & ~15;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                pos.set(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
                if (!level.getBlockState(pos).is(Blocks.GRASS_BLOCK) || !level.getBiome(pos).is(ArcenciumForest.BIOME)) {
                    continue;
                }
                double soil = SOIL.getValue(x / 34.0, z / 34.0) + 0.35 * SOIL.getValue(x / 9.0, z / 9.0);
                if (soil + 0.25 * (random.nextDouble() - 0.5) > 0.42) {
                    level.setBlock(pos, ModBlocks.PRISMATIC_GRASS_BLOCK.get().defaultBlockState(), 2);
                }
                pos.move(Direction.UP);
                if (level.isEmptyBlock(pos)) {
                    plant(level, random, pos, x, z);
                }
            }
        }
        return true;
    }

    private static void plant(WorldGenLevel level, RandomSource random, BlockPos pos, int x, int z) {
        double drift = DRIFT.getValue(x / 21.0, z / 21.0);
        double wild = WILD.getValue(x / 27.0, z / 27.0);
        int kind = Math.floorMod((int) Math.floor(3.2 * (KIND.getValue(x / 75.0, z / 75.0) + 1)), 4);
        float roll = random.nextFloat();
        if (drift > 0.42) {                                   // une nappe de fleurs, d'une seule espece ou presque
            int own = random.nextInt(9) == 0 ? random.nextInt(4) : kind;
            if (roll < 0.34F) {
                put(level, pos, ForestBlocks.FLOWERS.get(own).get().defaultBlockState());
                return;
            }
            if (roll < 0.40F) {
                tall(level, pos, ForestBlocks.TALL_FLOWERS.get(kind % 2).get().defaultBlockState());
                return;
            }
        } else if (drift > 0.22 && roll < 0.22F) {            // son ourlet de petales
            put(level, pos, ForestBlocks.PRISM_PETALS.get().defaultBlockState()
                    .setValue(PinkPetalsBlock.AMOUNT, 1 + random.nextInt(4)).setValue(PinkPetalsBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(random)));
            return;
        } else if (drift < -0.55) {                           // l'ombre : fougeres, champignons, cristaux
            if (roll < 0.30F) {
                put(level, pos, ForestBlocks.PRISM_FERN.get().defaultBlockState());
                return;
            }
            if (roll < 0.345F) {
                put(level, pos, ForestBlocks.GLOWCAP.get().defaultBlockState());
                return;
            }
            if (roll < 0.36F) {
                put(level, pos, ForestBlocks.CRYSTAL_SPROUT.get().defaultBlockState());
                return;
            }
        }
        float rest = random.nextFloat();
        if (wild > 0.45 && rest < 0.30F) {
            tall(level, pos, ForestBlocks.TALL_PRISM_GRASS.get().defaultBlockState());
        } else if (rest < (wild > 0.1 ? 0.52F : 0.30F)) {
            put(level, pos, ForestBlocks.PRISM_GRASS.get().defaultBlockState());
        } else if (rest > 0.965F) {
            put(level, pos, ForestBlocks.PRISM_FERN.get().defaultBlockState());
        } else if (rest > 0.957F) {
            put(level, pos, ForestBlocks.FLOWERS.get(random.nextInt(4)).get().defaultBlockState());
        }
    }

    private static void put(WorldGenLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 2);
    }

    private static void tall(WorldGenLevel level, BlockPos pos, BlockState state) {
        if (level.isEmptyBlock(pos.above())) {
            DoublePlantBlock.placeAt(level, state, pos.immutable(), 2);
        }
    }
}
