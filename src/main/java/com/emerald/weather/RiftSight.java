package com.emerald.weather;

import com.emerald.network.RiftSightPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * CE QU'ON VOIT AU TRAVERS D'UNE FAILLE (cahier §134) : une photo EN BLOCS du lieu d'arrivee, avec sa lumiere. Le client la
 * dessine derriere le trou avec les textures du jeu (client/RiftSights, portal.fsh) : on regarde avant de passer, et l'on arrive
 * exactement la ou l'on regardait.
 *
 * Quarante-huit blocs de cote, trente-deux de haut, lus par sections : une a deux millisecondes, une fois par faille.
 */
final class RiftSight {

    static final int WIDE = 48;
    static final int TALL = 32;
    /** On regarde surtout devant soi : la photo s'etend davantage de ce cote. */
    private static final double AHEAD = 9.0;
    private static final int UNDER = 10;

    private RiftSight() {
    }

    private static BlockPos corner(ServerLevel level, Vec3 at, float yaw) {
        Vec3 ahead = Vec3.directionFromRotation(0.0F, yaw).scale(AHEAD);
        int y = Mth.clamp(Mth.floor(at.y) - UNDER, level.getMinBuildHeight(), level.getMaxBuildHeight() - TALL);
        return new BlockPos(Mth.floor(at.x + ahead.x) - WIDE / 2, y, Mth.floor(at.z + ahead.z) - WIDE / 2);
    }

    /** Le pays est-il la ? Un sanctuaire a mille blocs met quelques secondes a se charger. */
    static boolean ready(ServerLevel level, Vec3 at, float yaw) {
        BlockPos from = corner(level, at, yaw);
        for (int cx = from.getX() >> 4; cx <= from.getX() + WIDE - 1 >> 4; cx++) {
            for (int cz = from.getZ() >> 4; cz <= from.getZ() + WIDE - 1 >> 4; cz++) {
                if (level.getChunkSource().getChunkNow(cx, cz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * @param at   ou l'on arrive ; « yaw » : vers ou l'on regardera
     * @param turn de combien tourner le regard de qui est devant la faille pour qu'il devienne celui de l'arrivee, en degres
     */
    static RiftSightPayload take(ServerLevel level, int id, Vec3 at, float yaw, float turn) {
        BlockPos from = corner(level, at, yaw);
        byte[] cells = new byte[WIDE * TALL * WIDE];
        byte[] light = new byte[cells.length];
        Map<BlockState, Integer> known = new IdentityHashMap<>();
        List<Integer> states = new ArrayList<>();
        var blocks = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        var skies = level.getLightEngine().getLayerListener(LightLayer.SKY);
        for (int cx = from.getX() >> 4; cx <= from.getX() + WIDE - 1 >> 4; cx++) {
            for (int cz = from.getZ() >> 4; cz <= from.getZ() + WIDE - 1 >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (int cy = from.getY() >> 4; cy <= from.getY() + TALL - 1 >> 4; cy++) {
                    LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(cy));
                    SectionPos where = SectionPos.of(cx, cy, cz);
                    DataLayer lamp = blocks.getDataLayerData(where);
                    DataLayer sky = skies.getDataLayerData(where);
                    for (int y = Math.max(from.getY(), cy << 4); y < Math.min(from.getY() + TALL, (cy << 4) + 16); y++) {
                        for (int z = Math.max(from.getZ(), cz << 4); z < Math.min(from.getZ() + WIDE, (cz << 4) + 16); z++) {
                            for (int x = Math.max(from.getX(), cx << 4); x < Math.min(from.getX() + WIDE, (cx << 4) + 16); x++) {
                                int i = ((y - from.getY()) * WIDE + z - from.getZ()) * WIDE + x - from.getX();
                                // une section sans donnee est au grand jour
                                light[i] = (byte) ((sky == null ? 15 : sky.get(x & 15, y & 15, z & 15)) << 4
                                        | (lamp == null ? 0 : lamp.get(x & 15, y & 15, z & 15)));
                                BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                                if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE && state.getFluidState().isEmpty()) {
                                    continue;
                                }
                                Integer rank = known.get(state);
                                if (rank == null) {
                                    if (states.size() >= 255) {
                                        rank = 1;                     // jamais vu : deux cents blocs differents suffisent a une ville
                                    } else {
                                        states.add(Block.getId(state));
                                        rank = states.size();
                                    }
                                    known.put(state, rank);
                                }
                                cells[i] = rank.byteValue();
                            }
                        }
                    }
                }
            }
        }
        int biome = level.registryAccess().registryOrThrow(Registries.BIOME).getId(level.getBiome(BlockPos.containing(at)).value());
        return new RiftSightPayload(id, WIDE, TALL, (float) (at.x - from.getX()), (float) (at.y - from.getY()), (float) (at.z - from.getZ()),
                (float) Math.toRadians(turn), biome, states, cells, light);
    }
}
