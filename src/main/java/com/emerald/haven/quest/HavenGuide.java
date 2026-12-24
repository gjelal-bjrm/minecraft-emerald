package com.emerald.haven.quest;

import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.haven.Haven;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * « Y ALLER » (cahier §129) : les six heros sont aux quatre coins de la ville, et rien ne disait
 * ou. Dans l'agenda, chaque heros a son bouton : la deuxieme barre donne alors la distance et la
 * direction, et une colonne de lumiere marque sa place, comme les reperes des quetes. Le guide
 * s'arrete quand on arrive, quand on lui parle, ou quand on accepte une quete.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class HavenGuide {

    /** On est arrive : a tant de blocs du heros. */
    public static final double ARRIVED = 6.0;

    private static final Map<UUID, HavenHero> TARGETS = new HashMap<>();

    private HavenGuide() {
    }

    /** Le heros vers qui ce joueur se fait guider, ou null. */
    @Nullable
    public static HavenHero target(UUID player) {
        return TARGETS.get(player);
    }

    /** Le bouton de l'agenda. Une quete en cours garde ses reperes : on le dit, et on ne guide pas. */
    public static void start(ServerPlayer player, HavenHero hero) {
        if (HavenQuests.runOf(player.getUUID()) != null) {
            player.displayClientMessage(Component.translatable("game.emeraldweapons.haven.quete.refus.occupe",
                    HavenQuests.runOf(player.getUUID()).quest.title()).withStyle(ChatFormatting.GRAY), true);
            return;
        }
        if (!(player.level() instanceof ServerLevel level) || !Haven.is(level) || HavenNpcs.where(level, hero) == null) {
            return;
        }
        TARGETS.put(player.getUUID(), hero);
        player.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.7F, 1.3F);
        tick(player);
    }

    /** Un passage du guide (HavenJourney.update) : le repere, et l'arrivee. */
    public static void tick(ServerPlayer player) {
        HavenHero hero = TARGETS.get(player.getUUID());
        if (hero == null || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 at = Haven.is(level) ? HavenNpcs.where(level, hero) : null;
        if (at == null) {
            stop(player);
            return;
        }
        if (player.position().distanceTo(at) <= ARRIVED) {
            stop(player);
            player.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.7F, 1.5F);
            return;
        }
        QuestMarkers.show(List.of(player), List.of(QuestMarkers.beacon(at, QuestMarkers.WHITE)));
    }

    /** On lui parle : on y est. */
    static void reached(ServerPlayer player, HavenHero hero) {
        if (TARGETS.get(player.getUUID()) == hero) {
            stop(player);
        }
    }

    /** Plus de guide pour ce joueur. */
    public static void stop(ServerPlayer player) {
        if (TARGETS.remove(player.getUUID()) != null) {
            QuestMarkers.clear(List.of(player));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        TARGETS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TARGETS.clear();
    }
}
