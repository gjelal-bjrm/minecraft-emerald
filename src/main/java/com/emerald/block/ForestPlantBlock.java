package com.emerald.block;

import com.emerald.particles.ModParticles;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Une plante de la Foret d'Arcencium. Comme GlowingPlantBlock, mais ses motes sont RARES : dans une prairie entiere,
 * deux motes par plante feraient un brouillard. « motes » : une chance sur n la nuit, zero pour jamais.
 */
public class ForestPlantBlock extends BushBlock {
    public static final MapCodec<ForestPlantBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(propertiesCodec(),
            Codec.INT.fieldOf("motes").forGetter(b -> b.motes), Codec.INT.fieldOf("height").forGetter(b -> b.height)).apply(i, ForestPlantBlock::new));

    private final int motes;
    private final int height;
    private final VoxelShape shape;

    public ForestPlantBlock(Properties properties, int motes, int height) {
        super(properties);
        this.motes = motes;
        this.height = height;
        this.shape = Block.box(3, 0, 3, 13, height, 13);
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Vec3 offset = state.getOffset(level, pos);
        return this.shape.move(offset.x, offset.y, offset.z);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (this.motes > 0 && random.nextInt(this.motes) == 0 && (level.isNight() || com.emerald.weather.ClientWeatherHolder.isAurora())) {
            level.addParticle(ModParticles.PRISM_MOTE.get(), pos.getX() + 0.2 + 0.6 * random.nextDouble(), pos.getY() + 0.3 + 0.5 * random.nextDouble(),
                    pos.getZ() + 0.2 + 0.6 * random.nextDouble(), (random.nextDouble() - 0.5) * 0.01, 0.012, (random.nextDouble() - 0.5) * 0.01);
        }
    }
}
