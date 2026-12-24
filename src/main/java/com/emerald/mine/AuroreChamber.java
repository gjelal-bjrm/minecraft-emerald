package com.emerald.mine;

import com.emerald.block.ArcPortals;
import com.emerald.block.ModBlocks;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.weather.Weather;
import com.emerald.weather.WeatherEffects;
import com.emerald.weather.WeatherManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * LA CHAMBRE D'AURORE : la roche qui s'ouvre sur une brume, et sa jumelle la
 * ou cela vaut le voyage.
 *
 * L'idee est du joueur : « quand on mine, une probabilite que ca creuse une
 * chambre de cinq sur cinq, et au centre le filon qui permet de se
 * teleporter -- mais des chemins qui valent la peine, qui menent vers des
 * endroits utiles. »
 *
 * En cassant de la roche naturelle sous y = 48 PENDANT L'AURORE, une chance sur quarante, avec trente
 * secondes de repit : devant soi, UNE GEODE (Geode) s'ouvre tranche par tranche, treize blocs de large
 * quand la roche le permet, neuf sinon ; des filons dans ses murs, et une arche dans une niche AU FOND.
 * Sa jumelle se leve, dans cet ordre :
 *
 *   1. FACE AU FILON que la boussole designe (diamant sans pioche en diamant, Arcencium avec) : une
 *      seconde geode, l'arche d'un cote, le minerai de l'autre. On en sort en le regardant ;
 *   2. sinon dans la plus grande grotte que le sondage connaisse ;
 *   3. sinon au jour, a la surface au-dessus de la chambre.
 *
 * JAMAIS L'ARCHE AU MILIEU (24 dec., cahier §119). Elle remplissait une poche de trois sur trois : pour
 * passer de l'autre cote il fallait la retraverser, « et je reprenais le portail qui me faisait remonter ».
 *
 * Le message dit ou mene la brume. Un chemin qu'on ne comprend pas n'est pas
 * un chemin.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class AuroreChamber {

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    /** Une chance sur tant, par bloc de roche casse pendant l'Aurore. */
    private static final int CHANCE = 40;
    /** Trente secondes entre deux chambres pour un meme joueur. */
    private static final int REST = 30 * 20;
    /** Les tailles essayees, de la plus belle a la plus modeste : rayon, hauteur. */
    private static final int[][] SIZES = {{6, 7}, {5, 6}, {4, 5}};
    /** Le filon : une salle plus petite, deja ouverte quand on arrive. */
    private static final int[][] VEIN_SIZES = {{5, 6}, {4, 5}, {3, 5}};
    /** Le couloir entre le mineur et la salle. */
    private static final int AHEAD = 2;

    private static final Map<UUID, Long> rest = new HashMap<>();

    private AuroreChamber() {
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !(event.getPlayer() instanceof ServerPlayer player)
                || player.isCreative() || player.isSpectator()
                || WeatherManager.current() != Weather.AURORE
                || !Underground.natural(event.getState())
                || !Underground.allowed(level, event.getPos())) {
            return;
        }
        long now = level.getGameTime();
        if (now < rest.getOrDefault(player.getUUID(), 0L)) {
            return;
        }
        if (level.random.nextInt(CHANCE) != 0) {
            return;
        }
        rest.put(player.getUUID(), now + REST);
        if (!open(level, player)) {
            rest.remove(player.getUUID());          // la roche n'a pas cede : on ne compte pas
        }
    }

    /**
     * Ouvre la chambre devant le joueur. Sert aussi a la commande d'essai.
     *
     * @return faux si l'emprise n'etait pas entierement de la roche
     */
    public static boolean open(ServerLevel level, ServerPlayer player) {
        Direction facing = player.getDirection();
        Direction right = facing.getClockWise();
        BlockPos feet = player.blockPosition();
        for (int[] size : SIZES) {
            BlockPos centre = feet.relative(facing, AHEAD + size[0]);
            Geode.Room room = Geode.plan(centre, facing, size[0], size[1], level.random);
            for (int d = 1; d <= AHEAD; d++) {
                for (int w = -1; w <= 1; w++) {
                    for (int h = 0; h < 3; h++) {
                        room.cells().add(feet.relative(facing, d).relative(right, w).above(h));
                    }
                }
            }
            if (!Geode.fits(level, room.cells())) {
                continue;
            }
            // une tranche par tique, en s'eloignant : on voit la roche s'ouvrir
            java.util.TreeMap<Integer, List<BlockPos>> byDepth = new java.util.TreeMap<>();
            for (BlockPos pos : room.cells()) {
                int depth = (pos.getX() - feet.getX()) * facing.getStepX() + (pos.getZ() - feet.getZ()) * facing.getStepZ();
                byDepth.computeIfAbsent(depth, k -> new ArrayList<>()).add(pos);
            }
            level.playSound(null, feet, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 1.2F, 0.5F);
            level.playSound(null, feet, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 1.0F, 0.7F);
            Breakthrough.enqueue(level, new ArrayDeque<>(byDepth.values()), List.of(), facing, carved -> finish(level, player, room));
            return true;
        }
        return false;
    }

    /** La salle est ouverte : on l'habille, puis l'arche au fond, et sa jumelle la ou cela vaut le voyage. */
    private static void finish(ServerLevel level, ServerPlayer player, Geode.Room room) {
        Geode.dress(level, room, room.floor().distManhattan(room.niche()) >= 5 ? 4 : 2, 5);
        BlockPos centre = room.niche();
        ArcPortals.Placement here = new ArcPortals.Placement(centre, room.back().getOpposite());
        if (!ArcPortals.fitsFront(level, here.anchor(), here.facing())) {
            LOGGER.info("Chambre d'Aurore : ouverte en {}, un minerai tient la niche, pas d'arche", centre);
            return;
        }
        Twin twin = twinFor(level, player, centre);
        if (twin == null) {
            LOGGER.info("Chambre d'Aurore : ouverte en {} mais aucune jumelle possible", centre);
            return;
        }
        AuroreCaves.placePair(level, here, twin.place());
        BlockPos anchor = twin.place().anchor();
        int distance = (int) Math.round(Math.sqrt(centre.distSqr(anchor)));
        net.minecraft.network.chat.MutableComponent line = switch (twin.kind()) {
            case VEIN -> Component.translatable("mine.emeraldweapons.aurore.chamber.vein",
                    Component.translatable(twin.arcencium() ? "weather.emeraldweapons.vein.arcencium"
                            : "weather.emeraldweapons.vein.diamond"), distance);
            case CAVE -> Component.translatable("mine.emeraldweapons.aurore.chamber.cave", distance);
            default -> Component.translatable("mine.emeraldweapons.aurore.chamber.surface",
                    anchor.getY() - centre.getY());
        };
        player.sendSystemMessage(line.withStyle(style -> style.withColor(0x9CE8FF)));
        LOGGER.info("Chambre d'Aurore : {} -> {} ({}, {} blocs)", centre, anchor, twin.kind(), distance);
    }

    private enum Kind { VEIN, CAVE, SURFACE }

    private record Twin(ArcPortals.Placement place, Kind kind, boolean arcencium) {
    }

    /** Ou la jumelle se leve : le filon designe, une grotte, le jour. */
    @Nullable
    private static Twin twinFor(ServerLevel level, ServerPlayer player, BlockPos centre) {
        BlockPos vein = WeatherEffects.guidedVein(player);
        if (vein != null) {
            ArcPortals.Placement pocket = roomFacing(level, vein, centre);
            if (pocket != null) {
                return new Twin(pocket, Kind.VEIN, level.getBlockState(vein).is(ModBlocks.ARCENCIUM_ORE.get()));
            }
        }
        BlockPos cave = AuroreCaves.bestCave(level, centre);
        ArcPortals.Placement inCave = cave == null || cave.distSqr(centre) <= 20.0 * 20.0 ? null
                : ArcPortals.nearest(level, cave, 3, 2, centre);
        if (inCave != null) {
            return new Twin(inCave, Kind.CAVE, false);
        }
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, centre);
        ArcPortals.Placement day = top.getY() <= centre.getY() + 8 ? null : ArcPortals.nearest(level, top, 3, 2, null);
        if (day != null) {
            return new Twin(day, Kind.SURFACE, false);
        }
        return null;
    }

    /**
     * LA SALLE DU FILON : le minerai dans un mur, l'arche dans le mur d'en face. Du cote qui regarde la
     * chambre en premier. Tout ce qu'elle emporte doit etre de la roche : on ne perce jamais une base ni un
     * lac. Le minerai lui-meme reste en place -- on arrive devant, on ne le vole pas.
     */
    @Nullable
    private static ArcPortals.Placement roomFacing(ServerLevel level, BlockPos vein, BlockPos from) {
        for (int[] size : VEIN_SIZES) {
            for (Direction side : ArcPortals.facings(vein, from)) {
                BlockPos floor = vein.relative(side, size[0] + 1).below();
                // jamais dans la chambre qu'on vient d'ouvrir : deux salles qui se touchent n'ont pas besoin d'arche
                if (Underground.flat(floor, from) < size[0] + 14.0 && Math.abs(floor.getY() - from.getY()) < 10) {
                    continue;
                }
                Geode.Room room = Geode.plan(floor, side, size[0], size[1], level.random);
                if (room.cells().contains(vein) || !Geode.fits(level, room.cells())) {
                    continue;
                }
                Geode.carveNow(level, room);
                Geode.dress(level, room, 2, 2);
                ArcPortals.Placement place = new ArcPortals.Placement(room.niche(), side.getOpposite());
                if (ArcPortals.fitsFront(level, place.anchor(), place.facing())) {
                    return place;
                }
            }
        }
        return null;
    }
}
