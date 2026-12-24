package com.emerald.util;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;

/**
 * DE VRAIS POINTS DE VUE pour les prises d'images (PhotoAutomaton) : « nom@lieu:plains », « nom@lieu:9362_s_10897_-135_0 »,
 * et l'heure en troisieme (« @13000 »). Une meteo se juge la ou l'on joue -- les pieds au sec, l'horizon ouvert -- et toujours au
 * meme endroit : la premiere serie s'etait faite sous l'eau, le nez contre une falaise.
 *
 * Suffixes : « _dos » derriere soi, « _cote » un quart de tour, « _ciel » le regard leve, « _pluie » sous l'orage du jeu.
 */
final class PhotoPlaces {

    private record View(double x, double y, double z, float yaw) {
    }

    private static final Map<String, View> KNOWN = new HashMap<>();

    private PhotoPlaces() {
    }

    static boolean go(ServerLevel level, ServerPlayer player, BlockPos from, String path, int hour) {
        float turn = 0.0F;
        float pitch = -4.0F;
        boolean rain = false;
        while (true) {
            if (path.endsWith("_dos")) {
                turn += 180.0F;
                path = path.substring(0, path.length() - 4);
            } else if (path.endsWith("_cote")) {
                turn += 90.0F;
                path = path.substring(0, path.length() - 5);
            } else if (path.endsWith("_ciel")) {
                pitch = -34.0F;
                path = path.substring(0, path.length() - 5);
            } else if (path.endsWith("_sol")) {
                pitch = 22.0F;
                path = path.substring(0, path.length() - 4);
            } else if (path.endsWith("_pluie")) {
                rain = true;
                path = path.substring(0, path.length() - 6);
            } else {
                break;
            }
        }
        View view = KNOWN.get(path);
        if (view == null) {
            view = path.matches("-?[0-9]+_(s|-?[0-9]+)_-?[0-9]+(_-?[0-9]+)?") ? exact(level, path.split("_")) : lookout(level, from, path);
            if (view == null) {
                return false;
            }
            KNOWN.put(path, view);
        }
        level.setDayTime(hour > 0 ? hour : 6000L);
        level.setWeatherParameters(rain ? 0 : 1000000, rain ? 1000000 : 0, rain, rain);
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(level, view.x, view.y, view.z, view.yaw + turn, pitch);
        heal(level, BlockPos.containing(view.x, view.y, view.z));
        LogUtils.getLogger().info("photos : lieu {} en {} {} {}, regard {}", path, view.x, view.y, view.z, view.yaw + turn);
        return true;
    }

    /** Le monde de photos garde les cicatrices des prises d'avant (la lave des fissures, le feu des eclairs) : on les efface. */
    private static void heal(ServerLevel level, BlockPos at) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-34, -14, -34), at.offset(34, 6, 34))) {
            var state = level.getBlockState(p);
            if (state.is(Blocks.FIRE)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            } else if (state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.BLACKSTONE) || state.is(Blocks.SMOOTH_BASALT)) {
                level.setBlock(p, (level.getBlockState(p.above()).isAir() ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2);
            }
        }
    }

    /**
     * DES FAILLES devant le joueur, la ou il est (« nom@faille:geode_6_-2/repaire_11_3/ciel_16_-5@140 ») : le lieu, combien de blocs
     * devant, combien sur le cote ; « village_7_0_8552_8072_90 » : vers ce point du monde, en regardant par la. Le dernier nombre :
     * les tiques avant la prise.
     */
    static void rifts(ServerLevel level, ServerPlayer player, String path) {
        double yaw = Math.toRadians(player.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        for (String one : path.split("/")) {
            String[] q = one.split("_");
            double far = Double.parseDouble(q[1]);
            double side = q.length > 2 ? Double.parseDouble(q[2]) : 0.0;
            double x = player.getX() + fx * far - fz * side;
            double z = player.getZ() + fz * far + fx * side;
            net.minecraft.world.phys.Vec3 at = new net.minecraft.world.phys.Vec3(x, ground(level, (int) Math.floor(x), (int) Math.floor(z)), z);
            com.emerald.weather.Rifts.Kind kind = switch (q[0]) {
                case "repaire", "garnison" -> com.emerald.weather.Rifts.Kind.DEN;
                case "ciel" -> com.emerald.weather.Rifts.Kind.SKY;
                default -> com.emerald.weather.Rifts.Kind.USEFUL;
            };
            int id = com.emerald.weather.Rifts.debugOpen(level, kind, at, player, switch (q[0]) {
                case "ciel" -> null;
                case "repaire" -> com.emerald.weather.Rifts.Place.DEN;
                case "garnison" -> com.emerald.weather.Rifts.Place.COURT;
                case "sanctuaire" -> com.emerald.weather.Rifts.Place.SANCTUARY;
                default -> com.emerald.weather.Rifts.Place.GEODE;
            });
            if (q.length > 4) {
                int tx = Integer.parseInt(q[3]);
                int tz = Integer.parseInt(q[4]);
                com.emerald.weather.Rifts.debugExit(level, id, new net.minecraft.world.phys.Vec3(tx + 0.5, ground(level, tx, tz), tz + 0.5),
                        q.length > 5 ? Float.parseFloat(q[5]) : 0.0F);
            }
        }
    }

    private static View exact(ServerLevel level, String[] at) {
        int x = Integer.parseInt(at[0]);
        int z = Integer.parseInt(at[2]);
        double y = "s".equals(at[1]) ? ground(level, x, z) : Integer.parseInt(at[1]);
        return new View(x + 0.5, y, z + 0.5, at.length > 3 ? Float.parseFloat(at[3]) : best(level, x, y, z)[0]);
    }

    private static int ground(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /** Dans ce biome, la place a sec d'ou l'on voit le plus loin. */
    private static View lookout(ServerLevel level, BlockPos from, String path) {
        String[] name = path.split("/", 2);
        ResourceLocation id = name.length > 1 ? ResourceLocation.fromNamespaceAndPath(name[0], name[1]) : ResourceLocation.withDefaultNamespace(path);
        ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, id);
        var found = level.findClosestBiome3d(h -> h.is(key), from, 6400, 32, 64);
        if (found == null) {
            return null;
        }
        BlockPos at = found.getFirst();
        View best = null;
        float most = -1.0F;
        for (int dx = -96; dx <= 96; dx += 32) {
            for (int dz = -96; dz <= 96; dz += 32) {
                int x = at.getX() + dx;
                int z = at.getZ() + dz;
                int y = ground(level, x, z);
                BlockPos feet = new BlockPos(x, y, z);
                if (y <= level.getSeaLevel() || !level.getFluidState(feet.below()).isEmpty() || !level.getBiome(feet).is(key)
                        || !level.getBlockState(feet.above()).isAir()) {
                    continue;
                }
                float[] seen = best(level, x, y, z);
                if (seen[1] > most) {
                    most = seen[1];
                    best = new View(x + 0.5, y, z + 0.5, seen[0]);
                }
            }
        }
        return best;
    }

    /** Le cote le plus ouvert, et combien il l'est. */
    private static float[] best(ServerLevel level, int x, double y, int z) {
        float[] best = {0.0F, -1.0F};
        for (int i = 0; i < 16; i++) {
            float yaw = i * 22.5F;
            double sx = -Math.sin(Math.toRadians(yaw));
            double sz = Math.cos(Math.toRadians(yaw));
            float score = 0.0F;
            for (int d = 6; d <= 126; d += 8) {
                int px = (int) Math.floor(x + sx * d);
                int pz = (int) Math.floor(z + sz * d);
                level.getChunk(px >> 4, pz >> 4);
                double top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, px, pz);
                if (top > y + 1.6 + d * 0.10) {
                    break;
                }
                // du relief au loin vaut mieux qu'une mer plate
                score += 1.0F + (top > y - 2 && d > 40 ? 0.35F : 0.0F);
            }
            if (score > best[1]) {
                best[0] = yaw;
                best[1] = score;
            }
        }
        return best;
    }
}
