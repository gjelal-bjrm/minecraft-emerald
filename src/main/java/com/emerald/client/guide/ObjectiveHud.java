package com.emerald.client.guide;

import com.emerald.guide.ContractPayload;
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

    /** LE CONTRAT (cahier §131), sous l'objectif et en violet : facultatif, donc plus discret, et jamais ouvert en meme temps que lui. */
    private static final int VIOLET = 0xFFC79BFF;
    private static final int GREEN = 0xFF78E8AE;
    private static ContractPayload contract = ContractPayload.NONE;
    /** Le temps de lecture qui reste : il ne court que quand l'explication est visible. */
    private static float reading;
    private static float contractSlide;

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

    public static void accept(ContractPayload payload) {
        String key = payload.body().key();
        Minecraft mc = Minecraft.getInstance();
        if (!key.equals(contract.body().key()) && !key.isEmpty()) {
            reading = key.equals("rempli") ? 0.0F : OPEN_TICKS;
            contractSlide = 0.0F;
            if (mc.player != null && !key.equals("rempli")) {
                mc.player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.7F, 0.9F);
            }
        }
        contract = payload;
    }

    public static String contractKey() {
        return contract.body().key();
    }

    /** Un contrat est affiche : c'est le moment d'expliquer, une fois, ce que c'est. */
    public static boolean contracted() {
        return !contractKey().isEmpty();
    }

    public static ObjectivePayload current() {
        return now;
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) {
            return;
        }
        int y = (int) (g.guiHeight() * 0.40F);
        boolean open = !now.key().isEmpty() && mc.level.getGameTime() - changed < OPEN_TICKS && !now.detail().getString().isEmpty();
        if (!now.key().isEmpty()) {
            y += objective(g, mc, delta, y, open) + 3;
        }
        if (contracted()) {
            contract(g, mc, delta, y, open);
        }
    }

    private static void contract(GuiGraphics g, Minecraft mc, DeltaTracker delta, int y, boolean covered) {
        ObjectivePayload body = contract.body();
        contractSlide = Math.min(1.0F, contractSlide + delta.getRealtimeDeltaTicks() * 0.09F);
        float ease = 1.0F - (1.0F - contractSlide) * (1.0F - contractSlide);
        boolean done = body.key().equals("rempli");
        boolean open = !covered && reading > 0.0F;
        if (open && mc.screen == null) {
            reading -= delta.getRealtimeDeltaTicks();
        }
        int color = done ? GREEN : VIOLET;
        Font font = mc.font;
        // la recompense garde sa place a droite : le texte s'arrete avant elle
        List<FormattedCharSequence> title = font.split(body.title(), WIDTH - 46);
        List<FormattedCharSequence> detail = open ? font.split(body.detail(), WIDTH - 12) : List.of();
        boolean bar = body.progress() >= 0 && !done;
        int height = Math.max(22, 8 + 10 * title.size() + (body.target() != 0L ? 11 : 0) + (bar ? 7 : 0)) + (open ? 4 + 10 * detail.size() : 0);
        int x = Math.round(-WIDTH * (1.0F - ease));
        g.fill(x, y, x + WIDTH, y + height, open || done ? 0xC0101018 : 0x90101018);
        g.fill(x, y, x + 2, y + height, color);
        g.renderItem(contract.reward(), x + WIDTH - 21, y + 3);
        g.renderItemDecorations(font, contract.reward(), x + WIDTH - 21, y + 3);
        int line = y + (title.size() == 1 && !bar && body.target() == 0L ? 7 : 5);
        diamond(g, x + 11, line + 3, color);
        for (FormattedCharSequence row : title) {
            g.drawString(font, row, x + 20, line, done ? GREEN : 0xFFE6DDF5, true);
            line += 10;
        }
        if (bar) {
            g.fill(x + 20, line + 1, x + WIDTH - 28, line + 4, 0xFF2A2A36);
            g.fill(x + 20, line + 1, x + 20 + Math.round((WIDTH - 48) * Mth.clamp(body.progress(), 0, 1)), line + 4, color);
            line += 7;
        }
        if (body.target() != 0L) {
            way(g, mc, delta, body.target(), x, line);
            line += 11;
        }
        if (open) {
            line = Math.max(line, y + 20) + 3;
            for (FormattedCharSequence row : detail) {
                g.drawString(font, row, x + 8, line, 0xFFC6C8D4, true);
                line += 10;
            }
        }
    }

    private static void way(GuiGraphics g, Minecraft mc, DeltaTracker delta, long target, int x, int line) {
        BlockPos to = BlockPos.of(target);
        double dx = to.getX() + 0.5 - mc.player.getX();
        double dz = to.getZ() + 0.5 - mc.player.getZ();
        float turn = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getViewYRot(delta.getGameTimeDeltaPartialTick(true)));
        arrow(g, x + 24, line + 4, turn);
        g.drawString(mc.font, Component.translatable("goal.emeraldweapons.distance", (int) Math.hypot(dx, dz)), x + 33, line + 1, 0xFF9CE8FF, true);
    }

    /** Dessine l'objectif et rend sa hauteur. */
    private static int objective(GuiGraphics g, Minecraft mc, DeltaTracker delta, int y, boolean open) {
        slide = Math.min(1.0F, slide + delta.getRealtimeDeltaTicks() * 0.09F);
        float ease = 1.0F - (1.0F - slide) * (1.0F - slide);
        Font font = mc.font;
        List<FormattedCharSequence> title = font.split(now.title(), WIDTH - 26);
        List<FormattedCharSequence> detail = open ? font.split(now.detail(), WIDTH - 12) : List.of();
        int height = 8 + 10 * title.size() + (now.target() != 0L ? 11 : 0) + (now.progress() >= 0 ? 7 : 0) + (open ? 4 + 10 * detail.size() : 0);
        int x = Math.round(-WIDTH * (1.0F - ease));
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
            way(g, mc, delta, now.target(), x, line);
            line += 11;
        }
        if (open) {
            line += 3;
            for (FormattedCharSequence row : detail) {
                g.drawString(font, row, x + 8, line, 0xFFC6C8D4, true);
                line += 10;
            }
        }
        return height;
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
            contract = ContractPayload.NONE;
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
