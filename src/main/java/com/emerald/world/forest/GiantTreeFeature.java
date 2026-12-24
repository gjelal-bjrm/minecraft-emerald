package com.emerald.world.forest;

import com.emerald.block.ForestBlocks;
import com.emerald.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * L'ARBRE GEANT : trente blocs de haut, un tronc ou l'on peut tourner autour, des racines qui courent, des branches qui
 * montent puis plient sous leurs nuages de feuilles. Rare : on le voit de loin, au-dessus des autres, et on y va.
 * Pose au centre de son troncon, il tient dans les neuf que la generation laisse ecrire.
 */
public class GiantTreeFeature extends Feature<NoneFeatureConfiguration> {
    public GiantTreeFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        int x0 = (context.origin().getX() & ~15) + 6 + random.nextInt(4), z0 = (context.origin().getZ() & ~15) + 6 + random.nextInt(4);
        int y0 = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x0, z0);
        BlockPos base = new BlockPos(x0, y0, z0);
        if (!level.getBiome(base).is(ArcenciumForest.BIOME) || !level.getBlockState(base.below()).is(BlockTags.DIRT)) {
            return false;
        }
        for (int k = 0; k < 8; k++) {                          // ni sur une falaise, ni dans l'eau
            int x = x0 + (int) (5 * Mth.cos(k * Mth.HALF_PI / 2)), z = z0 + (int) (5 * Mth.sin(k * Mth.HALF_PI / 2));
            if (Math.abs(level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - y0) > 4 || !level.getFluidState(new BlockPos(x, y0, z)).isEmpty()) {
                return false;
            }
        }
        int kind = random.nextInt(4);
        BlockState log = kind == 0 ? ModBlocks.PRISM_LOG.get().defaultBlockState() : ForestBlocks.ESSENCES.get(kind - 1).log().get().defaultBlockState();
        BlockState leaves = kind == 0 ? ModBlocks.PRISM_LEAVES.get().defaultBlockState() : ForestBlocks.ESSENCES.get(kind - 1).leaves().get().defaultBlockState();
        new Builder(level, random, log, leaves, kind == 3).grow(x0 + 0.5, y0, z0 + 0.5);
        return true;
    }

    private static final class Builder {
        private final WorldGenLevel level;
        private final RandomSource random;
        private final BlockState log;
        private final BlockState leaves;
        private final boolean weeping;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        Builder(WorldGenLevel level, RandomSource random, BlockState log, BlockState leaves, boolean weeping) {
            this.level = level;
            this.random = random;
            this.log = log;
            this.leaves = leaves;
            this.weeping = weeping;
        }

        void grow(double x, double y, double z) {
            int tall = 25 + random.nextInt(10);
            double lean = random.nextDouble() * Mth.TWO_PI, bend = 1.2 + 1.6 * random.nextDouble();
            // les racines : elles partent du tronc et suivent le terrain
            int roots = 6 + random.nextInt(3);
            for (int k = 0; k < roots; k++) {
                double a = k * Mth.TWO_PI / roots + 0.5 * random.nextDouble();
                int length = 5 + random.nextInt(4);
                for (double t = 0; t <= 1; t += 0.5 / length) {
                    double b = a + 0.7 * t * Math.sin(k * 2.1 + t * 3);
                    double rx = x + Math.cos(b) * (1.5 + length * t), rz = z + Math.sin(b) * (1.5 + length * t);
                    int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, Mth.floor(rx), Mth.floor(rz));
                    double high = 3.4 * (1 - t) * (1 - t);
                    for (double h = -1; h <= high; h++) {
                        wood(rx, Math.min(ground, y + 2) + h, rz, Direction.Axis.Y);
                    }
                }
            }
            // le tronc
            double[][] axis = new double[tall + 1][];
            for (int h = 0; h <= tall; h++) {
                double t = h / (double) tall;
                double off = bend * Math.sin(t * Math.PI * 0.9);
                axis[h] = new double[]{x + Math.cos(lean) * off, z + Math.sin(lean) * off};
                double r = 1.35 + 1.15 * Math.pow(1 - t, 1.5) + 0.9 * Math.pow(Math.max(0, 1 - h / 5.0), 2);
                disc(axis[h][0], y + h, axis[h][1], r);
            }
            for (int h = -3; h < 0; h++) {
                disc(x, y + h, z, 2.3);
            }
            // les branches, en spirale ; les basses sont les plus longues
            int branches = 9 + random.nextInt(3);
            for (int k = 0; k < branches; k++) {
                double t = k / (branches - 1.0);
                int from = (int) (tall * (0.42 + 0.50 * t));
                double a = k * 2.399963 + 0.4 * random.nextDouble();
                double length = 10.5 - 5 * t + 1.5 * random.nextDouble();
                double rise = 3.2 + 2.5 * random.nextDouble();
                double px = 0, py = 0, pz = 0;
                for (double s = 0; s <= 1; s += 0.4 / length) {
                    double b = a + 0.5 * s * Math.sin(k + s * 2);
                    px = axis[from][0] + Math.cos(b) * length * s;
                    pz = axis[from][1] + Math.sin(b) * length * s;
                    py = y + from + rise * Math.sin(s * Math.PI * 0.62);
                    double r = 1.0 - 0.55 * s;
                    Direction.Axis way = Math.abs(Math.cos(b)) > Math.abs(Math.sin(b)) ? Direction.Axis.X : Direction.Axis.Z;
                    for (double ox = -r; ox <= r; ox += 0.9) {
                        for (double oy = -r; oy <= r; oy += 0.9) {
                            if (ox * ox + oy * oy <= r * r + 0.05) {
                                wood(px + (way == Direction.Axis.X ? 0 : ox), py + oy, pz + (way == Direction.Axis.X ? ox : 0), way);
                            }
                        }
                    }
                    if (s > 0.45 && s < 0.45 + 0.4 / length) {
                        cloud(px, py + 1.4, pz, 3.1, 2.0);
                    }
                }
                cloud(px, py + 1.0, pz, 4.3 - 0.8 * t + 0.6 * random.nextDouble(), 2.6);
            }
            cloud(axis[tall][0], y + tall + 1, axis[tall][1], 5.0, 3.6);
        }

        private void disc(double x, double y, double z, double r) {
            int n = Mth.ceil(r);
            for (int dx = -n; dx <= n; dx++) {
                for (int dz = -n; dz <= n; dz++) {
                    double bx = Mth.floor(x) + dx + 0.5 - x, bz = Mth.floor(z) + dz + 0.5 - z;
                    if (bx * bx + bz * bz <= r * r) {
                        wood(x + dx, y, z + dz, Direction.Axis.Y);
                    }
                }
            }
        }

        private void wood(double x, double y, double z, Direction.Axis axis) {
            pos.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
            if (level.ensureCanWrite(pos)) {
                BlockState old = level.getBlockState(pos);
                if (!old.is(BlockTags.FEATURES_CANNOT_REPLACE) && !(old.is(BlockTags.LOGS) && old.getBlock() == log.getBlock())) {
                    level.setBlock(pos, log.setValue(RotatedPillarBlock.AXIS, axis), 2);
                }
            }
        }

        /** Un nuage de feuilles : aplati dessous, bombe dessus, le bord ronge ; celles d'azur retombent en rideaux. */
        private void cloud(double x, double y, double z, double r, double h) {
            int n = Mth.ceil(r), m = Mth.ceil(h);
            for (int dx = -n; dx <= n; dx++) {
                for (int dz = -n; dz <= n; dz++) {
                    double flat = (dx * dx + dz * dz) / (r * r);
                    if (flat > 1) {
                        continue;
                    }
                    for (int dy = -m / 2; dy <= m; dy++) {
                        double up = dy < 0 ? dy / (h * 0.5) : dy / h;
                        double d = flat + up * up;
                        if (d < 0.72 || d < 1 && random.nextInt(3) > 0) {
                            leaf(x + dx, y + dy, z + dz, dx, dy, dz);
                        }
                    }
                    if (weeping && flat > 0.45 && random.nextInt(3) == 0) {
                        int drop = 2 + random.nextInt(5);
                        for (int k = 1; k <= drop; k++) {
                            leaf(x + dx, y - m / 2 - k, z + dz, dx, k, dz);
                        }
                    }
                }
            }
        }

        private void leaf(double x, double y, double z, int dx, int dy, int dz) {
            pos.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
            if (level.ensureCanWrite(pos)) {
                BlockState old = level.getBlockState(pos);
                if (old.isAir() || old.is(BlockTags.REPLACEABLE_BY_TREES)) {
                    // un geant ne perd pas ses feuilles : trop loin du bois, le jeu les ferait tomber
                    level.setBlock(pos, leaves.setValue(LeavesBlock.PERSISTENT, true)
                            .setValue(LeavesBlock.DISTANCE, Mth.clamp(Math.abs(dx) + Math.abs(dy) + Math.abs(dz), 1, 7)), 2);
                }
            }
        }
    }
}
