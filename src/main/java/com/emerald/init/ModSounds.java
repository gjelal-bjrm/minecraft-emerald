package com.emerald.init;

import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Les sons des armes, composes pour le mod (tools/weapon_sounds.py, cahier §120). */
public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, EmeraldWeaponsMod.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> SCEPTER_CAST = weapon("scepter_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCEPTER_HEAVY = weapon("scepter_heavy");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCEPTER_HIT = weapon("scepter_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCEPTER_HEAL = weapon("scepter_heal");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCEPTER_WAVE = weapon("scepter_wave");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWORD_HIT = weapon("sword_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWORD_ELEMENT = weapon("sword_element");
    public static final DeferredHolder<SoundEvent, SoundEvent> SWORD_THUNDER = weapon("sword_thunder");
    public static final DeferredHolder<SoundEvent, SoundEvent> GLAIVE_HIT = weapon("glaive_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> GLAIVE_CULL = weapon("glaive_cull");
    public static final DeferredHolder<SoundEvent, SoundEvent> GLAIVE_DASH = weapon("glaive_dash");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOW_CHARGE = weapon("bow_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOW_RELEASE = weapon("bow_release");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOW_BURST = weapon("bow_burst");

    private ModSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> weapon(String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "weapon." + name);
        return SOUNDS.register("weapon." + name, () -> SoundEvent.createVariableRangeEvent(id));
    }
}
