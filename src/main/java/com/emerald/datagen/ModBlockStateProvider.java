package com.emerald.datagen;

import com.emerald.block.ForestBlocks;
import com.emerald.block.LightVineBlock;
import com.emerald.block.ModBlocks;
import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.core.Direction;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.List;
import java.util.Set;

/**
 * Blockstates + modeles de blocs + modeles d'items des blocs du village.
 * Les deux blocs historiques (arcencium_block / arcencium_ore) gardent
 * leurs JSON ecrits a la main : on ne les regenere pas.
 */
public class ModBlockStateProvider extends BlockStateProvider {

    public ModBlockStateProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, EmeraldWeaponsMod.MODID, existingFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        // --- pierre : familles completes
        family(ModBlocks.GANGUE_STONE, ModBlocks.GANGUE_STONE_STAIRS, ModBlocks.GANGUE_STONE_SLAB, ModBlocks.GANGUE_STONE_WALL);
        family(ModBlocks.GANGUE_BRICKS, ModBlocks.GANGUE_BRICK_STAIRS, ModBlocks.GANGUE_BRICK_SLAB, ModBlocks.GANGUE_BRICK_WALL);
        // tools/world_textures.py : plusieurs images par bloc, tirees au hasard
        varied(ModBlocks.POLISHED_GANGUE, 1, 1, 1, 1);
        shapes(ModBlocks.POLISHED_GANGUE, ModBlocks.POLISHED_GANGUE_STAIRS, ModBlocks.POLISHED_GANGUE_SLAB, null);
        varied(ModBlocks.VEINED_STONE, 1, 1, 1, 1);
        shapes(ModBlocks.VEINED_STONE, ModBlocks.VEINED_STONE_STAIRS, ModBlocks.VEINED_STONE_SLAB, ModBlocks.VEINED_STONE_WALL);
        varied(ModBlocks.ARCENCIUM_BRICKS, 1, 1, 1, 1, 1, 1, 1, 1);       // tools/bricks_texture.py
        shapes(ModBlocks.ARCENCIUM_BRICKS, ModBlocks.ARCENCIUM_BRICK_STAIRS, ModBlocks.ARCENCIUM_BRICK_SLAB, ModBlocks.ARCENCIUM_BRICK_WALL);
        varied(ModBlocks.CORRUPTED_BRICKS, 1, 1, 1, 1, 1, 1, 1, 1);
        shapes(ModBlocks.CORRUPTED_BRICKS, ModBlocks.CORRUPTED_BRICK_STAIRS, ModBlocks.CORRUPTED_BRICK_SLAB, ModBlocks.CORRUPTED_BRICK_WALL);
        varied(ModBlocks.CHISELED_ARCENCIUM, 1, 1, 1, 1);       // tools/chiseled_texture.py

        // --- bois
        // huit variantes tirees au hasard par position, contre la repetition ; toutes se
        // raccordent (tools/planks_texture.py). Les poids rarefient celles qui ont un noeud.
        varied(ModBlocks.CRYSTAL_PLANKS, 3, 1, 3, 1, 3, 1, 3, 3);
        shapes(ModBlocks.CRYSTAL_PLANKS, ModBlocks.CRYSTAL_STAIRS, ModBlocks.CRYSTAL_SLAB, null);
        fence(ModBlocks.CRYSTAL_FENCE, ModBlocks.CRYSTAL_PLANKS);

        // --- verre : translucide
        ResourceLocation glass = blockTexture(ModBlocks.PRISMATIC_GLASS.get());
        simpleBlockWithItem(ModBlocks.PRISMATIC_GLASS.get(),
                models().cubeAll("prismatic_glass", glass).renderType("translucent"));
        paneBlockWithRenderType(ModBlocks.PRISMATIC_GLASS_PANE.get(), glass,
                modLoc("block/prismatic_glass_pane_top"), "translucent");
        itemModels().withExistingParent("prismatic_glass_pane", mcLoc("item/generated"))
                .texture("layer0", glass);

        // --- lanterne : posee / suspendue
        // tools/lantern_model.py ecrit les modeles, l'image et l'objet (cahier §121)
        ModelFile lantern = models().getExistingFile(modLoc("block/arcencium_lantern"));
        ModelFile hanging = models().getExistingFile(modLoc("block/arcencium_lantern_hanging"));
        getVariantBuilder(ModBlocks.ARCENCIUM_LANTERN.get()).forAllStatesExcept(state ->
                        ConfiguredModel.builder()
                                .modelFile(state.getValue(LanternBlock.HANGING) ? hanging : lantern)
                                .build(),
                LanternBlock.WATERLOGGED);
        // --- vegetal
        // tools/plants_texture.py : chaque plante a une couche « _glow » animee, rendue emissive
        turned(ModBlocks.PRISMATIC_GRASS_BLOCK, grass(""), grass("_1"), grass("_2"));
        cross(ModBlocks.PRISM_BLOOM);
        cross(ModBlocks.PRISM_TUFT);
        cross(ModBlocks.PRISM_SAPLING);
        variedLog(ModBlocks.PRISM_LOG, 6);       // tools/log_texture.py
        turned(ModBlocks.PRISM_LEAVES, leaves("prism_leaves", ""), leaves("prism_leaves", "_1"), leaves("prism_leaves", "_2"));

        // --- la Foret d'Arcencium : tools/forest_texture.py
        for (ForestBlocks.Essence essence : ForestBlocks.ESSENCES) {
            variedLog(essence.log(), 3);
            String foliage = essence.leaves().getId().getPath();
            ModelFile[] models = {leaves(foliage, ""), leaves(foliage, "_1"), leaves(foliage, "_2")};
            turned(essence.leaves(), models);
            cross(essence.sapling());
        }
        ForestBlocks.CROSSES.forEach(this::cross);
        ForestBlocks.TALLS.forEach(this::tall);
        getVariantBuilder(ForestBlocks.PRISM_GRASS.get()).partialState().setModels(
                new ConfiguredModel(crossModel("prism_grass", modLoc("block/prism_grass"), modLoc("block/prism_grass_glow"))),
                new ConfiguredModel(crossModel("prism_grass_1", modLoc("block/prism_grass_1"), modLoc("block/prism_grass_glow_1"))),
                new ConfiguredModel(crossModel("prism_grass_2", modLoc("block/prism_grass_2"), modLoc("block/prism_grass_glow_2"))));
        flat("prism_grass", modLoc("block/prism_grass"), modLoc("block/prism_grass_glow"));
        getVariantBuilder(ForestBlocks.LIGHT_VINE.get()).forAllStates(state -> {
            String name = state.getValue(LightVineBlock.TIP) ? "light_vine_tip" : "light_vine";
            return ConfiguredModel.builder().modelFile(crossModel(name, modLoc("block/" + name), modLoc("block/" + name + "_glow"))).build();
        });
        flat("light_vine", modLoc("block/light_vine_tip"), modLoc("block/light_vine_tip_glow"));
        petals();
        crystals();

        // --- textile
        for (DeferredBlock<Block> wool : List.of(ModBlocks.VERDIGRIS_WOOL, ModBlocks.OCHRE_WOOL,
                ModBlocks.OLD_ROSE_WOOL, ModBlocks.SLATE_BLUE_WOOL, ModBlocks.ECRU_WOOL)) {
            cube(wool);
        }
        for (DeferredBlock<? extends Block> carpet : List.of(ModBlocks.VERDIGRIS_CARPET, ModBlocks.OCHRE_CARPET,
                ModBlocks.OLD_ROSE_CARPET, ModBlocks.SLATE_BLUE_CARPET, ModBlocks.ECRU_CARPET)) {
            String name = carpet.getId().getPath();
            simpleBlockWithItem(carpet.get(), models().carpet(name, modLoc("block/" + name)));
        }
    }

    // ------------------------------------------------------------ helpers

    private ModelFile unchecked(String blockModelName) {
        return new ModelFile.UncheckedModelFile(modLoc("block/" + blockModelName));
    }

    private void cube(DeferredBlock<? extends Block> block) {
        simpleBlockWithItem(block.get(), cubeAll(block.get()));
    }

    /** Un cube a plusieurs textures : nom, nom_1, nom_2... chacune avec son poids au tirage. */
    private void varied(DeferredBlock<? extends Block> block, int... weights) {
        String name = block.getId().getPath();
        ConfiguredModel[] variants = new ConfiguredModel[weights.length];
        for (int i = 0; i < weights.length; i++) {
            String variant = i == 0 ? name : name + "_" + i;
            variants[i] = new ConfiguredModel(models().cubeAll(variant, modLoc("block/" + variant)),
                    0, 0, false, weights[i]);
        }
        getVariantBuilder(block.get()).partialState().setModels(variants);
        simpleBlockItem(block.get(), variants[0].model);
    }

    /** Une buche a plusieurs textures (nom_1 et nom_top_1...), tirees au hasard, dans les trois axes. */
    private void variedLog(DeferredBlock<? extends RotatedPillarBlock> block, int count) {
        String name = block.getId().getPath();
        ConfiguredModel[] y = new ConfiguredModel[count];
        ConfiguredModel[] z = new ConfiguredModel[count];
        ConfiguredModel[] x = new ConfiguredModel[count];
        for (int i = 0; i < count; i++) {
            String suffix = i == 0 ? "" : "_" + i;
            ResourceLocation side = modLoc("block/" + name + suffix);
            ResourceLocation end = modLoc("block/" + name + "_top" + suffix);
            ModelFile upright = models().cubeColumn(name + suffix, side, end);
            ModelFile lying = models().cubeColumnHorizontal(name + "_horizontal" + suffix, side, end);
            y[i] = new ConfiguredModel(upright);
            z[i] = new ConfiguredModel(lying, 90, 0, false);
            x[i] = new ConfiguredModel(lying, 90, 90, false);
        }
        getVariantBuilder(block.get())
                .partialState().with(RotatedPillarBlock.AXIS, Direction.Axis.Y).setModels(y)
                .partialState().with(RotatedPillarBlock.AXIS, Direction.Axis.Z).setModels(z)
                .partialState().with(RotatedPillarBlock.AXIS, Direction.Axis.X).setModels(x);
        simpleBlockItem(block.get(), y[0].model);
    }

    /** Cube + escaliers + dalle + (mur optionnel), tous sur la texture du cube. */
    private void family(DeferredBlock<Block> base, DeferredBlock<StairBlock> stairs,
                        DeferredBlock<SlabBlock> slab, DeferredBlock<WallBlock> wall) {
        cube(base);
        shapes(base, stairs, slab, wall);
    }

    /** Les formes d'une famille, sans son cube. */
    private void shapes(DeferredBlock<Block> base, DeferredBlock<StairBlock> stairs,
                        DeferredBlock<SlabBlock> slab, DeferredBlock<WallBlock> wall) {
        ResourceLocation tex = blockTexture(base.get());
        if (stairs != null) {
            stairsBlock(stairs.get(), tex);
            simpleBlockItem(stairs.get(), unchecked(stairs.getId().getPath()));
        }
        if (slab != null) {
            slabBlock(slab.get(), modLoc("block/" + base.getId().getPath()), tex);
            simpleBlockItem(slab.get(), unchecked(slab.getId().getPath()));
        }
        if (wall != null) {
            wallBlock(wall.get(), tex);
            itemModels().wallInventory(wall.getId().getPath(), tex);
        }
    }

    private void fence(DeferredBlock<FenceBlock> fence, DeferredBlock<Block> base) {
        ResourceLocation tex = blockTexture(base.get());
        fenceBlock(fence.get(), tex);
        itemModels().fenceInventory(fence.getId().getPath(), tex);
    }

    /** Un cube dont chaque modele peut etre tourne d'un quart de tour : le hasard casse la repetition. */
    private void turned(DeferredBlock<? extends Block> block, ModelFile... variants) {
        ConfiguredModel[] all = new ConfiguredModel[variants.length * 4];
        for (int i = 0; i < all.length; i++) {
            all[i] = new ConfiguredModel(variants[i / 4], 0, 90 * (i % 4), false);
        }
        getVariantBuilder(block.get()).partialState().setModels(all);
        simpleBlockItem(block.get(), variants[0]);
    }

    /**
     * L'herbe : la terre du jeu, la frange verte par-dessus, puis la couche lumineuse. Emissive :
     * dessinee a pleine lumiere, elle se voit dans le noir sans eclairer autour d'elle (un bloc
     * d'herbe qui eclaire empecherait les monstres d'apparaitre dans tout le village).
     */
    private ModelFile grass(String suffix) {
        String name = "prismatic_grass_block";
        return models().withExistingParent(name + suffix, mcLoc("block/block")).renderType("cutout_mipped")
                .texture("particle", mcLoc("block/dirt"))
                .texture("dirt", mcLoc("block/dirt"))
                .texture("top", modLoc("block/" + name + "_top" + suffix))
                .texture("side", modLoc("block/" + name + "_side" + suffix))
                .texture("top_glow", modLoc("block/" + name + "_top_glow" + suffix))
                .texture("side_glow", modLoc("block/" + name + "_side_glow" + suffix))
                .element().from(0, 0, 0).to(16, 16, 16)
                .allFaces((side, face) -> face.texture(side == Direction.UP ? "#top" : "#dirt")
                        .uvs(0, 0, 16, 16).cullface(side)).end()
                .element().from(0, 0, 0).to(16, 16, 16)
                .allFacesExcept((side, face) -> face.texture("#side").uvs(0, 0, 16, 16).cullface(side),
                        Set.of(Direction.UP, Direction.DOWN)).end()
                .element().from(0, 0, 0).to(16, 16, 16).shade(false)
                .allFacesExcept((side, face) -> face.texture(side == Direction.UP ? "#top_glow" : "#side_glow")
                        .uvs(0, 0, 16, 16).cullface(side), Set.of(Direction.DOWN))
                .ao(false).emissivity(15, 15).end();
    }

    private ModelFile leaves(String name, String suffix) {
        return models().withExistingParent(name + suffix, mcLoc("block/block")).renderType("cutout_mipped")
                .texture("particle", modLoc("block/" + name + suffix))
                .texture("all", modLoc("block/" + name + suffix))
                .texture("glow", modLoc("block/" + name + "_glow" + suffix))
                .element().from(0, 0, 0).to(16, 16, 16)
                .allFaces((side, face) -> face.texture("#all").uvs(0, 0, 16, 16).cullface(side)).end()
                .element().from(0, 0, 0).to(16, 16, 16).shade(false)
                .allFaces((side, face) -> face.texture("#glow").uvs(0, 0, 16, 16).cullface(side))
                .ao(false).emissivity(15, 15).end();
    }

    /** Plante en croix (cutout) et sa couche lumineuse ; l'item reprend les deux textures. */
    private void cross(DeferredBlock<? extends Block> block) {
        String name = block.getId().getPath();
        ResourceLocation tex = blockTexture(block.get());
        ResourceLocation glow = modLoc("block/" + name + "_glow");
        simpleBlock(block.get(), crossModel(name, tex, glow));
        flat(name, tex, glow);
    }

    private void flat(String name, ResourceLocation tex, ResourceLocation glow) {
        itemModels().withExistingParent(name, mcLoc("item/generated")).texture("layer0", tex).texture("layer1", glow);
    }

    /** Une plante de deux blocs : une croix par moitie. */
    private void tall(DeferredBlock<? extends Block> block) {
        String name = block.getId().getPath();
        getVariantBuilder(block.get()).forAllStates(state -> {
            String part = state.getValue(net.minecraft.world.level.block.DoublePlantBlock.HALF)
                    == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER ? "_top" : "_bottom";
            return ConfiguredModel.builder().modelFile(crossModel(name + part, modLoc("block/" + name + part), modLoc("block/" + name + "_glow" + part))).build();
        });
        flat(name, modLoc("block/" + name + "_top"), modLoc("block/" + name + "_glow_top"));
    }

    /** Les petales : un quart de bloc par fleur, comme ceux du jeu, mais a plat et lumineux. */
    private void petals() {
        var builder = getMultipartBuilder(ForestBlocks.PRISM_PETALS.get());
        for (int k = 1; k <= 4; k++) {
            int u = (k == 2 || k == 3) ? 8 : 0;
            int v = k >= 3 ? 8 : 0;
            BlockModelBuilder model = models().withExistingParent("prism_petals_" + k, mcLoc("block/block")).renderType("cutout")
                    .texture("particle", modLoc("block/prism_petals")).texture("flower", modLoc("block/prism_petals_glow")).ao(false);
            float high = 0.5F + 0.6F * (k % 3);
            model.element().from(u, high, v).to(u + 8, high, v + 8).shade(false)
                    .face(Direction.UP).uvs(u, v, u + 8, v + 8).texture("#flower").end()
                    .face(Direction.DOWN).uvs(u, v, u + 8, v + 8).texture("#flower").end().ao(false).emissivity(15, 15);
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                Integer[] amounts = java.util.stream.IntStream.rangeClosed(k, 4).boxed().toArray(Integer[]::new);
                builder.part().modelFile(model).rotationY((int) facing.toYRot()).addModel()
                        .condition(net.minecraft.world.level.block.PinkPetalsBlock.FACING, facing)
                        .condition(net.minecraft.world.level.block.PinkPetalsBlock.AMOUNT, amounts).end();
            }
        }
        flat("prism_petals", modLoc("block/prism_petals"), modLoc("block/prism_petals_glow"));
    }

    /** Une pousse de cristal : cinq prismes dresses, penches, de tailles differentes. */
    private void crystals() {
        BlockModelBuilder model = models().withExistingParent("crystal_sprout", mcLoc("block/block")).renderType("cutout")
                .texture("particle", modLoc("block/crystal_sprout")).texture("all", modLoc("block/crystal_sprout_glow")).ao(false);
        float[][] shards = {{6.5F, 6.5F, 3, 12, 0, 0}, {3, 7, 2.5F, 8, 22.5F, 0}, {10.5F, 5, 2.5F, 9, -22.5F, 0}, {8, 10.5F, 2, 7, 22.5F, 1}, {5.5F, 3, 2, 6, -22.5F, 1}};
        for (float[] c : shards) {
            var e = model.element().from(c[0], -0.5F, c[1]).to(c[0] + c[2], c[3], c[1] + c[2]).shade(true);
            if (c[4] != 0) {
                e.rotation().origin(c[0] + c[2] / 2, 0, c[1] + c[2] / 2).axis(c[5] == 0 ? Direction.Axis.Z : Direction.Axis.X).angle(c[4]).end();
            }
            e.allFaces((side, face) -> {
                float u = c[0] % 8;
                if (side.getAxis() == Direction.Axis.Y) {
                    face.texture("#all").uvs(u, 0, u + c[2], c[2]);
                } else {
                    face.texture("#all").uvs(u, 16 - c[3], u + c[2], 16);
                }
            }).ao(false).emissivity(11, 11);
        }
        ConfiguredModel[] turns = new ConfiguredModel[4];
        for (int i = 0; i < 4; i++) {
            turns[i] = new ConfiguredModel(model, 0, 90 * i, false);
        }
        getVariantBuilder(ForestBlocks.CRYSTAL_SPROUT.get()).partialState().setModels(turns);
        simpleBlockItem(ForestBlocks.CRYSTAL_SPROUT.get(), model);
    }

    private BlockModelBuilder crossModel(String name, ResourceLocation tex, ResourceLocation glow) {
        BlockModelBuilder model = models().withExistingParent(name, mcLoc("block/block"))
                .renderType("cutout").texture("particle", tex).texture("cross", tex).texture("glow", glow);
        for (String layer : List.of("#cross", "#glow")) {
            for (boolean alongX : new boolean[]{true, false}) {
                var element = model.element()
                        .from(alongX ? 0.8F : 8, 0, alongX ? 8 : 0.8F).to(alongX ? 15.2F : 8, 16, alongX ? 8 : 15.2F)
                        .rotation().origin(8, 8, 8).axis(Direction.Axis.Y).angle(45).rescale(true).end()
                        .shade(false)
                        .face(alongX ? Direction.NORTH : Direction.WEST).uvs(0, 0, 16, 16).texture(layer).end()
                        .face(alongX ? Direction.SOUTH : Direction.EAST).uvs(0, 0, 16, 16).texture(layer).end().ao(false);
                // l'occlusion s'eteint par element : eteinte pour tout le modele, la lueur ne se voyait pas
                if (layer.equals("#glow")) {
                    element.emissivity(15, 15);
                }
            }
        }
        return model;
    }
}
