package com.emerald.game;

import com.emerald.item.ModItems;
import com.emerald.main.EmeraldWeaponsMod;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * LE BILAN D'UNE PARTIE (cahier §127). Une partie finie disait « VICTOIRE » ou « DEFAITE », puis plus rien : ni ce qu'on
 * avait fait, ni ce qu'on gardait, ni ce qui change la fois d'apres. Quelques lignes, une seule fois, a la fin.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class GameReport {

    /** Les Eclats du Destin de la victoire, par palier. */
    private static final int SHARDS = 3;

    private GameReport() {
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level) || level != level.getServer().overworld()) {
            return;
        }
        GameState state = GameState.get(level);
        if (state.status() != GameState.Status.RUNNING) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            if (!player.isFakePlayer()) {
                state.countDeath();
            }
        } else if (event.getEntity() instanceof Enemy && event.getEntity().getKillCredit() instanceof ServerPlayer) {
            state.countKill();
        }
    }

    /**
     * A appeler une fois, a la fin d'un Defi ou d'un cycle : le bilan, la recompense, et ce qui vient ensuite.
     *
     * @param won le boss est tombe
     */
    static void close(ServerLevel level, boolean won) {
        GameState state = GameState.get(level);
        boolean defi = state.timed();
        long ticks = state.elapsed(level);
        int rank = state.rank();
        boolean best = won && defi && state.record(ticks);
        MutableComponent title = Component.translatable(defi ? "game.emeraldweapons.report.defi" : "game.emeraldweapons.report.cycle",
                defi ? rank : state.cycle()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        MutableComponent facts = Component.translatable("game.emeraldweapons.report.facts", state.anchorsActive(), state.kills(), state.deaths())
                .withStyle(ChatFormatting.WHITE);
        MutableComponent time = !defi ? null : (won ? Component.translatable(best ? "game.emeraldweapons.report.best" : "game.emeraldweapons.report.time",
                clock(ticks), clock(state.bestTicks())) : Component.translatable("game.emeraldweapons.report.timeout")).withStyle(ChatFormatting.WHITE);
        int shards = won ? SHARDS * rank : 0;
        if (won && defi) {
            state.raiseRank();
        }
        MutableComponent next;
        if (!defi) {
            next = Component.translatable("game.emeraldweapons.report.next_cycle");
        } else if (!won) {
            next = Component.translatable("game.emeraldweapons.report.kept");
        } else if (state.rank() > rank) {
            next = Component.translatable("game.emeraldweapons.report.next_rank", state.rank(), percent(state.toughness()), percent(state.fury()));
        } else {
            next = Component.translatable("game.emeraldweapons.report.top");
        }
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(title);
            player.sendSystemMessage(facts);
            if (Contracts.done(state) > 0) {
                player.sendSystemMessage(Component.translatable("game.emeraldweapons.report.contracts", Contracts.done(state))
                        .withStyle(ChatFormatting.WHITE));
            }
            if (time != null) {
                player.sendSystemMessage(time);
            }
            if (shards > 0) {
                ItemStack reward = new ItemStack(ModItems.FATE_SHARD.get(), shards);
                player.sendSystemMessage(Component.translatable("game.emeraldweapons.report.reward", shards, reward.getHoverName())
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                if (!player.getInventory().add(reward)) {
                    player.drop(reward, false);
                }
            }
            player.sendSystemMessage(next.copy().withStyle(ChatFormatting.AQUA));
        }
    }

    private static int percent(double factor) {
        return (int) Math.round((factor - 1.0) * 100.0);
    }

    static String clock(long ticks) {
        long seconds = Math.max(0L, ticks / 20L);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L);
    }
}
