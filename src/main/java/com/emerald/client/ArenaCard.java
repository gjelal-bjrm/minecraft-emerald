package com.emerald.client;

import com.emerald.game.ArenaTheme;
import com.emerald.main.EmeraldWeaponsMod;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix4f;

import java.util.Locale;

/**
 * L'ENTREE DU BOSS (cahier §133) : la premiere fois qu'on l'approche, deux bandes noires se ferment comme au cinema, son nom
 * s'ouvre lettre a lettre, un trait de lumiere le souligne, son surnom dessous. Quatre secondes, une seule fois par arene ; la
 * barre de vie, les coeurs et la barre d'objets restent par-dessus : on ne perd jamais la main.
 *
 * Et les quatre SIGNES de l'arene, sept pixels de cote : la flamme, le trou noir, le marteau, le cyclone. Le meme sur la carte
 * et sur la ligne d'objectif (GameHudClient).
 */
public final class ArenaCard {

    private static final int LAST = 108;
    private static final double NEAR = 75.0;

    /** « # » : la couleur du theme ; « + » : son coeur clair ; « - » : son ombre. */
    private static final String[][] SIGNS = {
            {"...#...", "...##..", ".#.##..", ".####.#", "###++##", "##+++##", ".#+++#."},
            {".......", "..###..", ".#---#.", "#+---+#", ".#---#.", "..###..", "......."},
            {".#####.", ".##+##.", ".#####.", "...-...", "...-...", "...-...", "...-..."},
            {"#######", ".##+##.", "..####.", "..###..", "...##..", "..##...", "...#..."}};

    /** L'arene deja presentee (l'heure ou son phenomene s'est leve). */
    private static long shown = Long.MIN_VALUE;
    private static int age = -1;

    private ArenaCard() {
    }

    @EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {
        }

        @SubscribeEvent
        public static void onRegisterLayers(RegisterGuiLayersEvent event) {
            event.registerBelow(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "arena_card"), ArenaCard::render);
        }
    }

    static void tick(Minecraft mc) {
        if (age >= 0 && ++age > LAST) {
            age = -1;
        }
        if (age >= 0 || mc.player == null || !ArenaClient.active() || ArenaClient.won() || ArenaClient.life() <= 0
                || ArenaClient.since() == shown || ArenaClient.away(mc.player.position()) > NEAR) {
            return;
        }
        shown = ArenaClient.since();
        age = 0;
        ArenaTheme theme = ArenaClient.theme();
        ArenaAmbience.play(mc, "minecraft:entity.lightning_bolt.thunder", 0.8F, 0.5F);
        ArenaAmbience.play(mc, theme.roar(), 0.9F, 0.9F);
        WeatherAtmosphere.flashLocal(theme.color, 0.45F);
        WeatherAtmosphere.shakeLocal(1.1F);
    }

    static void leave() {
        age = -1;
    }

    /** Pour les prises d'images : la carte, a cet age. */
    public static void pose(int at) {
        age = at;
    }

    // ---------------------------------------------------------------- le dessin

    /** Le signe d'un theme, sept pixels de cote. */
    static void sign(GuiGraphics g, ArenaTheme theme, int x, int y, int alpha) {
        String[] rows = SIGNS[theme.ordinal()];
        int dark = mix(0x0A0810, theme.color, 0.28F);
        int light = mix(theme.color, 0xFFFFFF, 0.62F);
        for (int j = 0; j < rows.length; j++) {
            for (int i = 0; i < rows[j].length(); i++) {
                char p = rows[j].charAt(i);
                if (p != '.') {
                    int color = p == '#' ? theme.color : p == '+' ? light : dark;
                    g.fill(x + i, y + j, x + i + 1, y + j + 1, alpha << 24 | color & 0xFFFFFF);
                }
            }
        }
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (age < 0 || mc.options.hideGui || mc.level == null) {
            return;
        }
        float t = age + (mc.isPaused() ? 0.0F : delta.getGameTimeDeltaPartialTick(true));
        ArenaTheme theme = ArenaClient.theme();
        int w = g.guiWidth();
        int h = g.guiHeight();
        float open = out(t / 14.0F) * (1.0F - in((t - (LAST - 18)) / 18.0F));
        float see = Mth.clamp((t - 8.0F) / 12.0F, 0.0F, 1.0F) * Mth.clamp((LAST - 8 - t) / 14.0F, 0.0F, 1.0F);

        // LES BANDES : elles entrent, un filet de la couleur du theme au bord
        float bar = h * 0.118F * open;
        if (bar > 0.05F) {
            quad(g, 0, 0, w, bar, 0xF4000000, 0xF4000000, 0xF4000000, 0xF4000000);
            quad(g, 0, h - bar, w, h, 0xF4000000, 0xF4000000, 0xF4000000, 0xF4000000);
            int line = (int) (150 * open) << 24 | theme.color & 0xFFFFFF;
            streak(g, w / 2.0F, bar, w * 0.46F, 0.5F, line);
            streak(g, w / 2.0F, h - bar - 0.5F, w * 0.46F, 0.5F, line);
        }
        if (see <= 0.01F) {
            return;
        }
        int alpha = (int) (255 * see);
        Font font = mc.font;
        String name = name(theme).getString().toUpperCase(Locale.ROOT);
        String epithet = Component.translatable(theme.key("epithet")).getString().toUpperCase(Locale.ROOT);

        // LE NOM : grand, a des pixels entiers de l'ecran, ses lettres se resserrent en arrivant
        double gui = mc.getWindow().getGuiScale();
        float track = 2.0F + 5.0F * (1.0F - out((t - 8.0F) / 34.0F));
        float wide = width(font, name, 2.0F);
        float scale = (float) (Math.max(1.0, Math.floor(Math.min(3.4, 0.80 * w / wide) * gui)) / gui);
        float top = Math.round((h * 0.655F - scale * 4.5F) * gui) / (float) gui;
        float bottom = top + scale * 9.0F;

        // une ombre douce derriere, plus large que le nom : il se lit aussi sur un ciel clair
        shade(g, w / 2.0F, top - 12, bottom + 26, Math.min(w * 0.49F, wide * scale * 0.5F + 80), (int) (150 * see));
        name(g, mc, font, name, w / 2.0F, top, scale, track, alpha, theme);

        // LE TRAIT s'ouvre depuis le milieu, le signe du theme en son centre
        float reach = Math.min(w * 0.42F, wide * scale * 0.5F + 26) * out((t - 14.0F) / 24.0F);
        float y = Math.round(bottom + 4);
        int glow = (int) (60 * see) << 24 | theme.color & 0xFFFFFF;
        int core = (int) (235 * see) << 24 | mix(theme.color, 0xFFFFFF, 0.45F);
        half(g, w / 2.0F - 9, w / 2.0F - 9 - reach, y - 1, y + 2, glow);
        half(g, w / 2.0F + 9, w / 2.0F + 9 + reach, y - 1, y + 2, glow);
        half(g, w / 2.0F - 7, w / 2.0F - 7 - reach, y, y + 1, core);
        half(g, w / 2.0F + 7, w / 2.0F + 7 + reach, y, y + 1, core);
        sign(g, theme, w / 2 - 3, (int) y - 3, alpha);

        // LE SURNOM
        float late = Mth.clamp((t - 24.0F) / 14.0F, 0.0F, 1.0F) * see;
        if (late > 0.03F) {
            int soft = Math.max(5, (int) (240 * late)) << 24 | mix(theme.color, 0xFFFFFF, 0.55F);
            spaced(g, font, epithet, w / 2.0F, y + 7, 1.0F, 1.5F, soft, true);
        }
    }

    /** Le nom affiche : celui du theme, dans la langue du joueur ; un boss impose par la commande garde le sien. */
    private static Component name(ArenaTheme theme) {
        EntityType<?> type = EntityType.byString(ArenaClient.boss()).orElse(null);
        return theme.bossName(ArenaClient.boss(), type == null ? Component.empty() : type.getDescription());
    }

    private static float width(Font font, String text, float track) {
        float w = -track;
        for (int i = 0; i < text.length(); i++) {
            w += font.width(text.substring(i, i + 1)) + track;
        }
        return w;
    }

    private static void spaced(GuiGraphics g, Font font, String text, float cx, float y, float scale, float track, int color, boolean shadow) {
        g.pose().pushPose();
        g.pose().translate(cx - width(font, text, track) * scale / 2.0F, y, 0);
        g.pose().scale(scale, scale, 1.0F);
        float x = 0;
        for (int i = 0; i < text.length(); i++) {
            String c = text.substring(i, i + 1);
            g.drawString(font, c, x, 0.0F, color, shadow);
            x += font.width(c) + track;
        }
        g.pose().popPose();
    }

    /**
     * Le nom, du blanc chaud en haut a la couleur du theme en bas : une rangee de pixels de la police a la fois, decoupee dans
     * l'ecran. Un cerne sombre dessous le detache du ciel.
     */
    private static void name(GuiGraphics g, Minecraft mc, Font font, String text, float cx, float y, float scale, float track, int alpha, ArenaTheme theme) {
        int dark = Math.max(5, (int) (alpha * 0.85F)) << 24 | mix(0x08060C, theme.color, 0.16F);
        for (int k = 0; k < 8; k++) {
            float dx = scale * (k % 3 - 1) * 0.55F;
            float dy = scale * (k / 3 - 1) * 0.55F;
            spaced(g, font, text, cx + dx, y + dy + scale * 0.2F, scale, track, dark, false);
        }
        g.flush();
        Window window = mc.getWindow();
        double gui = window.getGuiScale();
        // trois rangees au-dessus des lettres : la vit l'accent d'un « E » majuscule
        for (int r = -3; r < 9; r++) {
            float k = Mth.clamp((r - 1) / 6.0F, 0.0F, 1.0F);
            int color = k < 0.45F ? mix(0xFFFDF6, mix(theme.color, 0xFFFFFF, 0.55F), k / 0.45F) : mix(mix(theme.color, 0xFFFFFF, 0.55F), theme.color, (k - 0.45F) / 0.55F);
            int from = (int) Math.round((y + r * scale) * gui);
            int to = (int) Math.round((y + (r + 1) * scale) * gui);
            RenderSystem.enableScissor(0, window.getHeight() - to, window.getWidth(), to - from);
            spaced(g, font, text, cx, y, scale, track, Math.max(5, alpha) << 24 | color, false);
            g.flush();
        }
        RenderSystem.disableScissor();
    }

    // ---------------------------------------------------------------- les formes douces

    /** Un trait qui s'eteint a ses deux bouts. */
    private static void streak(GuiGraphics g, float cx, float y, float reach, float thick, int color) {
        half(g, cx, cx - reach, y, y + thick, color);
        half(g, cx, cx + reach, y, y + thick, color);
    }

    /** Une moitie de trait : pleine au milieu, eteinte au bout, sans angle visible. */
    private static void half(GuiGraphics g, float from, float to, float y0, float y1, int color) {
        int steps = 10;
        for (int i = 0; i < steps; i++) {
            float a = (float) i / steps;
            float b = (float) (i + 1) / steps;
            int ca = fade(color, (1 - a) * (1 - a));
            int cb = fade(color, (1 - b) * (1 - b));
            float xa = from + (to - from) * a;
            float xb = from + (to - from) * b;
            if (xa <= xb) {
                quad(g, xa, y0, xb, y1, ca, cb, cb, ca);
            } else {
                quad(g, xb, y0, xa, y1, cb, ca, ca, cb);
            }
        }
    }

    /** L'ombre derriere le nom : rien a ses bords. */
    private static void shade(GuiGraphics g, float cx, float y0, float y1, float reach, int alpha) {
        int columns = 28;
        float[] rows = {0.0F, 0.28F, 0.62F, 1.0F};
        float[] force = {0.0F, 1.0F, 0.85F, 0.0F};
        for (int i = 0; i < columns; i++) {
            float a = -1 + 2.0F * i / columns;
            float b = -1 + 2.0F * (i + 1) / columns;
            float ka = soft(a);
            float kb = soft(b);
            for (int r = 0; r < 3; r++) {
                quad(g, cx + a * reach, y0 + (y1 - y0) * rows[r], cx + b * reach, y0 + (y1 - y0) * rows[r + 1],
                        (int) (alpha * ka * force[r]) << 24, (int) (alpha * kb * force[r]) << 24,
                        (int) (alpha * kb * force[r + 1]) << 24, (int) (alpha * ka * force[r + 1]) << 24);
            }
        }
    }

    private static float soft(float x) {
        float k = 1 - x * x;
        return k * k * (3 - 2 * k);
    }

    /** Un rectangle a quatre couleurs : haut gauche, haut droite, bas droite, bas gauche. */
    private static void quad(GuiGraphics g, float x0, float y0, float x1, float y1, int topLeft, int topRight, int bottomRight, int bottomLeft) {
        Matrix4f pose = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        vc.addVertex(pose, x0, y0, 0).setColor(topLeft);
        vc.addVertex(pose, x0, y1, 0).setColor(bottomLeft);
        vc.addVertex(pose, x1, y1, 0).setColor(bottomRight);
        vc.addVertex(pose, x1, y0, 0).setColor(topRight);
    }

    private static int fade(int color, float k) {
        return (int) ((color >>> 24) * k) << 24 | color & 0xFFFFFF;
    }

    static int mix(int from, int to, float k) {
        int r = (int) Mth.lerp(k, from >> 16 & 255, to >> 16 & 255);
        int gr = (int) Mth.lerp(k, from >> 8 & 255, to >> 8 & 255);
        int b = (int) Mth.lerp(k, from & 255, to & 255);
        return r << 16 | gr << 8 | b;
    }

    private static float out(float k) {
        float u = 1 - Mth.clamp(k, 0.0F, 1.0F);
        return 1 - u * u * u;
    }

    private static float in(float k) {
        float u = Mth.clamp(k, 0.0F, 1.0F);
        return u * u;
    }
}
