package com.emerald.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Le tableau de bord des montures de Haven (cahier §125), au-dessus de la barre d'objets : la vitesse, la reserve de turbo, et
 * une ligne pour le reste. Les touches ne sont dites que les dix premieres secondes : ensuite on les sait.
 */
public final class RideHud {
    private static final int BAR = 122;
    private static final int TOP = 97;

    private RideHud() {
    }

    public static void draw(GuiGraphics graphics, int kmh, float reserve, boolean boosting, boolean special, Component side) {
        Font font = Minecraft.getInstance().font;
        Component speed = Component.translatable("hud.emeraldweapons.ride.speed", kmh);
        // la largeur suit les textes, et le bandeau reste au-dessus de la barre d'action du jeu (a 68 du bas)
        int wide = Math.max(BAR, font.width("888 km/h") + 14 + font.width(side));
        int x = (graphics.guiWidth() - wide) / 2;
        int y = graphics.guiHeight() - TOP;
        graphics.fill(x - 5, y - 4, x + wide + 5, y + 21, 0x90101820);
        graphics.fill(x - 5, y - 4, x + wide + 5, y - 3, boosting ? 0xFFB49CFF : 0xFF3E8FD0);
        graphics.drawString(font, speed, x, y, special ? 0xFFFFD75E : 0xFFFFFFFF, true);
        graphics.drawString(font, side, x + wide - font.width(side), y, 0xFFB8CCE0, true);
        int full = Math.round(wide * reserve);
        graphics.fill(x, y + 12, x + wide, y + 17, 0xC0050A10);
        // a sec, la reserve est grise ; prete, bleue ; au turbo, violette
        graphics.fillGradient(x, y + 12, x + full, y + 17, boosting ? 0xFFE4DAFF : reserve < 0.2F ? 0xFF8A96A2 : 0xFF8FE0FF,
                boosting ? 0xFF7A5CFF : reserve < 0.2F ? 0xFF5A6672 : 0xFF2A86E0);
        for (int i = 1; i < 3; i++) {
            graphics.fill(x + wide * i / 3, y + 12, x + wide * i / 3 + 1, y + 17, 0x90050A10);
        }
    }

    public static void help(GuiGraphics graphics, Component text) {
        Font font = Minecraft.getInstance().font;
        var lines = font.split(text, Math.min(300, graphics.guiWidth() - 40));
        int width = lines.stream().mapToInt(font::width).max().orElse(0);
        int x = (graphics.guiWidth() - width) / 2;
        int y = graphics.guiHeight() - TOP - 11 - 10 * lines.size();
        graphics.fill(x - 4, y - 3, x + width + 4, y + 10 * lines.size(), 0x90101820);
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i), (graphics.guiWidth() - font.width(lines.get(i))) / 2, y + 10 * i, 0xFFE8F4FF, true);
        }
    }
}
