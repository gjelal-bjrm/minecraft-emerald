package com.emerald.block;

import com.emerald.world.ModConfiguredFeatures;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.List;
import java.util.Optional;

/**
 * La Foret d'Arcencium (cahier §124) : trois essences de plus que l'Arbre de Prisme, et son sous-bois.
 * Textures : tools/forest_texture.py. Les herbes brillent sans eclairer -- une foret entiere de sources de
 * lumiere couterait cher, et plus aucun monstre n'y naitrait ; ce sont les fleurs qui eclairent.
 */
public final class ForestBlocks {
    private ForestBlocks() {
    }

    /** Une essence : son tronc, ses feuilles, sa pousse. */
    public record Essence(String name, DeferredBlock<PrismLogBlock> log, DeferredBlock<PrismLeavesBlock> leaves, DeferredBlock<SaplingBlock> sapling) {
    }

    public static final Essence VIOLET = essence("violet", ModConfiguredFeatures.VIOLET_TREE, MapColor.COLOR_PURPLE);
    public static final Essence AMBER = essence("amber", ModConfiguredFeatures.AMBER_TREE, MapColor.COLOR_ORANGE);
    public static final Essence AZURE = essence("azure", ModConfiguredFeatures.AZURE_TREE, MapColor.COLOR_LIGHT_BLUE);
    public static final List<Essence> ESSENCES = List.of(VIOLET, AMBER, AZURE);

    // --- herbes
    public static final DeferredBlock<ForestPlantBlock> PRISM_GRASS = ModBlocks.village("prism_grass", () -> new ForestPlantBlock(plant(Blocks.SHORT_GRASS, 0), 0, 13));
    public static final DeferredBlock<ForestPlantBlock> PRISM_FERN = ModBlocks.village("prism_fern", () -> new ForestPlantBlock(plant(Blocks.FERN, 0), 0, 13));
    public static final DeferredBlock<ForestTallPlantBlock> TALL_PRISM_GRASS = ModBlocks.village("tall_prism_grass", () -> new ForestTallPlantBlock(plant(Blocks.TALL_GRASS, 0)));

    // --- petites fleurs
    public static final DeferredBlock<ForestPlantBlock> DAWN_BELL = flower("dawn_bell", 7);
    public static final DeferredBlock<ForestPlantBlock> EMBER_TULIP = flower("ember_tulip", 7);
    public static final DeferredBlock<ForestPlantBlock> MOON_DAISY = flower("moon_daisy", 6);
    public static final DeferredBlock<ForestPlantBlock> VIOLET_SPIRE = flower("violet_spire", 6);
    public static final List<DeferredBlock<ForestPlantBlock>> FLOWERS = List.of(DAWN_BELL, EMBER_TULIP, MOON_DAISY, VIOLET_SPIRE);
    public static final DeferredBlock<PinkPetalsBlock> PRISM_PETALS = ModBlocks.village("prism_petals",
            () -> new PinkPetalsBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.PINK_PETALS).lightLevel(s -> 3).emissiveRendering((s, l, p) -> true)));

    // --- grandes fleurs
    public static final DeferredBlock<ForestTallPlantBlock> SUN_LILY = ModBlocks.village("sun_lily", () -> new ForestTallPlantBlock(plant(Blocks.SUNFLOWER, 11)));
    public static final DeferredBlock<ForestTallPlantBlock> AZURE_ORCHID = ModBlocks.village("azure_orchid", () -> new ForestTallPlantBlock(plant(Blocks.LILAC, 9)));
    public static final List<DeferredBlock<ForestTallPlantBlock>> TALL_FLOWERS = List.of(SUN_LILY, AZURE_ORCHID);

    // --- l'ombre : champignons, cristaux, lianes
    public static final DeferredBlock<ForestPlantBlock> GLOWCAP = ModBlocks.village("glowcap", () -> new ForestPlantBlock(plant(Blocks.BROWN_MUSHROOM, 9), 8, 9));
    public static final DeferredBlock<CrystalSproutBlock> CRYSTAL_SPROUT = ModBlocks.village("crystal_sprout",
            () -> new CrystalSproutBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.AMETHYST_CLUSTER).strength(0.6F).lightLevel(s -> 8)
                    .emissiveRendering((s, l, p) -> true)));
    public static final DeferredBlock<LightVineBlock> LIGHT_VINE = ModBlocks.village("light_vine",
            () -> new LightVineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().instabreak().sound(SoundType.CAVE_VINES)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
                    .lightLevel(s -> s.getValue(LightVineBlock.TIP) ? 9 : 0).emissiveRendering((s, l, p) -> true)));

    /** Tout ce qui se dessine en croix, avec sa couche lumineuse. */
    public static final List<DeferredBlock<ForestPlantBlock>> CROSSES = List.of(PRISM_FERN, DAWN_BELL, EMBER_TULIP, MOON_DAISY, VIOLET_SPIRE, GLOWCAP);
    public static final List<DeferredBlock<ForestTallPlantBlock>> TALLS = List.of(TALL_PRISM_GRASS, SUN_LILY, AZURE_ORCHID);

    /** Charge la classe, avant que les registres ne se ferment (ModBlocks.register). */
    static void init() {
    }

    private static BlockBehaviour.Properties plant(Block like, int light) {
        return BlockBehaviour.Properties.ofFullCopy(like).lightLevel(s -> light).emissiveRendering((state, level, pos) -> true);
    }

    private static DeferredBlock<ForestPlantBlock> flower(String name, int light) {
        return ModBlocks.village(name, () -> new ForestPlantBlock(plant(Blocks.POPPY, light), 7, 13));
    }

    private static Essence essence(String name, ResourceKey<ConfiguredFeature<?, ?>> tree, MapColor colour) {
        DeferredBlock<PrismLogBlock> log = ModBlocks.village(name + "_prism_log",
                () -> new PrismLogBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG).mapColor(colour).lightLevel(s -> 5)));
        DeferredBlock<PrismLeavesBlock> leaves = ModBlocks.village(name + "_prism_leaves",
                () -> new PrismLeavesBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES).mapColor(colour).lightLevel(s -> 3)));
        DeferredBlock<SaplingBlock> sapling = ModBlocks.village(name + "_prism_sapling",
                () -> new SaplingBlock(new TreeGrower("prism_" + name, Optional.empty(), Optional.of(tree), Optional.empty()),
                        BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SAPLING).lightLevel(s -> 3).emissiveRendering((state, level, pos) -> true)));
        return new Essence(name, log, leaves, sapling);
    }
}
