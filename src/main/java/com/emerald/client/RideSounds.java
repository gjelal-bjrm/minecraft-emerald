package com.emerald.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;

/**
 * Le bruit des montures de Haven (cahier §125) : un moteur, un vent, un rail sont des BOUCLES qui suivent leur monture et
 * changent de hauteur et de force avec elle. Chaque tique, la monture redit ce qu'elle doit faire entendre ({@link #hold}) ;
 * une boucle a qui l'on ne dit plus rien s'eteint d'elle-meme en un tiers de seconde.
 */
public final class RideSounds {
    private static final Map<Long, Loop> PLAYING = new HashMap<>();
    /** Au-dela, un moteur ne s'entend pas : on ne le lance meme pas. */
    private static final double RANGE = 40.0;

    private RideSounds() {
    }

    /** Cette monture fait ce bruit, a cette force et a cette hauteur, pour cette tique. « slot » distingue ses bruits. */
    public static void hold(Entity source, int slot, SoundEvent sound, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCameraEntity() == null || mc.getCameraEntity().distanceToSqr(source) > RANGE * RANGE) {
            return;
        }
        long key = (long) source.getId() << 3 | slot;
        Loop loop = PLAYING.get(key);
        if (loop == null || loop.isStopped() || loop.source != source) {
            if (volume < 0.02F) {
                return;
            }
            PLAYING.values().removeIf(Loop::isStopped);
            loop = new Loop(source, sound);
            PLAYING.put(key, loop);
            mc.getSoundManager().play(loop);
        }
        loop.wanted = volume;
        loop.wantedPitch = pitch;
        loop.told = 3;
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final Entity source;
        private float wanted;
        private float wantedPitch = 1.0F;
        private int told = 3;

        Loop(Entity source, SoundEvent sound) {
            super(sound, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
            this.source = source;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.x = source.getX();
            this.y = source.getY();
            this.z = source.getZ();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            boolean gone = this.source.isRemoved() || --this.told < 0;
            this.volume = Mth.lerp(0.25F, this.volume, gone ? 0.0F : this.wanted);
            this.pitch = Mth.lerp(0.2F, this.pitch, Mth.clamp(this.wantedPitch, 0.5F, 2.0F));
            this.x = this.source.getX();
            this.y = this.source.getY();
            this.z = this.source.getZ();
            if (gone && this.volume < 0.02F) {
                this.stop();
            }
        }
    }
}
