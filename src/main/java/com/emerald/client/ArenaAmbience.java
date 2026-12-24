package com.emerald.client;

import com.emerald.game.ArenaTheme;
import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * CE QU'ON ENTEND DE L'ARENE (cahier §133) : un lieu dangereux s'entend avant de se voir.
 *
 *   DEDANS, un souffle continu, propre a chaque boss -- la fournaise gronde, le vide aspire, la forge ronfle, le desert
 *   siffle --, et par-dessus, des bruits espaces. Les oiseaux et la musique se taisent.
 *   DE LOIN, toutes les vingt secondes a peu pres, un grondement sourd DU COTE du phenomene : on se retourne, et on le voit.
 *
 * Rien que des bruits de choses -- lave, vent, metal, foudre --, jamais un instrument.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class ArenaAmbience {

    /** Un bruit : son nom, sa force, sa hauteur (entre deux). */
    private record Cue(String id, float volume, float low, float high) {
    }

    /** Le souffle : deux couches par theme. */
    private static final Cue[][] AIR = {
            {new Cue("minecraft:ambient.basalt_deltas.loop", 0.75F, 0.80F, 0.80F), new Cue("minecraft:ambient.nether_wastes.loop", 0.60F, 0.55F, 0.55F)},
            {new Cue("minecraft:ambient.soul_sand_valley.loop", 0.85F, 0.60F, 0.60F), new Cue("minecraft:ambient.warped_forest.loop", 0.55F, 0.50F, 0.50F)},
            {new Cue("minecraft:ambient.nether_wastes.loop", 0.70F, 0.80F, 0.80F), new Cue("minecraft:ambient.basalt_deltas.loop", 0.45F, 0.60F, 0.60F)},
            {new Cue("minecraft:item.elytra.flying", 0.34F, 0.60F, 0.60F), new Cue("minecraft:ambient.soul_sand_valley.loop", 0.40F, 0.95F, 0.95F)}};

    /** Les bruits de l'arene, autour du joueur. */
    private static final Cue[][] NEAR = {
            {new Cue("minecraft:entity.generic.explode", 0.50F, 0.35F, 0.45F), new Cue("minecraft:block.lava.extinguish", 0.25F, 0.45F, 0.60F),
                    new Cue("minecraft:entity.generic.explode", 0.35F, 0.45F, 0.55F)},
            {new Cue("minecraft:block.respawn_anchor.ambient", 0.75F, 0.40F, 0.50F), new Cue("minecraft:block.portal.ambient", 0.40F, 0.40F, 0.55F),
                    new Cue("minecraft:entity.warden.heartbeat", 0.90F, 0.45F, 0.55F)},
            {new Cue("minecraft:block.chain.hit", 0.90F, 0.40F, 0.55F), new Cue("minecraft:block.chain.fall", 0.90F, 0.40F, 0.55F),
                    new Cue("minecraft:block.blastfurnace.fire_crackle", 0.90F, 0.50F, 0.70F)},
            {new Cue("minecraft:entity.breeze.whirl", 0.45F, 0.45F, 0.60F), new Cue("minecraft:entity.breeze.idle_air", 0.60F, 0.45F, 0.60F),
                    new Cue("minecraft:block.sand.break", 0.60F, 0.40F, 0.55F)}};

    /** Le grondement qui porte jusqu'au village. */
    private static final Cue[] FAR = {
            new Cue("minecraft:entity.generic.explode", 0.55F, 0.30F, 0.38F),
            new Cue("minecraft:entity.warden.heartbeat", 0.95F, 0.40F, 0.45F),
            new Cue("minecraft:entity.lightning_bolt.thunder", 0.45F, 0.42F, 0.50F),
            new Cue("minecraft:entity.breeze.whirl", 0.45F, 0.35F, 0.42F)};

    /** Au-dela, on n'entend plus rien. */
    private static final double HEARD = 900.0;

    private static final List<Air> LAYERS = new ArrayList<>();
    private static float inside;
    private static long nextNear;
    private static long nextFar;
    private static boolean quiet;

    private ArenaAmbience() {
    }

    /** Vrai la ou l'arene prend le dessus sur le reste : ni oiseaux, ni musique. */
    private static boolean rules() {
        return inside > 0.5F;
    }

    /** Appele a chaque tique client (ArenaSky), le jeu en marche. */
    static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        boolean alive = ArenaClient.active() && !ArenaClient.won();
        inside = player == null || !alive ? 0.0F : (float) ArenaClient.inside(player.position());
        LAYERS.removeIf(Air::isStopped);
        if (player == null || !alive) {
            quiet = false;
            return;
        }
        ArenaTheme theme = ArenaClient.theme();
        long time = mc.level.getGameTime();
        RandomSource random = mc.level.random;
        Vec3 way = ArenaClient.centre().subtract(player.position());
        double away = Math.hypot(way.x, way.z);
        if (inside > 0.02F && LAYERS.stream().noneMatch(a -> a.theme == theme)) {
            for (Cue cue : AIR[theme.ordinal()]) {
                Air air = new Air(theme, cue);
                LAYERS.add(air);
                mc.getSoundManager().play(air);
            }
        }
        if (rules() && (!quiet || time % 100 == 0)) {
            quiet = true;
            EclipseClient.stopNature(mc);
            mc.getMusicManager().stopPlaying();
        }
        quiet &= rules();
        if (inside > 0.25F) {
            if (time >= nextNear) {
                nextNear = time + (long) Mth.lerp(ArenaClient.rage(), 130.0F, 70.0F) + random.nextInt(80);
                Cue[] cues = NEAR[theme.ordinal()];
                double a = random.nextDouble() * Math.PI * 2.0;
                Vec3 at = player.position().add(Math.cos(a) * 6.0, 3.0, Math.sin(a) * 6.0);
                play(mc, cues[random.nextInt(cues.length)], at, inside, random);
                if (theme == ArenaTheme.FOURNAISE) {
                    WeatherAtmosphere.shakeLocal(0.14F * inside);
                }
            }
        } else if (time >= nextFar) {
            nextFar = time + 300 + random.nextInt(200);
            if (away < HEARD && ArenaClient.grow(0.0F) >= 1.0) {
                // six blocs devant soi, du bon cote : l'oreille dit ou se tourner
                Vec3 at = player.getEyePosition().add(way.x / away * 6.0, 2.0, way.z / away * 6.0);
                play(mc, FAR[theme.ordinal()], at, (float) (1.0 - 0.75 * away / HEARD), random);
            }
        }
        // LE MARTEAU : a l'heure exacte ou le ciel et le sol frappent (client/arena/Foundry, game/ArenaHazards)
        if (theme == ArenaTheme.FORGE && time % ArenaTheme.BLOW == 0 && ArenaClient.grow(0.0F) >= 1.0 && away < HEARD) {
            Vec3 at = player.getEyePosition().add(way.x / Math.max(1, away) * 6.0, 4.0, way.z / Math.max(1, away) * 6.0);
            if (inside > 0.05F) {
                play(mc, new Cue("minecraft:block.anvil.land", 0.60F, 0.36F, 0.42F), at, inside, random);
                play(mc, new Cue("minecraft:item.mace.smash_ground_heavy", 0.90F, 0.45F, 0.52F), at, inside, random);
                WeatherAtmosphere.shakeLocal(0.55F * inside * inside);
            } else if (time % (ArenaTheme.BLOW * 3) == 0) {
                play(mc, new Cue("minecraft:block.anvil.land", 0.22F, 0.32F, 0.36F), at, (float) (1.0 - 0.8 * away / HEARD), random);
            }
        }
    }

    /** Le boss vaincu, le ciel de son arene eclate : tout le pays l'entend, et on le sent dans le sol. */
    static void burst(Minecraft mc, ArenaTheme theme, double away) {
        float k = (float) Mth.clamp(1.0 - away / 1800.0, 0.25, 1.0);
        play(mc, "minecraft:entity.generic.explode", 1.0F * k, 0.34F);
        play(mc, "minecraft:entity.generic.explode", 0.8F * k, 0.55F);
        play(mc, "minecraft:entity.lightning_bolt.thunder", 0.9F * k, 0.45F);
        WeatherAtmosphere.flashLocal(theme.color, 0.40F * k);
        WeatherAtmosphere.shakeLocal(1.8F * k);
    }

    /** L'heure d'un monde ne vaut rien dans un autre : gardee, les bruits se taisaient des heures. */
    static void leave() {
        inside = 0.0F;
        nextNear = 0L;
        nextFar = 0L;
    }

    static void play(Minecraft mc, String id, float volume, float pitch) {
        mc.getSoundManager().play(new SimpleSoundInstance(ResourceLocation.parse(id), SoundSource.HOSTILE, volume, pitch,
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true));
    }

    private static void play(Minecraft mc, Cue cue, Vec3 at, float force, RandomSource random) {
        float pitch = cue.low() + random.nextFloat() * (cue.high() - cue.low());
        mc.getSoundManager().play(new SimpleSoundInstance(ResourceLocation.parse(cue.id()), SoundSource.AMBIENT, cue.volume() * force, pitch,
                random, false, 0, SoundInstance.Attenuation.LINEAR, at.x, at.y, at.z, false));
    }

    /** La musique du jeu se tait dans l'arene : celle du boss a la place pour elle. */
    @SubscribeEvent
    public static void onSelectMusic(SelectMusicEvent event) {
        if (rules()) {
            event.setMusic(null);
        }
    }

    /** Pas un oiseau au-dessus d'un volcan. */
    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (sound != null && rules() && "ambientsounds".equals(sound.getLocation().getNamespace())
                && sound.getLocation().getPath().startsWith("animals.")) {
            event.setSound(null);
        }
    }

    /** Une couche du souffle : elle suit l'ambiance, et s'eteint quand on s'en va ou quand le boss tombe. */
    private static final class Air extends AbstractTickableSoundInstance {

        private final ArenaTheme theme;
        private final float top;

        private Air(ArenaTheme theme, Cue cue) {
            super(SoundEvent.createVariableRangeEvent(ResourceLocation.parse(cue.id())), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.theme = theme;
            this.top = cue.volume();
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.pitch = cue.low();
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public void tick() {
            float goal = ArenaClient.theme() == this.theme ? inside * this.top : 0.0F;
            this.volume += Mth.clamp(goal - this.volume, -0.02F, 0.012F);
            if (this.volume <= 0.001F && goal <= 0.0F) {
                this.stop();
            }
        }
    }
}
