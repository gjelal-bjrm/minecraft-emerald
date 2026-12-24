package com.emerald.mine;

import com.emerald.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * LES GEODES D'AURORE (24 dec. 2026, cahier §119) : les salles que l'Aurore ouvre dans la roche.
 *
 * Elles etaient des boites de cinq sur cinq, nues et noires, et l'arche en tenait le milieu : « ce n'etait
 * pas beau, et pas pratique, dans des petites zones ». Une geode est ronde, aux parois irregulieres, son
 * sol est plat ; de l'herbe et des fleurs prismatiques y poussent, des lanternes pendent, les filons sont
 * dans les murs. L'arche, s'il y en a une, est dans une niche au fond : jamais sur le chemin.
 */
final class Geode {

    /**
     * L'emprise d'une salle.
     *
     * @param floor  le centre du sol, la ou l'on se tient
     * @param niche  le pied de l'arche, au fond de la salle
     * @param back   le cote ou est la niche
     */
    record Room(BlockPos floor, BlockPos niche, Direction back, Set<BlockPos> cells) {
    }

    private Geode() {
    }

    /** Une salle de rayon « radius », haute de « height », sa niche du cote « back ». */
    static Room plan(BlockPos floor, Direction back, int radius, int height, RandomSource random) {
        Set<BlockPos> cells = new LinkedHashSet<>();
        double phase = random.nextDouble() * Math.PI * 2;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                // le bord ondule : trois bosses et cinq creux, jamais un cercle parfait
                double angle = Math.atan2(dz, dx);
                double edge = radius * (0.91 + 0.06 * Math.sin(3 * angle + phase) + 0.05 * Math.sin(5 * angle - phase)) + 0.3;
                double flat = (dx * dx + dz * dz) / (edge * edge);
                for (int y = 0; y < height; y++) {
                    double up = Math.max(0.0, y - 1.0) / (height - 0.6);      // deux blocs de mur droit, puis la voute
                    if (flat + up * up <= 1.0) {
                        cells.add(floor.offset(dx, y, dz));
                    }
                }
            }
        }
        // la nef, d'un bout a l'autre : trois de large, jusqu'a la niche de l'arche
        for (int d = -radius; d <= radius; d++) {
            for (int w = -1; w <= 1; w++) {
                for (int y = 0; y < (d > 0 ? 4 : 3); y++) {
                    cells.add(floor.relative(back, d).relative(back.getClockWise(), w).above(y));
                }
            }
        }
        return new Room(floor, floor.relative(back, radius), back, cells);
    }

    /** La salle peut-elle s'ouvrir ? De la roche chargee, rien d'autre. */
    static boolean fits(ServerLevel level, Collection<BlockPos> cells) {
        for (BlockPos pos : cells) {
            if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
                return false;
            }
        }
        return Breakthrough.clear(level, new ArrayList<>(cells));
    }

    /** Ouvre d'un coup une salle que personne ne voit encore. Les minerais restent en place. */
    static void carveNow(ServerLevel level, Room room) {
        for (BlockPos pos : room.cells()) {
            if (Underground.natural(level.getBlockState(pos))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    /** Le sol, les plantes, les lanternes, les filons. */
    static void dress(ServerLevel level, Room room, int lanterns, int ores) {
        RandomSource random = level.random;
        Set<BlockPos> cells = room.cells();
        // devant l'arche, rien ne pousse
        Set<BlockPos> free = new HashSet<>();
        for (int d = 0; d <= 2; d++) {
            for (int w = -1; w <= 1; w++) {
                free.add(room.niche().relative(room.back(), -d).relative(room.back().getClockWise(), w));
            }
        }
        double shiftX = random.nextDouble() * 50;
        double shiftZ = random.nextDouble() * 50;
        List<BlockPos> walls = new ArrayList<>();
        List<BlockPos> ceiling = new ArrayList<>();
        for (BlockPos pos : cells) {
            BlockPos under = pos.below();
            boolean ground = pos.getY() == room.floor().getY();
            if (ground && !cells.contains(under)) {
                double n = Math.sin((pos.getX() + shiftX) * 0.75) + Math.sin((pos.getZ() + shiftZ) * 0.65)
                        + 0.7 * Math.sin((pos.getX() - pos.getZ() + shiftX) * 0.5);
                BlockState was = level.getBlockState(under);
                if (n > 0.1 && (was.isAir() || Underground.natural(was))) {
                    level.setBlock(under, ModBlocks.PRISMATIC_GRASS_BLOCK.get().defaultBlockState(), 3);
                    int r = random.nextInt(100);
                    if (r < 34 && !free.contains(pos) && level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, (r < 10 ? ModBlocks.PRISM_BLOOM.get() : ModBlocks.PRISM_TUFT.get())
                                .defaultBlockState(), 3);
                    }
                } else if (was.isAir()) {
                    level.setBlock(under, Blocks.DEEPSLATE.defaultBlockState(), 3);     // un vide dessous : on le ferme
                }
            }
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos wall = pos.relative(side);
                int up = pos.getY() - room.floor().getY();
                if (up >= 0 && up <= 3 && !cells.contains(wall) && !free.contains(pos) && Underground.natural(level.getBlockState(wall))) {
                    walls.add(wall);
                }
            }
            if (!cells.contains(pos.above()) && pos.getY() >= room.floor().getY() + 3
                    && Underground.natural(level.getBlockState(pos.above())) && Underground.flat(pos, room.niche()) > 2.5) {
                ceiling.add(pos);
            }
        }
        java.util.Random shuffle = new java.util.Random(random.nextLong());
        Collections.shuffle(walls, shuffle);
        for (int i = 0; i < Math.min(ores, walls.size()); i++) {
            BlockPos wall = walls.get(i);
            BlockState ore = i == 0 ? (wall.getY() < 0 ? Blocks.DEEPSLATE_DIAMOND_ORE : Blocks.DIAMOND_ORE).defaultBlockState()
                    : i == 1 && random.nextBoolean() ? ModBlocks.ARCENCIUM_ORE.get().defaultBlockState()
                    : Breakthrough.oreFor(random, wall.getY());
            level.setBlock(wall, ore, 3);
        }
        // les lanternes, loin les unes des autres
        Collections.shuffle(ceiling, shuffle);
        List<BlockPos> hung = new ArrayList<>();
        for (BlockPos pos : ceiling) {
            if (hung.size() >= lanterns) {
                break;
            }
            if (level.getBlockState(pos).isAir() && hung.stream().allMatch(h -> Underground.flat(h, pos) >= 4.0)) {
                level.setBlock(pos, ModBlocks.ARCENCIUM_LANTERN.get().defaultBlockState()
                        .setValue(LanternBlock.HANGING, true), 3);
                hung.add(pos);
            }
        }
    }
}
