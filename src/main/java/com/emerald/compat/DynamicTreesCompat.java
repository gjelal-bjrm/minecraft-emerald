package com.emerald.compat;

import com.emerald.main.EmeraldWeaponsMod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;

/**
 * Nos arbres dans Dynamic Trees (cahier §124). Le mod lit seul le dossier « trees » de notre jar ; il ne lui manque que le
 * registre ou deposer les branches, les feuilles et les graines. Appele par son nom : sans le mod, rien ne se charge.
 */
public final class DynamicTreesCompat {
    private DynamicTreesCompat() {
    }

    public static void register(IEventBus bus) {
        if (!ModList.get().isLoaded("dynamictrees")) {
            return;
        }
        try {
            Class.forName("com.dtteam.dynamictrees.registry.NeoForgeRegistryHandler").getMethod("setup", String.class, IEventBus.class)
                    .invoke(null, EmeraldWeaponsMod.MODID, bus);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Dynamic Trees a change : nos arbres ne peuvent plus s'y inscrire", e);
        }
    }
}
