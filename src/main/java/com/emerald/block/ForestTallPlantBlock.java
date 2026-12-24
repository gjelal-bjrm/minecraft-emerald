package com.emerald.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.DoublePlantBlock;

/** Une plante de deux blocs de la Foret d'Arcencium : hautes herbes, grand lys, orchidee. */
public class ForestTallPlantBlock extends DoublePlantBlock {
    public static final MapCodec<ForestTallPlantBlock> CODEC = simpleCodec(ForestTallPlantBlock::new);

    public ForestTallPlantBlock(Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<? extends DoublePlantBlock> codec() {
        return CODEC;
    }
}
