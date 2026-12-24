package com.emerald.game;

import com.emerald.guide.ContractPayload;
import com.emerald.guide.ObjectivePayload;
import com.emerald.item.ModItems;
import com.emerald.item.Stash;
import com.emerald.main.EmeraldWeaponsMod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * LES CONTRATS (cahier §131) : un petit objectif FACULTATIF a la fois, commun a l'equipe, pendant la partie. Rien a accepter,
 * rien a perdre : la recompense est affichee des le depart, chacun la recoit, et un contrat qui ne plait pas laisse sa place
 * au bout d'un quart d'heure. Aucun pendant un siege d'ancre ni une fois l'arene du boss levee : la, on a mieux a faire.
 *
 * Tout vit dans GameState.contract() : une partie reprise retrouve son contrat ou il en etait.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class Contracts {

    /** Ce qu'on demande, combien, et ce que cela rapporte ; les deux montent avec les ancres tenues. */
    public enum Kind {
        CHASSE(12, 4, ModItems.FORGE_STONE, 2, 1),
        LOIN(6, 2, ModItems.FATE_SHARD, 2, 1),
        SERIE(12, 4, ModItems.ARCENCIUM_FEATHER, 3, 2),
        FILON(5, 1, ModItems.ARCENCIUM_INGOT, 4, 2),
        ECLAIREUR(1, 0, ModItems.FATE_SHARD, 2, 1),
        FORGE(1, 0, ModItems.FORGE_STONE, 3, 0);

        private final int goal;
        private final int goalMore;
        private final Supplier<? extends Item> item;
        private final int pay;
        private final int payMore;

        Kind(int goal, int goalMore, Supplier<? extends Item> item, int pay, int payMore) {
            this.goal = goal;
            this.goalMore = goalMore;
            this.item = item;
            this.pay = pay;
            this.payMore = payMore;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public int goal(int anchors) {
            return this.goal + this.goalMore * Math.min(3, anchors);
        }

        public ItemStack reward(int anchors) {
            return new ItemStack(this.item.get(), this.pay + this.payMore * Math.min(3, anchors));
        }

        static Kind of(String id) {
            for (Kind kind : values()) {
                if (kind.id().equals(id)) {
                    return kind;
                }
            }
            return null;
        }
    }

    private static final int EVERY = 20;
    /** Le premier laisse le temps de s'equiper ; ensuite, on souffle entre deux. En tiques de partie. */
    static final long FIRST = 5 * 60 * 20;
    static final long REST = 5 * 60 * 10;
    static final long LIFE = 15 * 60 * 20;
    /** « Contrat rempli » reste sous les yeux six secondes. */
    private static final int CHEER = 120;
    /** « Loin » : a cette distance du tireur, quelle que soit l'arme. */
    private static final double FAR = 10.0;
    private static final double REACHED = 14.0;

    private static final Map<UUID, ObjectivePayload> SENT = new HashMap<>();

    private Contracts() {
    }

    // ------------------------------------------------------------ l'etat

    public static Kind current(GameState state) {
        return Kind.of(state.contract().getString("Kind"));
    }

    public static int count(GameState state) {
        return state.contract().getInt("Count");
    }

    public static int done(GameState state) {
        return state.contract().getInt("Done");
    }

    private static boolean busy(GameState state) {
        return !state.finale().equals(BlockPos.ZERO) || state.anchors().stream().anyMatch(GameManager::besieged);
    }

    // ------------------------------------------------------------ le temps

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || level.getGameTime() % EVERY != 0) {
            return;
        }
        GameState state = GameState.get(level);
        if (state.status() == GameState.Status.RUNNING && !state.paused()) {
            advance(level, state, level.players());
        }
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            ContractPayload now = player.serverLevel() == level && !player.isSpectator() ? payload(level, state) : ContractPayload.NONE;
            ObjectivePayload before = SENT.put(player.getUUID(), now.body());
            if (!now.body().equals(before == null ? ObjectivePayload.NONE : before)) {
                PacketDistributor.sendToPlayer(player, now);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
    }

    static void advance(ServerLevel level, GameState state, List<ServerPlayer> players) {
        CompoundTag tag = state.contract();
        long now = state.elapsed(level);
        Kind kind = current(state);
        if (kind != null) {
            if (!state.finale().equals(BlockPos.ZERO) || now >= tag.getLong("Until")) {
                drop(state, now + 20 * 30);
            } else if (kind == Kind.ECLAIREUR) {
                BlockPos to = BlockPos.of(tag.getLong("Target"));
                if (players.stream().anyMatch(p -> !p.isSpectator() && Math.hypot(p.getX() - to.getX(), p.getZ() - to.getZ()) < REACHED)) {
                    progress(level, state, players, 1);
                }
            }
            return;
        }
        if (!tag.contains("Next")) {
            drop(state, FIRST);
        } else if (now >= tag.getLong("Next") && !players.isEmpty() && !busy(state)) {
            offer(level, state, draw(level.random, state, players), players);
        }
    }

    private static void drop(GameState state, long next) {
        state.contract().putString("Kind", "");
        state.contract().putLong("Next", next);
        state.setDirty();
    }

    /** Jamais deux fois le meme de suite ; la Forge, seulement si quelqu'un porte de quoi s'en servir. */
    static Kind draw(RandomSource random, GameState state, List<ServerPlayer> players) {
        List<Kind> pool = new ArrayList<>(List.of(Kind.values()));
        pool.remove(Kind.of(state.contract().getString("Last")));
        if (players.stream().noneMatch(p -> Stash.count(p, ModItems.FORGE_STONE.get()) > 0)) {
            pool.remove(Kind.FORGE);
        }
        return pool.get(random.nextInt(pool.size()));
    }

    public static void offer(ServerLevel level, GameState state, Kind kind, List<ServerPlayer> players) {
        CompoundTag tag = state.contract();
        int anchors = state.anchorsActive();
        tag.putString("Kind", kind.id());
        tag.putString("Last", kind.id());
        tag.putInt("Count", 0);
        tag.putInt("Goal", kind.goal(anchors));
        tag.putInt("Rank", anchors);
        tag.putLong("Until", state.elapsed(level) + LIFE);
        tag.putLong("Target", kind == Kind.ECLAIREUR && !players.isEmpty()
                ? place(level, state, players.get(level.random.nextInt(players.size()))).asLong() : 0L);
        state.setDirty();
    }

    /** Le point a reconnaitre : sur le chemin du prochain sanctuaire quand il y en a un loin devant, et jamais dans la Maree. */
    static BlockPos place(ServerLevel level, GameState state, ServerPlayer from) {
        double angle = level.random.nextDouble() * Math.PI * 2;
        double best = Double.MAX_VALUE;
        for (BlockPos anchor : state.anchors()) {
            double far = Math.hypot(anchor.getX() - from.getX(), anchor.getZ() - from.getZ());
            if (!state.isActivated(anchor) && far > 350 && far < best) {
                best = far;
                angle = Math.atan2(anchor.getZ() - from.getZ(), anchor.getX() - from.getX()) + (level.random.nextDouble() - 0.5) * 1.6;
            }
        }
        double reach = 220 + level.random.nextInt(80);
        double x = from.getX() + Math.cos(angle) * reach;
        double z = from.getZ() + Math.sin(angle) * reach;
        BlockPos heart = state.village();
        double out = Math.hypot(x - heart.getX(), z - heart.getZ());
        int tide = PrismaticTide.radius(level);         // -1 tant qu'elle dort, et toujours en monde ouvert
        double room = tide * 0.8;
        if (tide > 0 && out > room) {
            x = heart.getX() + (x - heart.getX()) * room / out;
            z = heart.getZ() + (z - heart.getZ()) * room / out;
        }
        return BlockPos.containing(x, level.getSeaLevel(), z);
    }

    // ------------------------------------------------------------ ce qui fait avancer

    private static GameState playing(Level at, Kind... kinds) {
        if (!(at instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)) {
            return null;
        }
        GameState state = GameState.get(level);
        // LE NUL D'ABORD : entre deux contrats il n'y a pas de sorte en cours, et List.of(...).contains(null)
        // leve une exception -- le premier monstre tue des cinq premieres minutes fermait le jeu.
        Kind now = current(state);
        return now != null && state.status() == GameState.Status.RUNNING && List.of(kinds).contains(now) ? state : null;
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        GameState state = playing(dead.level(), Kind.CHASSE, Kind.LOIN, Kind.SERIE);
        if (state == null) {
            return;
        }
        ServerLevel level = (ServerLevel) dead.level();
        if (dead instanceof ServerPlayer) {
            if (current(state) == Kind.SERIE) {
                state.contract().putInt("Count", 0);        // la serie repart, le contrat reste
                state.setDirty();
            }
        } else if (dead instanceof Enemy && dead.getKillCredit() instanceof ServerPlayer killer
                && (current(state) != Kind.LOIN || killer.distanceTo(dead) >= FAR)) {
            progress(level, state, level.players(), 1);
        }
    }

    /** Le BRUT qui tombe, et non le bloc casse : un minerai repose au sol ne compterait pas deux fois. */
    @SubscribeEvent
    public static void onOre(BlockDropsEvent event) {
        GameState state = playing(event.getLevel(), Kind.FILON);
        if (state != null && event.getBreaker() instanceof ServerPlayer
                && event.getDrops().stream().anyMatch(drop -> drop.getItem().is(ModItems.RAW_ARCENCIUM.get()))) {
            progress(event.getLevel(), state, event.getLevel().players(), 1);
        }
    }

    /** La Forge vient de reussir (ArcenciumForgeMenu). */
    public static void forged(Level at) {
        GameState state = playing(at, Kind.FORGE);
        if (state != null) {
            progress((ServerLevel) at, state, ((ServerLevel) at).players(), 1);
        }
    }

    static void progress(ServerLevel level, GameState state, List<ServerPlayer> players, int by) {
        CompoundTag tag = state.contract();
        Kind kind = current(state);
        int count = tag.getInt("Count") + by;
        tag.putInt("Count", count);
        state.setDirty();
        if (count < tag.getInt("Goal")) {
            return;
        }
        tag.putInt("Done", tag.getInt("Done") + 1);
        tag.putLong("Cheer", level.getGameTime() + CHEER);
        drop(state, state.elapsed(level) + REST);
        for (ServerPlayer player : players) {
            pay(player, kind, tag.getInt("Rank"));
        }
    }

    static void pay(ServerPlayer player, Kind kind, int rank) {
        ItemStack reward = kind.reward(rank);
        if (!player.getInventory().add(reward)) {
            player.drop(reward, false);
        }
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
    }

    // ------------------------------------------------------------ ce qu'on voit

    static ContractPayload payload(ServerLevel level, GameState state) {
        CompoundTag tag = state.contract();
        if (state.status() != GameState.Status.RUNNING) {
            return ContractPayload.NONE;
        }
        Kind kind = current(state);
        if (kind == null) {
            Kind last = Kind.of(tag.getString("Last"));
            return last != null && level.getGameTime() < tag.getLong("Cheer")
                    ? new ContractPayload(new ObjectivePayload("rempli", Component.translatable("contract.emeraldweapons.rempli"),
                    Component.empty(), 0L, 1.0F), last.reward(tag.getInt("Rank"))) : ContractPayload.NONE;
        }
        int goal = tag.getInt("Goal");
        return show(kind, tag.getInt("Count"), goal, tag.getLong("Target"), kind.reward(tag.getInt("Rank")));
    }

    public static ContractPayload show(Kind kind, int count, int goal, long target, ItemStack reward) {
        String key = "contract.emeraldweapons." + kind.id();
        return new ContractPayload(new ObjectivePayload(kind.id(), Component.translatable(key, count, goal), Component.translatable(key + ".how"),
                target, goal > 1 ? count / (float) goal : -1.0F), reward);
    }
}
