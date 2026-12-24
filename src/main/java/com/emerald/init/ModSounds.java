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

    /** Le Morph Gun (tools/gun_sounds.py, cahier §125) : une detonation par arme, l'impact, l'explosion, le compte a rebours. */
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_SCATTER = sound("gun.scatter");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_BLASTER = sound("gun.blaster");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_VULCAN = sound("gun.vulcan");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_WAVE_CHARGE = sound("gun.wave_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_WAVE = sound("gun.wave");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_PLASMITE = sound("gun.plasmite");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_REFLEXOR = sound("gun.reflexor");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_GYRO = sound("gun.gyro");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_ARC = sound("gun.arc");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_NEEDLE = sound("gun.needle");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_PEACE_CHARGE = sound("gun.peace_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_PEACE = sound("gun.peace");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_INVERTER = sound("gun.inverter");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_NOVA = sound("gun.nova");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_HIT = sound("gun.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_BLAST = sound("gun.blast");
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_TICK = sound("gun.tick");

    /** La conduite a Haven (tools/ride_sounds.py, cahier §125) : trois boucles, et des bruits brefs. */
    public static final DeferredHolder<SoundEvent, SoundEvent> RIDE_ENGINE = sound("ride.engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> RIDE_WIND = sound("ride.wind");
    public static final DeferredHolder<SoundEvent, SoundEvent> RIDE_TURBO = sound("ride.turbo");
    public static final DeferredHolder<SoundEvent, SoundEvent> RIDE_BOARD = sound("ride.board");
    public static final DeferredHolder<SoundEvent, SoundEvent> RIDE_GRIND = sound("ride.grind");
    public static final DeferredHolder<SoundEvent, SoundEvent> RIDE_TRICK = sound("ride.trick");
    public static final DeferredHolder<SoundEvent, SoundEvent> IRIS = sound("ride.iris");

    private ModSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> weapon(String name) {
        return sound("weapon." + name);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, name);
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }
}
