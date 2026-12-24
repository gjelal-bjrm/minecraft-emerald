package com.emerald.world.forest;

import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OU POUSSE LA FORET D'ARCENCIUM (cahier §124).
 *
 * Un biome ne s'ajoute pas a l'overworld par un simple fichier : sa carte des climats est figee, et deux mods du profil
 * (par TerraBlender) la reecrivent deja. On ne touche donc pas a la carte : on relit sa reponse (MultiNoiseBiomeSourceMixin),
 * et la ou elle dit « foret » ou « plaine », dans l'une de nos taches, on repond « Foret d'Arcencium ». Rien d'autre ne
 * change : ni le relief, ni les oceans, ni les montagnes, ni les biomes des autres mods ailleurs.
 *
 * Une tache par carre de CELL blocs, a une place tiree de la graine du monde : on en trouve toujours une a pied.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class ArcenciumForest {
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, id("arcencium_forest"));
    private static final TagKey<Biome> REPLACES = TagKey.create(Registries.BIOME, id("arcencium_forest_replaces"));
    private static final TagKey<Biome> SPARES = TagKey.create(Registries.BIOME, id("arcencium_forest_spares"));

    /** Le cote d'un carre, et le rayon d'une foret, en blocs. */
    public static final int CELL = 2000;
    private static final int RADIUS = 300;

    private record World(Holder<Biome> forest, long seed, SimplexNoise shore, Map<Holder<Biome>, Boolean> known) {
    }

    @Nullable
    private static volatile World world;

    private ArcenciumForest() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, path);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onStart(ServerAboutToStartEvent event) {
        MinecraftServer server = event.getServer();
        long seed = server.getWorldData().worldGenOptions().seed();
        world = server.registryAccess().registryOrThrow(Registries.BIOME).getHolder(BIOME)
                .map(forest -> new World(forest, seed, new SimplexNoise(RandomSource.create(seed ^ 0x5EEDL)), new ConcurrentHashMap<>()))
                .orElse(null);
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        world = null;
    }

    /** Le centre de la foret du carre (cx, cz). */
    public static net.minecraft.core.BlockPos centre(long seed, int cx, int cz) {
        RandomSource r = RandomSource.create(seed ^ cx * 341873128712L ^ cz * 132897987541L);
        r.nextLong();
        return new net.minecraft.core.BlockPos((int) ((cx + 0.25 + 0.5 * r.nextDouble()) * CELL), 0, (int) ((cz + 0.25 + 0.5 * r.nextDouble()) * CELL));
    }

    private static boolean inside(World w, int x, int z) {
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
        net.minecraft.core.BlockPos c = centre(w.seed, cx, cz);
        double dx = x - c.getX(), dz = z - c.getZ();
        double d = dx * dx + dz * dz;
        if (d > Mth.square(RADIUS * 1.5)) {
            return false;
        }
        // un bord decoupe, jamais un disque
        double shore = 0.30 * w.shore.getValue(x / 170.0, z / 170.0) + 0.12 * w.shore.getValue(x / 48.0, z / 48.0);
        return Math.sqrt(d) < RADIUS * (1 + shore);
    }

    /** La reponse a rendre a la place de celle du jeu ; la meme, presque toujours. */
    public static Holder<Biome> at(Holder<Biome> original, int quartX, int quartZ) {
        World w = world;
        return w != null && inside(w, quartX << 2, quartZ << 2) && gives(w, original) ? w.forest : original;
    }

    /** Les biomes possibles d'une source : la foret en est, si la source a de quoi lui faire place ; null tant qu'on n'en sait rien. */
    @Nullable
    public static Set<Holder<Biome>> among(Set<Holder<Biome>> biomes) {
        World w = world;
        if (w == null) {
            return null;
        }
        if (biomes.stream().noneMatch(b -> gives(w, b))) {
            return biomes;
        }
        Set<Holder<Biome>> all = new LinkedHashSet<>(biomes);
        all.add(w.forest);
        return Collections.unmodifiableSet(all);
    }

    /** La foret la plus proche ou l'on puisse vraiment entrer (son carre peut tomber en mer), a « rings » carres au plus. */
    @Nullable
    public static net.minecraft.core.BlockPos nearest(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos from, int rings) {
        World w = world;
        if (w == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
            return null;
        }
        net.minecraft.world.level.biome.BiomeSource source = level.getChunkSource().getGenerator().getBiomeSource();
        net.minecraft.world.level.biome.Climate.Sampler sampler = level.getChunkSource().randomState().sampler();
        int cx = Math.floorDiv(from.getX(), CELL), cz = Math.floorDiv(from.getZ(), CELL);
        net.minecraft.core.BlockPos best = null;
        for (int dx = -rings; dx <= rings; dx++) {
            for (int dz = -rings; dz <= rings; dz++) {
                net.minecraft.core.BlockPos centre = centre(w.seed, cx + dx, cz + dz);
                if (best != null && best.distToCenterSqr(from.getX(), 0, from.getZ()) <= centre.distToCenterSqr(from.getX(), 0, from.getZ())) {
                    continue;
                }
                for (int k = 0; k < 9; k++) {                  // le centre, puis huit points autour
                    int x = centre.getX() + (k == 0 ? 0 : (int) (150 * Mth.cos(k * Mth.PI / 4)));
                    int z = centre.getZ() + (k == 0 ? 0 : (int) (150 * Mth.sin(k * Mth.PI / 4)));
                    if (source.getNoiseBiome(x >> 2, 20, z >> 2, sampler).is(BIOME)) {
                        best = new net.minecraft.core.BlockPos(x, 0, z);
                        break;
                    }
                }
            }
        }
        return best;
    }

    private static boolean gives(World w, Holder<Biome> biome) {
        return w.known.computeIfAbsent(biome, b -> b.is(REPLACES) && !b.is(SPARES));
    }
}
