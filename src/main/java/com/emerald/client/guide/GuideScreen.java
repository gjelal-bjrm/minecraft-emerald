package com.emerald.client.guide;

import com.emerald.client.ArcGui;
import com.emerald.main.EmeraldWeaponsMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Le Guide, a relire quand on veut (cahier §126) : en tete l'objectif du moment, a gauche les chapitres, au milieu les fiches, a
 * droite celle qu'on lit. Un point bleu marque ce qui n'a pas encore ete lu. Les fleches du clavier et la molette s'y promenent.
 */
public class GuideScreen extends Screen {
    public static final KeyMapping KEY = new KeyMapping("key.emeraldweapons.guide", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F6, "key.categories.emeraldweapons");

    private static final int W = 400;
    private static final int H = 236;
    private static final int LIST_X = 92;
    private static final int LIST_W = 124;
    private static final int ROW = 20;
    private static String chapter = "partie";
    private static String picked = "but";

    private int left;
    private int top;
    private int scroll;

    public GuideScreen() {
        super(Component.translatable("guide.emeraldweapons.title"));
    }

    @Override
    protected void init() {
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;
    }

    private static List<GuideBook.Entry> entries() {
        return GuideBook.ENTRIES.stream().filter(e -> e.chapter().equals(chapter)).toList();
    }

    private int bodyTop() {
        return this.top + 46;
    }

    private int rows() {
        return (H - 46 - 8) / ROW;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.renderBackground(g, mouseX, mouseY, partial);
        ArcGui.panel(g, this.left, this.top, W, H);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.drawString(this.font, this.title, this.left + 8, this.top + 7, ArcGui.INK, false);
        // l'objectif du moment, toujours en tete
        ArcGui.inset(g, this.left + 7, this.top + 18, W - 14, 22);
        var goal = ObjectiveHud.current();
        Component head = goal.key().isEmpty() ? Component.translatable("guide.emeraldweapons.no_goal")
                : Component.translatable("guide.emeraldweapons.goal", goal.title());
        ArcGui.drawFit(g, this.font, head, this.left + 12, this.top + 25, 0xFFFFFFFF, W - 24);
        for (int i = 0; i < GuideBook.CHAPTERS.size(); i++) {
            String id = GuideBook.CHAPTERS.get(i);
            int y = this.bodyTop() + i * 22;
            boolean hover = inside(mouseX, mouseY, this.left + 7, y, 80, 20);
            if (id.equals(chapter)) {
                ArcGui.inset(g, this.left + 7, y, 80, 20);
            } else {
                ArcGui.raised(g, this.left + 7, y, 80, 20, hover);
            }
            g.drawString(this.font, Component.translatable("guide.emeraldweapons.chapter." + id), this.left + 13, y + 6, id.equals(chapter) ? 0xFFFFFFFF : ArcGui.INK, false);
            if (GuideBook.ENTRIES.stream().anyMatch(e -> e.chapter().equals(id) && !GuideBook.read(e.id()))) {
                g.fill(this.left + 80, y + 8, this.left + 83, y + 11, 0xFF2A86E0);
            }
        }
        List<GuideBook.Entry> list = entries();
        this.scroll = Mth.clamp(this.scroll, 0, Math.max(0, list.size() - this.rows()));
        ArcGui.inset(g, this.left + LIST_X, this.bodyTop(), LIST_W, H - 46 - 8);
        for (int i = 0; i < Math.min(this.rows(), list.size() - this.scroll); i++) {
            GuideBook.Entry entry = list.get(i + this.scroll);
            int y = this.bodyTop() + 1 + i * ROW;
            boolean on = entry.id().equals(picked);
            if (on || inside(mouseX, mouseY, this.left + LIST_X, y, LIST_W, ROW)) {
                g.fill(this.left + LIST_X + 1, y, this.left + LIST_X + LIST_W - 1, y + ROW, on ? 0xFF4A5A78 : 0x40FFFFFF);
            }
            g.renderItem(entry.icon().get(), this.left + LIST_X + 4, y + 2);
            ArcGui.drawFit(g, this.font, entry.title(), this.left + LIST_X + 24, y + 6, 0xFFFFFFFF, LIST_W - 32);
            if (!GuideBook.read(entry.id())) {
                g.fill(this.left + LIST_X + LIST_W - 6, y + 8, this.left + LIST_X + LIST_W - 3, y + 11, 0xFF6AC0FF);
            }
        }
        if (list.size() > this.rows()) {
            int track = H - 46 - 10;
            int size = track * this.rows() / list.size();
            int at = (track - size) * this.scroll / (list.size() - this.rows());
            g.fill(this.left + LIST_X + LIST_W, this.bodyTop() + 1 + at, this.left + LIST_X + LIST_W + 3, this.bodyTop() + 1 + at + size, ArcGui.SHADOW);
        }
        GuideBook.Entry entry = list.stream().filter(e -> e.id().equals(picked)).findFirst().orElse(list.getFirst());
        int x = this.left + LIST_X + LIST_W + 10;
        int wide = W - LIST_X - LIST_W - 20;
        g.pose().pushPose();
        g.pose().translate(x, this.bodyTop(), 0);
        g.pose().scale(2, 2, 1);
        g.renderItem(entry.icon().get(), 0, 0);
        g.pose().popPose();
        int line = this.bodyTop() + 4;
        for (FormattedCharSequence row : this.font.split(entry.title().copy().withStyle(net.minecraft.ChatFormatting.BOLD), wide - 38)) {
            g.drawString(this.font, row, x + 38, line, 0xFF1C4C86, false);
            line += 11;
        }
        line = this.bodyTop() + 40;
        for (FormattedCharSequence row : this.font.split(entry.text(), wide)) {
            g.drawString(this.font, row, x, line, ArcGui.INK, false);
            line += 11;
        }
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void pick(String id) {
        picked = id;
        GuideBook.markRead(id);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.1F, 0.6F));
    }

    private void turn(String id) {
        chapter = id;
        this.scroll = 0;
        this.pick(entries().getFirst().id());
    }

    /** L'ouvre a une page donnee (les photos, un bouton d'un autre ecran). */
    public static void openAt(String id) {
        GuideBook.ENTRIES.stream().filter(e -> e.id().equals(id)).findFirst().ifPresent(e -> {
            chapter = e.chapter();
            picked = e.id();
        });
        Minecraft.getInstance().setScreen(new GuideScreen());
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < GuideBook.CHAPTERS.size(); i++) {
            if (inside(mx, my, this.left + 7, this.bodyTop() + i * 22, 80, 20)) {
                this.turn(GuideBook.CHAPTERS.get(i));
                return true;
            }
        }
        List<GuideBook.Entry> list = entries();
        for (int i = 0; i < Math.min(this.rows(), list.size() - this.scroll); i++) {
            if (inside(mx, my, this.left + LIST_X, this.bodyTop() + 1 + i * ROW, LIST_W, ROW)) {
                this.pick(list.get(i + this.scroll).id());
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        this.scroll -= (int) Math.signum(sy);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (KEY.matches(key, scan)) {
            this.onClose();
            return true;
        }
        int step = key == GLFW.GLFW_KEY_DOWN ? 1 : key == GLFW.GLFW_KEY_UP ? -1 : 0;
        if (step != 0) {
            List<GuideBook.Entry> list = entries();
            int at = 0;
            for (int i = 0; i < list.size(); i++) {
                at = list.get(i).id().equals(picked) ? i : at;
            }
            at = Mth.clamp(at + step, 0, list.size() - 1);
            this.pick(list.get(at).id());
            this.scroll = Mth.clamp(this.scroll, at - this.rows() + 1, at);
            return true;
        }
        int page = key == GLFW.GLFW_KEY_RIGHT ? 1 : key == GLFW.GLFW_KEY_LEFT ? -1 : 0;
        if (page != 0) {
            int n = GuideBook.CHAPTERS.size();
            this.turn(GuideBook.CHAPTERS.get(Math.floorMod(GuideBook.CHAPTERS.indexOf(chapter) + page, n)));
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void onTick(ClientTickEvent.Post event) {
            while (KEY.consumeClick()) {
                if (Minecraft.getInstance().screen == null) {
                    Minecraft.getInstance().setScreen(new GuideScreen());
                }
            }
        }

        /** A QUOI CA SERT, en une ligne, sur chaque objet du mode : la ou l'on se pose la question. */
        @SubscribeEvent
        public static void onTooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(EmeraldWeaponsMod.MODID)) {
                String key = "use.emeraldweapons." + id.getPath();
                if (net.minecraft.client.resources.language.I18n.exists(key)) {
                    event.getToolTip().add(Math.min(1, event.getToolTip().size()), Component.translatable(key).withStyle(style -> style.withColor(0x9CE8FF)));
                }
            }
        }
    }

    @EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void onKeys(RegisterKeyMappingsEvent event) {
            event.register(KEY);
        }
    }
}
