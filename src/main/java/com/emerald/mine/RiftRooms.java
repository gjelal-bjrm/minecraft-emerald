package com.emerald.mine;

import com.emerald.block.ModBlocks;
import com.emerald.element.Element;
import com.emerald.element.ElementStoneItem;
import com.emerald.game.ApotheosisLoot;
import com.emerald.game.GameState;
import com.emerald.item.ModItems;
import com.emerald.rune.RuneDrops;
import com.emerald.rune.RuneItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * LES SALLES OU MENENT LES FAILLES (cahier §134) : « des petites failles [...] qui pouvaient nous amener dans des endroits utiles,
 * ou nous teleporter dans des endroits dangereux » (le joueur, 24 dec.).
 *
 *   - LA GEODE, utile : une salle d'Aurore, ses filons dans les murs, un coffre au fond, personne ;
 *   - LE REPAIRE, dangereux : une salle noire de pierre noire et d'obsidienne qui pleure, du magma dans les murs, ceux qui la
 *     gardent, et un meilleur coffre derriere eux.
 *
 * Elles se creusent dans la roche sous le pays quand la faille se fend : on voit au travers ce qu'on trouvera. Personne n'y est
 * entre quand elle se referme ? La roche revient (refill). Memes garde-fous que tout le sous-sol (Underground) : de la roche
 * naturelle, rien d'autre, et pas une goutte d'eau.
 */
public final class RiftRooms {

    /**
     * @param arrival ou l'on arrive ; on regarde vers « facing », le coffre au bout
     * @param back    ou se leve la faille de retour, dans le dos de qui arrive
     * @param posts   les postes des gardes, entre l'arrivee et le coffre (vide pour une geode)
     * @param before  la roche d'avant, pour la remettre
     */
    public record Room(BlockPos arrival, Direction facing, BlockPos back, BlockPos chest, List<BlockPos> posts, Before before) {
    }

    /** La roche d'un coin a l'autre, avant le premier coup de pioche. */
    public record Before(BlockPos from, BlockPos to, BlockState[] states) {

        static Before of(ServerLevel level, Set<BlockPos> cells) {
            int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
            int[] hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (BlockPos pos : cells) {
                lo = new int[]{Math.min(lo[0], pos.getX()), Math.min(lo[1], pos.getY()), Math.min(lo[2], pos.getZ())};
                hi = new int[]{Math.max(hi[0], pos.getX()), Math.max(hi[1], pos.getY()), Math.max(hi[2], pos.getZ())};
            }
            BlockPos from = new BlockPos(lo[0] - 1, lo[1] - 1, lo[2] - 1);
            BlockPos to = new BlockPos(hi[0] + 1, hi[1] + 1, hi[2] + 1);
            List<BlockState> states = new ArrayList<>();
            for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                states.add(level.getBlockState(pos));
            }
            return new Before(from, to, states.toArray(new BlockState[0]));
        }
    }

    private record Dug(Geode.Room room, Before before) {
    }

    /** Rayon, hauteur : de la plus belle a la plus modeste. */
    private static final int[][] GEODES = {{6, 7}, {5, 6}};
    private static final int[][] DENS = {{8, 7}, {7, 6}, {6, 6}};

    private RiftRooms() {
    }

    /** Une geode sous le pays, ou null : pas assez de roche pleine par ici. */
    @Nullable
    public static Room geode(ServerLevel level, BlockPos near) {
        Dug dug = dig(level, near, GEODES);
        if (dug == null) {
            return null;
        }
        Geode.Room room = dug.room();
        Geode.dress(level, room, 4, 5);
        BlockPos chest = chest(level, room);
        if (chest != null) {
            Pockets.fillCache(level, chest);
        }
        lamps(level, room, ModBlocks.ARCENCIUM_LANTERN.get().defaultBlockState());
        return place(dug, chest, List.of());
    }

    /** Un repaire : la salle seulement ; qui appelle y poste ses gardes (weather/Rifts). */
    @Nullable
    public static Room den(ServerLevel level, BlockPos near) {
        Dug dug = dig(level, near, DENS);
        if (dug == null) {
            return null;
        }
        Geode.Room room = dug.room();
        darken(level, room);
        BlockPos chest = chest(level, room);
        if (chest != null && level.getBlockEntity(chest) instanceof Container box) {
            treasure(level, box);
        }
        Direction right = room.back().getClockWise();
        List<BlockPos> posts = new ArrayList<>();
        for (int[] p : new int[][]{{1, -3}, {1, 3}, {2, 0}, {3, -2}, {3, 2}, {-1, -4}, {-1, 4}}) {
            BlockPos post = room.floor().relative(room.back(), p[0]).relative(right, p[1]);
            if (room.cells().contains(post) && level.getBlockState(post).isAir() && level.getBlockState(post.above()).isAir()) {
                posts.add(post);
            }
        }
        return place(dug, chest, posts);
    }

    /** Personne n'y est entre : la roche reprend sa place, sans rien laisser tomber. */
    public static void refill(ServerLevel level, Room room) {
        if (level.getBlockEntity(room.chest()) instanceof Container box) {
            box.clearContent();
        }
        int i = 0;
        for (BlockPos pos : BlockPos.betweenClosed(room.before().from(), room.before().to())) {
            BlockState was = room.before().states()[i++];
            if (level.getBlockState(pos) != was) {
                level.setBlock(pos, was, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
    }

    private static Room place(Dug dug, @Nullable BlockPos chest, List<BlockPos> posts) {
        Geode.Room room = dug.room();
        int radius = Math.abs(room.niche().getX() - room.floor().getX()) + Math.abs(room.niche().getZ() - room.floor().getZ());
        return new Room(room.floor().relative(room.back(), 3 - radius), room.back(), room.floor().relative(room.back(), 1 - radius),
                chest == null ? room.niche() : chest, posts, dug.before());
    }

    /** Une place dans la roche, dans des chunks deja la : on essaie ici et la, on s'arrete a la premiere. */
    @Nullable
    private static Dug dig(ServerLevel level, BlockPos near, int[][] sizes) {
        RandomSource random = level.random;
        for (int[] size : sizes) {
            for (int attempt = 0; attempt < 28; attempt++) {
                double angle = random.nextDouble() * Math.PI * 2;
                double far = 18 + random.nextDouble() * 38;
                int x = Mth.floor(near.getX() + Math.cos(angle) * far);
                int z = Mth.floor(near.getZ() + Math.sin(angle) * far);
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                int y = -34 + random.nextInt(Underground.CEILING - size[1] - 3 + 34);
                BlockPos floor = new BlockPos(x, y, z);
                if (!Underground.allowed(level, floor)) {
                    continue;
                }
                Geode.Room room = Geode.plan(floor, Direction.Plane.HORIZONTAL.getRandomDirection(random), size[0], size[1], random);
                // la salle ET son sol : sur une grotte, on arriverait au-dessus du vide
                if (!solid(level, room) || !Geode.fits(level, room.cells())) {
                    continue;
                }
                Before before = Before.of(level, room.cells());
                Geode.carveNow(level, room);
                return new Dug(room, before);
            }
        }
        return null;
    }

    private static boolean solid(ServerLevel level, Geode.Room room) {
        for (BlockPos pos : room.cells()) {
            if (pos.getY() == room.floor().getY() && !Underground.natural(level.getBlockState(pos.below()))
                    && !Underground.ore(level.getBlockState(pos.below()))) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- le coffre

    @Nullable
    private static BlockPos chest(ServerLevel level, Geode.Room room) {
        BlockPos at = room.niche();
        if (!Underground.natural(level.getBlockState(at.below())) && level.getBlockState(at.below()).isAir()) {
            level.setBlock(at.below(), Blocks.POLISHED_BLACKSTONE.defaultBlockState(), 3);
        }
        level.setBlock(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, room.back().getOpposite()), 3);
        return level.getBlockEntity(at) instanceof Container ? at : null;
    }

    /** Le butin d'un repaire : ce que valent des gardes. Il suit la partie, comme les coffres des sanctuaires. */
    private static void treasure(ServerLevel level, Container box) {
        RandomSource random = level.random;
        int held = GameState.get(level).anchorsActive();
        List<ItemStack> loot = new ArrayList<>();
        loot.add(new ItemStack(ModItems.RAW_ARCENCIUM.get(), 4 + random.nextInt(4) + held));
        loot.add(new ItemStack(Items.DIAMOND, 2 + random.nextInt(2) + held));
        loot.add(new ItemStack(Items.GOLD_INGOT, 5 + random.nextInt(5)));
        loot.add(new ItemStack(ModItems.ARCENCIUM_FEATHER.get(), 2 + random.nextInt(2)));
        loot.add(RuneItem.stack(RuneDrops.guaranteed(level, 60.0 + 40.0 * held, random), ModItems.RUNE.get()));
        List<Element> flavours = new ArrayList<>(List.of(Element.values()));
        flavours.remove(Element.NEUTRE);
        loot.add(ElementStoneItem.stack(flavours.get(random.nextInt(flavours.size())), ModItems.ELEMENT_STONE.get(), 2 + random.nextInt(2)));
        ItemStack material = ApotheosisLoot.materialFor(random, GameState.get(level).phase(level));
        if (material != null) {
            loot.add(material);
        }
        Pockets.scatter(box, loot, random);
    }

    /** Une lanterne de chaque cote du coffre : c'est lui qu'on doit voir en premier, meme au travers de la faille. */
    private static void lamps(ServerLevel level, Geode.Room room, BlockState lantern) {
        Direction right = room.back().getClockWise();
        for (int side = -1; side <= 1; side += 2) {
            for (int d = 0; d <= 2; d++) {
                BlockPos lamp = room.niche().relative(room.back(), -d).relative(right, side);
                if (room.cells().contains(lamp) && level.getBlockState(lamp).canBeReplaced() | level.getBlockState(lamp).isAir()
                        && level.getBlockState(lamp.below()).isFaceSturdy(level, lamp.below(), Direction.UP)) {
                    level.setBlock(lamp, lantern.setValue(LanternBlock.HANGING, false), 3);
                    break;
                }
            }
        }
    }

    // ---------------------------------------------------------------- l'habit du repaire

    /** Le sol de pierre noire, des veines d'obsidienne qui pleure ; du magma dans les murs ; deux lanternes d'ame au coffre. */
    private static void darken(ServerLevel level, Geode.Room room) {
        RandomSource random = level.random;
        Set<BlockPos> cells = room.cells();
        double sx = random.nextDouble() * 40;
        double sz = random.nextDouble() * 40;
        List<BlockPos> walls = new ArrayList<>();
        for (BlockPos pos : cells) {
            if (pos.getY() == room.floor().getY() && !cells.contains(pos.below())) {
                double x = pos.getX() + sx;
                double z = pos.getZ() + sz;
                // une veine court la ou deux ondes se croisent : des lignes, pas des taches
                double vein = Math.abs(Math.sin(x * 0.55 + 1.3 * Math.sin(z * 0.30)) + Math.sin(z * 0.62 + 1.1 * Math.sin(x * 0.27)));
                BlockState floor = vein < 0.16 ? Blocks.CRYING_OBSIDIAN.defaultBlockState()
                        : random.nextInt(9) == 0 ? Blocks.GILDED_BLACKSTONE.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
                if (!Underground.ore(level.getBlockState(pos.below()))) {
                    level.setBlock(pos.below(), floor, 3);
                }
            }
            for (Direction side : Direction.values()) {
                BlockPos wall = pos.relative(side);
                if (side != Direction.DOWN && !cells.contains(wall) && Underground.natural(level.getBlockState(wall))) {
                    walls.add(wall);
                }
            }
        }
        for (BlockPos wall : walls) {
            double vein = Math.abs(Math.sin(wall.getX() * 0.7 + wall.getY() * 0.9 + sx) + Math.sin(wall.getZ() * 0.8 - wall.getY() * 0.6 + sz));
            level.setBlock(wall, (vein < 0.17 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState(), 2);
        }
        Direction right = room.back().getClockWise();
        // quatre colonnes brisees : de quoi se mettre a couvert
        for (int[] p : new int[][]{{0, -3}, {0, 3}, {-3, -3}, {-3, 3}}) {
            BlockPos foot = room.floor().relative(room.back(), p[0]).relative(right, p[1]);
            int tall = 1 + random.nextInt(3);
            for (int y = 0; y < tall && cells.contains(foot.above(y)); y++) {
                level.setBlock(foot.above(y), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 3);
            }
        }
        lamps(level, room, Blocks.SOUL_LANTERN.defaultBlockState());
        // au plafond, une lanterne d'ame : on doit voir ce qui vient
        List<BlockPos> high = new ArrayList<>();
        for (BlockPos pos : cells) {
            if (!cells.contains(pos.above()) && pos.getY() >= room.floor().getY() + 4) {
                high.add(pos);
            }
        }
        Collections.shuffle(high, new java.util.Random(random.nextLong()));
        for (int i = 0; i < Math.min(2, high.size()); i++) {
            level.setBlock(high.get(i), Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 3);
        }
    }

    /** Un bloc de la salle que rien ne pose au sol : pour le banc. */
    public static boolean dark(ServerLevel level, BlockPos floor) {
        BlockState under = level.getBlockState(floor.below());
        return under.is(Blocks.BLACKSTONE) || under.is(Blocks.CRYING_OBSIDIAN) || under.is(Blocks.GILDED_BLACKSTONE)
                || under.is(ModBlocks.ARCENCIUM_ORE.get());
    }
}
