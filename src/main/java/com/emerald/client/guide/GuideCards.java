package com.emerald.client.guide;

import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.List;

/**
 * UNE FICHE A LA FOIS, a droite, au moment ou elle sert, et UNE SEULE FOIS (cahier §126, GuideBook). Elle reste le temps d'etre
 * lue -- selon sa longueur --, puis s'en va d'elle-meme : rien a fermer. Aucune pendant qu'un ecran est ouvert, ni dans les
 * trois secondes qui suivent la precedente ; et jamais deux d'affilee sous les coups.
 */
public final class GuideCards {
    private static final int WIDTH = 186;
    private static final int GAP = 60;

    private static GuideBook.Entry shown;
    private static int age;
    private static int life;
    private static int wait = 100;
    private static boolean died;

    private GuideCards() {
    }

    public static boolean diedInGame() {
        return died;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            shown = null;
            wait = 100;
            died = false;
            return;
        }
        if (mc.player.isDeadOrDying() && com.emerald.client.GameHudClient.statusOrdinal() == com.emerald.game.GameState.Status.RUNNING.ordinal()) {
            died = true;
        }
        if (shown != null) {
            if (mc.screen == null && ++age > life) {
                shown = null;
                wait = GAP;
            }
            return;
        }
        if (com.emerald.util.PhotoAutomaton.enabled() || --wait > 0 || mc.screen != null || mc.options.hideGui || mc.player.isSpectator() || mc.player.hurtTime > 0 || mc.player.tickCount % 5 != 0) {
            return;
        }
        for (GuideBook.Entry entry : GuideBook.ENTRIES) {
            if (!GuideBook.read(entry.id()) && entry.useful().test(mc.player)) {
                show(entry);
                return;
            }
        }
    }

    public static void show(GuideBook.Entry entry) {
        GuideBook.markRead(entry.id());
        shown = entry;
        age = 0;
        // un lecteur tranquille : une quinzaine de lettres par seconde, et trois secondes pour s'apercevoir de la fiche
        life = Mth.clamp(60 + entry.text().getString().length() * 20 / 15, 140, 380);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1.15F);
        }
    }

    /** Les photos : une page, une fiche ou un objectif d'exemple, tenus a l'ecran. */
    public static void pose(String view) {
        Minecraft mc = Minecraft.getInstance();
        String id = view.substring(view.indexOf('/') + 1);
        if (!view.startsWith("guide") && mc.screen instanceof GuideScreen) {
            mc.setScreen(null);
        }
        if (view.startsWith("guide") && mc.screen == null) {
            GuideScreen.openAt(id);
        } else if (view.startsWith("fiche")) {
            if (shown == null || !shown.id().equals(id)) {
                GuideBook.ENTRIES.stream().filter(e -> e.id().equals(id)).findFirst().ifPresent(GuideCards::show);
            }
            age = 30;
        } else if (view.startsWith("objectif") && mc.player != null && !ObjectiveHud.current().key().equals(id)) {
            ObjectiveHud.accept(new com.emerald.guide.ObjectivePayload(id, Component.translatable("goal.emeraldweapons." + id, 5, 8),
                    Component.translatable("goal.emeraldweapons." + id + ".how", 8), mc.player.blockPosition().offset(300, 0, 210).asLong(), 5 / 8.0F));
        } else if (view.startsWith("contrat") && mc.player != null && !ObjectiveHud.contractKey().equals(id)) {
            // « main:contrat/chasse », et « main:contrat/rempli »
            ObjectiveHud.accept(new com.emerald.guide.ObjectivePayload("lingots", Component.translatable("goal.emeraldweapons.lingots", 5, 8),
                    Component.empty(), mc.player.blockPosition().offset(300, 0, 210).asLong(), 5 / 8.0F));
            for (com.emerald.game.Contracts.Kind kind : com.emerald.game.Contracts.Kind.values()) {
                if (kind.id().equals(id)) {
                    ObjectiveHud.accept(com.emerald.game.Contracts.show(kind, 5 % kind.goal(0), kind.goal(0),
                            id.equals("eclaireur") ? mc.player.blockPosition().offset(-180, 0, 160).asLong() : 0L, kind.reward(0)));
                }
            }
            if (id.equals("rempli")) {
                ObjectiveHud.accept(new com.emerald.guide.ContractPayload(new com.emerald.guide.ObjectivePayload(id,
                        Component.translatable("contract.emeraldweapons.rempli"), Component.empty(), 0L, 1.0F),
                        com.emerald.game.Contracts.Kind.CHASSE.reward(0)));
            }
        }
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (shown == null || mc.options.hideGui || mc.screen != null) {
            return;
        }
        float t = age + delta.getGameTimeDeltaPartialTick(false);
        float in = Mth.clamp(Math.min(t / 8.0F, (life - t) / 8.0F), 0.0F, 1.0F);
        in = 1.0F - (1.0F - in) * (1.0F - in);
        Font font = mc.font;
        List<FormattedCharSequence> text = font.split(shown.text(), WIDTH - 16);
        Component foot = Component.translatable("guide.emeraldweapons.foot", GuideScreen.KEY.getTranslatedKeyMessage());
        int height = 26 + 10 * text.size() + 14;
        int x = g.guiWidth() - Math.round((WIDTH + 4) * in);
        int y = Math.max(4, (int) (g.guiHeight() * 0.36F));
        g.fill(x, y, x + WIDTH, y + height, 0xE0121420);
        g.fill(x, y, x + WIDTH, y + 1, 0xFF9CE8FF);
        g.fill(x, y + 1, x + WIDTH, y + 22, 0x40406080);
        g.renderItem(shown.icon().get(), x + 4, y + 3);
        g.drawString(font, shown.title(), x + 25, y + 8, 0xFFFFD24A, true);
        int line = y + 27;
        for (FormattedCharSequence row : text) {
            g.drawString(font, row, x + 8, line, 0xFFE6E8F2, false);
            line += 10;
        }
        g.drawString(font, foot, x + 8, line + 3, 0xFF7A8096, false);
        // le temps qui reste, en une ligne fine
        g.fill(x, y + height - 1, x + Math.round(WIDTH * Mth.clamp(1.0F - t / life, 0.0F, 1.0F)), y + height, 0xFF9CE8FF);
    }

    @EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            tick();
        }
    }

    @EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void onLayers(RegisterGuiLayersEvent event) {
            event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "guide_card"), GuideCards::render);
        }
    }
}
