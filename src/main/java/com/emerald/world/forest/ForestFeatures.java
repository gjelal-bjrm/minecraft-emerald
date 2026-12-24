package com.emerald.world.forest;

import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Ce qui pousse dans la Foret d'Arcencium (cahier §124), dans l'ordre : le sol, les geants, les arbres, les lianes. */
public final class ForestFeatures {
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, EmeraldWeaponsMod.MODID);

    public static final DeferredHolder<Feature<?>, Feature<NoneFeatureConfiguration>> FLOOR = FEATURES.register("forest_floor", ForestFloorFeature::new);
    public static final DeferredHolder<Feature<?>, Feature<NoneFeatureConfiguration>> GIANT = FEATURES.register("giant_prism_tree", GiantTreeFeature::new);
    public static final DeferredHolder<Feature<?>, Feature<NoneFeatureConfiguration>> TREES = FEATURES.register("forest_trees", ForestTreesFeature::new);
    public static final DeferredHolder<Feature<?>, Feature<NoneFeatureConfiguration>> VINES = FEATURES.register("forest_vines", ForestVinesFeature::new);

    private ForestFeatures() {
    }

    public static void register(IEventBus bus) {
        FEATURES.register(bus);
    }
}
