package com.emerald.client.guide;

import com.emerald.guide.ObjectivePayload;
import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.List;

/**
 * L'OBJECTIF, a gauche, a mi-hauteur (cahier §126) : une ligne, sa distance, et une fleche qui tourne avec le regard. Quand il
 * change, il s'ouvre et dit COMMENT s'y prendre, une douzaine de secondes, puis se replie : on a lu, on joue. Le Guide
 * le redit en entier, en tete de sa premiere page.
 */
public final class ObjectiveHud {
    private static final int WIDTH = 168;
    private static final int OPEN_TICKS = 260;
    private static final int GOLD = 0xFFFFD24A;

    private static ObjectivePayload now = ObjectivePayload.NONE;
    private static long changed;
    private static float slide;

    private ObjectiveHud() {
    }

    public static void accept(ObjectivePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (!payload.key().equals(now.key()) && !payload.key().isEmpty() && mc.level != null) {
            changed = mc.level.getGameTime();
            slide = 0.0F;
            if (mc.player != null) {
                mc.player.playSound(SoundEvents.UI_TOAST_IN, 0.7F, 1.1F);
            }
        }
        now = payload;
    }

    public static ObjectivePayload current() {
        return now;
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (now.key().isEmpty() || mc.player == null || mc.level == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) {
            return;
        }
        slide = Math.min(1.0F, slide + delta.getRealtimeDeltaTicks() * 0.09F);
        float ease = 1.0F - (1.0F - slide) * (1.0F - slide);
        boolean open = mc.level.getGameTime() - changed < OPEN_TICKS;
        Font font = mc.font;
        List<FormattedCharSequence> title = font.split(now.title(), WIDTH - 26);
        List<FormattedCharSequence> detail = open ? font.split(now.detail(), WIDTH - 12) : List.of();
        int height = 8 + 10 * title.size() + (now.target() != 0L ? 11 : 0) + (now.progress() >= 0 ? 7 : 0) + (open ? 4 + 10 * detail.size() : 0);
        int x = Math.round(-WIDTH * (1.0F - ease));
        int y = (int) (g.guiHeight() * 0.40F);
        g.fill(x, y, x + WIDTH, y + height, open ? 0xC0101018 : 0x90101018);
        g.fill(x, y, x + 2, y + height, GOLD);
        if (open) {
            g.fill(x + 2, y, x + WIDTH, y + 1, 0x60FFD24A);
        }
        int line = y + 5;
        diamond(g, x + 11, line + 3, GOLD);
        for (FormattedCharSequence row : title) {
            g.drawString(font, row, x + 20, line, 0xFFFFFFFF, true);
            line += 10;
        }
        if (now.progress() >= 0) {
            g.fill(x + 20, line + 1, x + WIDTH - 8, line + 4, 0xFF2A2A36);
            g.fill(x + 20, line + 1, x + 20 + Math.round((WIDTH - 28) * Mth.clamp(now.progress(), 0, 1)), line + 4, GOLD);
            line += 7;
        }
        if (now.target() != 0L) {
            BlockPos to = BlockPos.of(now.target());
            double dx = to.getX() + 0.5 - mc.player.getX();
            double dz = to.getZ() + 0.5 - mc.player.getZ();
            float turn = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getViewYRot(delta.getGameTimeDeltaPartialTick(true)));
            arrow(g, x + 24, line + 4, turn);
            g.drawString(font, Component.translatable("goal.emeraldweapons.distance", (int) Math.hypot(dx, dz)), x + 33, line + 1, 0xFF9CE8FF, true);
            line += 11;
        }
        if (open) {
            line += 3;
            for (FormattedCharSequence row : detail) {
                g.drawString(font, row, x + 8, line, 0xFFC6C8D4, true);
                line += 10;
            }
        }
    }

    private static void diamond(GuiGraphics g, int x, int y, int color) {
        for (int i = -3; i <= 3; i++) {
            int w = 3 - Math.abs(i);
            g.fill(x - w, y + i, x + w + 1, y + i + 1, color);
        }
    }

    /** Une fleche qui montre ou aller par rapport au regard : vers le haut, c'est droit devant. */
    private static void arrow(GuiGraphics g, int x, int y, float turn) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(turn));
        for (int i = 0; i < 4; i++) {
            g.fill(-i, -4 + i, i + 1, -3 + i, 0xFF9CE8FF);
        }
        g.fill(-1, 0, 2, 4, 0xFF9CE8FF);
        g.pose().popPose();
    }

    @EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            now = ObjectivePayload.NONE;
        }
    }

    @EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void onLayers(RegisterGuiLayersEvent event) {
            event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "objective"), ObjectiveHud::render);
        }
    }
}
