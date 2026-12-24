package com.emerald.guide;

import com.emerald.game.Finale;
import com.emerald.game.ArenaTheme;
import com.emerald.game.GameManager;
import com.emerald.game.GameState;
import com.emerald.game.ModeSwitch;
import com.emerald.game.SanctuarySeals;
import com.emerald.item.GearRarity;
import com.emerald.item.ModItems;
import com.emerald.item.Stash;
import com.emerald.item.Upgrade;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.specialization.Specialization;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * QUE FAIRE MAINTENANT ? (cahier §126)
 *
 * « Il faut partir du principe qu'un utilisateur ne connait rien. Quand il a pris le premier portail, il doit savoir ce qu'il
 * doit faire, ou il doit aller. » Haven le disait deja (HavenJourney) ; dans la partie, plus rien. Toutes les secondes, on
 * relit l'etat du monde et du joueur, et l'on en tire UNE chose a faire -- jamais une liste --, dans l'ordre ou elles servent.
 * Rien n'est retenu : l'objectif se DEDUIT, il ne peut donc ni se perdre ni mentir apres une mort ou une reprise.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class Objectives {
    private static final int EVERY = 20;
    /** Le temps, en tiques de partie, ou l'atelier passe avant la route : huit minutes. */
    private static final long WORKSHOP_TIME = 8 * 60 * 20;
    /** A cette distance du sanctuaire, on parle de ce qu'il y a dedans. */
    private static final double NEAR = 85.0;
    private static final Map<UUID, ObjectivePayload> SENT = new HashMap<>();

    private Objectives() {
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % EVERY == 0) {
            ObjectivePayload now = of(player);
            if (!now.equals(SENT.put(player.getUUID(), now))) {
                PacketDistributor.sendToPlayer(player, now);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
    }

    private static ObjectivePayload make(String key, BlockPos target, float progress, Object[] title, Object... detail) {
        return new ObjectivePayload(key, Component.translatable("goal.emeraldweapons." + key, title),
                Component.translatable("goal.emeraldweapons." + key + ".how", detail), target == null ? 0L : target.asLong(), progress);
    }

    private static final Object[] PLAIN = {};

    /** L'objectif de ce joueur, d'apres le monde tel qu'il est. */
    public static ObjectivePayload of(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (!ModeSwitch.enabled() || !level.dimension().equals(Level.OVERWORLD) || player.isSpectator()) {
            return ObjectivePayload.NONE;
        }
        GameState state = GameState.get(level);
        return switch (state.status()) {
            case LOBBY -> state.isPrepared() && !state.village().equals(BlockPos.ZERO)
                    ? make("lame", state.village(), -1, PLAIN) : ObjectivePayload.NONE;
            case PROLOGUE -> make("village", null, -1, PLAIN);
            case RUNNING -> running(player, level, state);
            case WON -> make("victoire", null, -1, PLAIN);
            case LOST -> ObjectivePayload.NONE;
        };
    }

    private static ObjectivePayload running(ServerPlayer player, ServerLevel level, GameState state) {
        BlockPos finale = state.finale();
        if (finale != null && !finale.equals(BlockPos.ZERO)) {
            // le but dit CE QU'ON VOIT au loin ; dans l'arene, ce que le sol y fait (cahier §133)
            ArenaTheme theme = ArenaTheme.of(state.finaleBoss());
            return flat(player, finale) > 70
                    ? make("arene", finale, -1, new Object[]{Component.translatable(theme.key("sign"))})
                    : make("boss", null, -1, PLAIN, Component.translatable(theme.key("danger")));
        }
        // pres de l'atelier, au debut : les trois gestes, un par un, tant qu'on a de quoi les faire
        BlockPos workshop = state.workshop().equals(BlockPos.ZERO) ? state.village() : state.workshop();
        if (state.anchorsActive() == 0 && state.elapsed(level) < WORKSHOP_TIME && flat(player, workshop) < 220) {
            List<net.minecraft.world.item.ItemStack> all = Stash.everything(player);
            if (all.stream().noneMatch(s -> Upgrade.of(s) >= 1) && Stash.count(player, ModItems.FORGE_STONE.get()) > 0) {
                return make("forge", workshop, -1, PLAIN);
            }
            if (Specialization.level(player) == 0 && Stash.count(player, ModItems.ARCENCIUM_FEATHER.get()) >= Specialization.COST[1]) {
                return make("autel", workshop, -1, PLAIN);
            }
            if (Stash.count(player, ModItems.FATE_SHARD.get()) >= GearRarity.pityPerDraw()) {
                return make("etabli", workshop, -1, PLAIN);
            }
        }
        BlockPos anchor = null;
        for (BlockPos pos : state.anchors()) {
            if (!state.isActivated(pos) && (anchor == null || flat(player, pos) < flat(player, anchor))) {
                anchor = pos;
            }
        }
        if (anchor == null) {
            return ObjectivePayload.NONE;
        }
        if (GameManager.besieged(anchor)) {
            return make("tenir", anchor, -1, PLAIN);
        }
        int need = GameManager.anchorCost(state);
        int have = Math.min(need, Stash.count(player, ModItems.ARCENCIUM_INGOT.get()));
        if (flat(player, anchor) > NEAR) {
            return have < need ? make("lingots", anchor, have / (float) need, new Object[]{have, need}, need)
                    : make("sanctuaire", anchor, -1, PLAIN);
        }
        int total = state.sealsOf(anchor).size();
        int asleep = SanctuarySeals.remaining(level, anchor);
        if (asleep > 0) {
            total = Math.max(total, asleep);
            return make("sceaux", null, (total - asleep) / (float) total, new Object[]{total - asleep, total});
        }
        return have < need ? make("lingots", null, have / (float) need, new Object[]{have, need}, need) : make("ancre", anchor, -1, PLAIN, need);
    }

    private static double flat(ServerPlayer player, BlockPos pos) {
        return Math.hypot(player.getX() - pos.getX(), player.getZ() - pos.getZ());
    }
}
