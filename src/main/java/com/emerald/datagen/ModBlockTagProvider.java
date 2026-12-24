package com.emerald.datagen;

import com.emerald.block.ForestBlocks;
import com.emerald.block.ModBlocks;
import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.registries.DeferredBlock;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public class ModBlockTagProvider extends BlockTagsProvider {
    public ModBlockTagProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider, @Nullable ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, EmeraldWeaponsMod.MODID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        // LE MINERAI EST UN BLOC A PIOCHE DE DIAMANT, et le generateur doit le
        // dire comme le fichier livre. Il ecrivait NEEDS_IRON_TOOL depuis que
        // l'Arcencium est descendu sous le diamant : la correction n'avait ete
        // faite qu'a la main sur le JSON, si bien qu'une regeneration l'aurait
        // silencieusement rouvert a la pioche de fer -- et avec elle toute la
        // mecanique des Eclats, qui n'existe que pour la pioche du cran d'en
        // dessous.
        tag(BlockTags.NEEDS_DIAMOND_TOOL).add(ModBlocks.ARCENCIUM_ORE.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(ModBlocks.ARCENCIUM_ORE.get(),
                ModBlocks.ARCENCIUM_BLOCK.get(), ModBlocks.ARCENCIUM_CHEST.get());

        // Outils : bois a la hache, terre a la pelle, feuilles a la houe, le reste a la pioche
        Set<Block> axe = Set.of(ModBlocks.CRYSTAL_PLANKS.get(), ModBlocks.CRYSTAL_STAIRS.get(),
                ModBlocks.CRYSTAL_SLAB.get(), ModBlocks.CRYSTAL_FENCE.get(), ModBlocks.PRISM_LOG.get());
        Set<Block> none = Set.of(ModBlocks.PRISM_BLOOM.get(), ModBlocks.PRISM_TUFT.get(), ModBlocks.PRISM_SAPLING.get(),
                ModBlocks.VERDIGRIS_WOOL.get(), ModBlocks.OCHRE_WOOL.get(), ModBlocks.OLD_ROSE_WOOL.get(),
                ModBlocks.SLATE_BLUE_WOOL.get(), ModBlocks.ECRU_WOOL.get(),
                ModBlocks.VERDIGRIS_CARPET.get(), ModBlocks.OCHRE_CARPET.get(), ModBlocks.OLD_ROSE_CARPET.get(),
                ModBlocks.SLATE_BLUE_CARPET.get(), ModBlocks.ECRU_CARPET.get());
        tag(BlockTags.MINEABLE_WITH_AXE).add(ModBlocks.SOCKET_BENCH.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(ModBlocks.ARCENCIUM_FORGE.get());
        // LA PIOCHE DE FER SUFFIT POUR L'ARCENCIUM.
        //
        // Le diamant en prealable rendait la mine inutilisable : on tombe sur
        // un filon a la dixieme minute sans pouvoir le casser, et il faut
        // remonter chercher autre chose. La rarete du minerai suffit a le
        // rendre precieux ; sa pioche n'a pas a s'y ajouter.
        tag(BlockTags.NEEDS_IRON_TOOL).add(ModBlocks.ARCENCIUM_FORGE.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(ModBlocks.SPECIALIZATION_ALTAR.get());
        tag(BlockTags.NEEDS_IRON_TOOL).add(ModBlocks.SPECIALIZATION_ALTAR.get());
        tag(BlockTags.MINEABLE_WITH_SHOVEL).add(ModBlocks.PRISMATIC_GRASS_BLOCK.get());
        tag(BlockTags.MINEABLE_WITH_HOE).add(ModBlocks.PRISM_LEAVES.get());
        for (DeferredBlock<? extends Block> holder : ModBlocks.VILLAGE_BLOCKS) {
            Block b = holder.get();
            if (forest(b)) {
                continue;
            }
            if (axe.contains(b)) {
                tag(BlockTags.MINEABLE_WITH_AXE).add(b);
            } else if (!none.contains(b) && b != ModBlocks.PRISMATIC_GRASS_BLOCK.get()
                    && b != ModBlocks.PRISM_LEAVES.get()) {
                tag(BlockTags.MINEABLE_WITH_PICKAXE).add(b);
            }
            // Familles vanilla : comportement (escaliers, dalles, murs qui se connectent...)
            if (b instanceof StairBlock) tag(BlockTags.STAIRS).add(b);
            if (b instanceof SlabBlock) tag(BlockTags.SLABS).add(b);
            if (b instanceof WallBlock) tag(BlockTags.WALLS).add(b);
            if (b instanceof FenceBlock) {
                tag(BlockTags.FENCES).add(b);
                tag(BlockTags.WOODEN_FENCES).add(b);
            }
            if (b instanceof CarpetBlock) tag(BlockTags.WOOL_CARPETS).add(b);
        }
        tag(BlockTags.WOODEN_STAIRS).add(ModBlocks.CRYSTAL_STAIRS.get());
        tag(BlockTags.WOODEN_SLABS).add(ModBlocks.CRYSTAL_SLAB.get());
        tag(BlockTags.PLANKS).add(ModBlocks.CRYSTAL_PLANKS.get());
        tag(BlockTags.LOGS_THAT_BURN).add(ModBlocks.PRISM_LOG.get());
        tag(BlockTags.LEAVES).add(ModBlocks.PRISM_LEAVES.get());
        tag(BlockTags.SAPLINGS).add(ModBlocks.PRISM_SAPLING.get());
        tag(BlockTags.WOOL).add(ModBlocks.VERDIGRIS_WOOL.get(), ModBlocks.OCHRE_WOOL.get(),
                ModBlocks.OLD_ROSE_WOOL.get(), ModBlocks.SLATE_BLUE_WOOL.get(), ModBlocks.ECRU_WOOL.get());
        // Les plantes poussent dessus, l'arbre s'y enracine
        tag(BlockTags.DIRT).add(ModBlocks.PRISMATIC_GRASS_BLOCK.get());
        tag(BlockTags.SMALL_FLOWERS).add(ModBlocks.PRISM_BLOOM.get());
        tag(BlockTags.FLOWERS).add(ModBlocks.PRISM_BLOOM.get());
        tag(BlockTags.REPLACEABLE_BY_TREES).add(ModBlocks.PRISM_TUFT.get(), ModBlocks.PRISM_BLOOM.get());
        tag(BlockTags.SWORD_EFFICIENT).add(ModBlocks.PRISM_TUFT.get(), ModBlocks.PRISM_BLOOM.get(),
                ModBlocks.PRISM_LEAVES.get(), ModBlocks.PRISM_SAPLING.get());
        for (ForestBlocks.Essence essence : ForestBlocks.ESSENCES) {
            tag(BlockTags.MINEABLE_WITH_AXE).add(essence.log().get());
            tag(BlockTags.LOGS_THAT_BURN).add(essence.log().get());
            tag(BlockTags.LEAVES).add(essence.leaves().get());
            tag(BlockTags.MINEABLE_WITH_HOE).add(essence.leaves().get());
            tag(BlockTags.SAPLINGS).add(essence.sapling().get());
            tag(BlockTags.SWORD_EFFICIENT).add(essence.leaves().get(), essence.sapling().get());
        }
        ForestBlocks.FLOWERS.forEach(b -> {
            tag(BlockTags.SMALL_FLOWERS).add(b.get());
            tag(BlockTags.FLOWERS).add(b.get());
        });
        ForestBlocks.TALL_FLOWERS.forEach(b -> {
            tag(BlockTags.TALL_FLOWERS).add(b.get());
            tag(BlockTags.FLOWERS).add(b.get());
        });
        tag(BlockTags.FLOWERS).add(ForestBlocks.PRISM_PETALS.get());
        tag(BlockTags.INSIDE_STEP_SOUND_BLOCKS).add(ForestBlocks.PRISM_PETALS.get());
        tag(BlockTags.CLIMBABLE).add(ForestBlocks.LIGHT_VINE.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(ForestBlocks.CRYSTAL_SPROUT.get());
        ForestBlocks.CROSSES.forEach(b -> tag(BlockTags.REPLACEABLE_BY_TREES).add(b.get()));
        ForestBlocks.TALLS.forEach(b -> tag(BlockTags.REPLACEABLE_BY_TREES).add(b.get()));
        tag(BlockTags.REPLACEABLE_BY_TREES).add(ForestBlocks.PRISM_GRASS.get(), ForestBlocks.PRISM_PETALS.get(), ForestBlocks.LIGHT_VINE.get(), ForestBlocks.CRYSTAL_SPROUT.get());
        tag(BlockTags.IMPERMEABLE).add(ModBlocks.PRISMATIC_GLASS.get());
    }

    /** Les blocs de la foret ont leurs propres etiquettes, plus bas : ni pioche ni hache par defaut. */
    private static boolean forest(Block b) {
        return ForestBlocks.ESSENCES.stream().anyMatch(e -> b == e.log().get() || b == e.leaves().get() || b == e.sapling().get())
                || b instanceof com.emerald.block.ForestPlantBlock || b instanceof com.emerald.block.ForestTallPlantBlock
                || b == ForestBlocks.PRISM_PETALS.get() || b == ForestBlocks.LIGHT_VINE.get() || b == ForestBlocks.CRYSTAL_SPROUT.get();
    }
}
