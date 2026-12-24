package com.emerald.client;

import com.emerald.menu.WingWagerMenu;
import com.emerald.menu.WingWagerMenu.Result;
import com.emerald.specialization.Specialization;
import com.emerald.specialization.WingSkin;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * L'ecran du pari des ailes (cahier §128). A gauche on choisit, a droite on voit les ailes, on mise, on lit SES CHANCES, on
 * parie. Chaque bouton dit ce qu'il fera ; quand il ne fait rien, il dit pourquoi.
 */
public class WingWagerScreen extends AbstractContainerScreen<WingWagerMenu> {

    private static final int COLS = 4;
    private static final int CELL = 28;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 20;
    private static final int RIGHT = 128;
    private static final int RIGHT_W = 100;
    private static final int BET_Y = 124;

    private int age;
    private Result last = Result.NONE;

    public WingWagerScreen(WingWagerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WingWagerMenu.W;
        this.imageHeight = WingWagerMenu.H;
        this.titleLabelX = 8;
        this.titleLabelY = 7;
        this.inventoryLabelX = 37;
        this.inventoryLabelY = 1000;                       // l'inventaire se reconnait seul ; la place va aux textes
    }

    @Override
    protected void containerTick() {
        this.age++;
        if (this.menu.result() != this.last) {
            this.last = this.menu.result();
            this.age = 0;
        }
        if (this.last == Result.ROLLING && this.age % 3 == 0) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.2F + this.age * 0.02F, 0.15F));
        }
    }

    /** La case allumee : le choix ; pendant le tirage, elle court ; gagnee, elle montre le prix. */
    private int lit() {
        int n = WingSkin.values().length;
        return switch (this.menu.result()) {
            case ROLLING -> (this.age * 7 / 3) % n;
            case WON -> this.menu.prize();
            default -> this.menu.target();
        };
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        ArcGui.panel(g, x, y, this.imageWidth, this.imageHeight);
        int lit = this.lit();
        for (int i = 0; i <= WingSkin.values().length; i++) {
            int id = i == WingSkin.values().length ? WingWagerMenu.RANDOM : i;
            int cx = x + GRID_X + i % COLS * CELL;
            int cy = y + GRID_Y + i / COLS * CELL;
            boolean hover = inside(mouseX, mouseY, cx, cy, CELL - 2, CELL - 2);
            if (id == lit) {
                ArcGui.inset(g, cx, cy, CELL - 2, CELL - 2);
                ArcGui.outline(g, cx, cy, CELL - 2, CELL - 2, this.menu.result() == Result.WON ? 0xFFFFD75E : 0xFF6AC0FF);
            } else {
                ArcGui.raised(g, cx, cy, CELL - 2, CELL - 2, hover);
            }
            if (id == WingWagerMenu.RANDOM) {
                g.pose().pushPose();
                g.pose().translate(cx + 9, cy + 6, 0);
                g.pose().scale(1.8F, 1.8F, 1.0F);
                g.drawString(this.font, "?", 0, 0, id == lit ? 0xFFFFFFFF : ArcGui.INK, false);
                g.pose().popPose();
                continue;
            }
            float dim = this.menu.owns(id) ? 1.0F : 0.55F;
            g.setColor(dim, dim, dim, 1.0F);
            g.blit(WingSkin.values()[id].texture(), cx + 2, cy + 2, CELL - 6, CELL - 6, 0, 0, 16, 16, 16, 16);
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            if (this.menu.owns(id)) {                      // deja a toi : une coche
                g.fill(cx + 18, cy + 21, cx + 20, cy + 23, 0xFF2E8B3D);
                g.fill(cx + 20, cy + 19, cx + 22, cy + 21, 0xFF2E8B3D);
                g.fill(cx + 22, cy + 17, cx + 24, cy + 19, 0xFF2E8B3D);
            }
        }
        this.preview(g, x + RIGHT, y + 20, lit);
        for (int i = 0; i < WingWagerMenu.STAKES; i++) {
            ArcGui.slot(g, x + WingWagerMenu.STAKE_X + i * 22, y + WingWagerMenu.STAKE_Y);
        }
        this.odds(g, x + RIGHT, y + 109);
        boolean on = this.canBet();
        if (on) {
            ArcGui.raised(g, x + RIGHT, y + BET_Y, RIGHT_W, 17, inside(mouseX, mouseY, x + RIGHT, y + BET_Y, RIGHT_W, 17));
        } else {
            ArcGui.inset(g, x + RIGHT, y + BET_Y, RIGHT_W, 17);
        }
        Component label = Component.translatable("wager.emeraldweapons." + (this.menu.free() ? "wear" : "bet"));
        g.drawString(this.font, label, x + RIGHT + (RIGHT_W - this.font.width(label)) / 2, y + BET_Y + 5, on ? ArcGui.INK : 0xFFB8B8B8, false);
        for (int i = WingWagerMenu.STAKES; i < this.menu.slots.size(); i++) {
            var slot = this.menu.slots.get(i);
            ArcGui.slot(g, x + slot.x - 1, y + slot.y - 1);
        }
        // sous la grille : ce qu'il faut savoir maintenant, une seule phrase
        List<FormattedCharSequence> lines = this.font.split(this.message(), 114);
        for (int i = 0; i < Math.min(4, lines.size()); i++) {
            g.drawString(this.font, lines.get(i), x + GRID_X, y + 107 + i * 10, ArcGui.INK, false);
        }
    }

    /** Les deux ailes de l'apparence choisie, sur fond de nuit. */
    private void preview(GuiGraphics g, int x, int y, int lit) {
        ArcGui.inset(g, x, y, RIGHT_W, 64);
        g.fill(x + 1, y + 1, x + RIGHT_W - 1, y + 63, 0xFF141A28);
        if (lit == WingWagerMenu.RANDOM) {
            Component text = Component.translatable("wager.emeraldweapons.random");
            int row = y + 24;
            for (FormattedCharSequence line : this.font.split(text, RIGHT_W - 10)) {
                g.drawString(this.font, line, x + (RIGHT_W - this.font.width(line)) / 2, row, 0xFFCFE4FF, true);
                row += 10;
            }
            return;
        }
        WingSkin skin = WingSkin.values()[lit];
        int size = 49;
        g.blit(skin.texture(), x + RIGHT_W / 2 - 4, y + 2, size, size, 0, 0, 16, 16, 16, 16);
        g.pose().pushPose();
        g.pose().translate(x + RIGHT_W / 2.0F + 4, 0, 0);
        g.pose().mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
        com.mojang.blaze3d.systems.RenderSystem.disableCull();
        g.blit(skin.texture(), 0, y + 2, size, size, 0, 0, 16, 16, 16, 16);
        com.mojang.blaze3d.systems.RenderSystem.enableCull();
        g.pose().popPose();
        ArcGui.drawFit(g, this.font, Component.translatable("wings.emeraldweapons." + skin.id()), x + 4, y + 53, 0xFFFFFFFF, RIGHT_W - 8);
    }

    /** La barre des chances : bleue pour la mise, doree pour la malchance rattrapee. */
    private void odds(GuiGraphics g, int x, int y) {
        int odds = this.menu.odds();
        if (this.menu.free()) {
            return;
        }
        ArcGui.inset(g, x, y, RIGHT_W, 12);
        int gold = odds == 0 ? 0 : Math.min(odds, this.menu.luck());
        int full = (RIGHT_W - 2) * odds / 100;
        int blue = (RIGHT_W - 2) * (odds - gold) / 100;
        g.fill(x + 1, y + 1, x + 1 + blue, y + 11, 0xFF2A86E0);
        g.fill(x + 1 + blue, y + 1, x + 1 + full, y + 11, 0xFFD9A022);
        Component text = Component.translatable("wager.emeraldweapons.odds", odds);
        g.drawString(this.font, text, x + (RIGHT_W - this.font.width(text)) / 2, y + 2, 0xFFFFFFFF, true);
    }

    private Component message() {
        String key;
        if (!this.menu.ready()) {
            return Component.translatable("wager.emeraldweapons.say.locked", Specialization.WINGS_FULL);
        }
        if (this.menu.result() == Result.ROLLING) {
            key = "rolling";
        } else if (this.menu.result() == Result.WON) {
            return Component.translatable("wager.emeraldweapons.say.won",
                    Component.translatable("wings.emeraldweapons." + WingSkin.values()[Math.max(0, this.menu.prize())].id()));
        } else if (this.menu.result() == Result.LOST) {
            return Component.translatable("wager.emeraldweapons.say.lost", this.menu.luck());
        } else if (this.menu.free()) {
            key = this.menu.worn() == this.menu.target() ? "worn" : "owned";
        } else if (this.menu.target() == WingWagerMenu.RANDOM && this.menu.ownsAll()) {
            key = "all";
        } else if (this.menu.points() == 0) {
            key = "stake";
        } else {
            key = this.menu.target() == WingWagerMenu.RANDOM ? "random" : "target";
        }
        return Component.translatable("wager.emeraldweapons.say." + key);
    }

    private boolean canBet() {
        if (!this.menu.ready() || this.menu.result() == Result.ROLLING) {
            return false;
        }
        if (this.menu.free()) {
            return this.menu.worn() != this.menu.target();
        }
        return this.menu.odds() > 0 && !(this.menu.target() == WingWagerMenu.RANDOM && this.menu.ownsAll());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        this.renderTooltip(g, mouseX, mouseY);
        for (int i = 0; i < WingSkin.values().length; i++) {
            if (inside(mouseX, mouseY, this.leftPos + GRID_X + i % COLS * CELL, this.topPos + GRID_Y + i / COLS * CELL, CELL - 2, CELL - 2)) {
                String id = WingSkin.values()[i].id();
                g.renderComponentTooltip(this.font, List.of(Component.translatable("wings.emeraldweapons." + id),
                        Component.translatable("wings.emeraldweapons." + id + ".bonus").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE)), mouseX, mouseY);
            }
        }
        if (this.menu.getCarried().isEmpty() && this.hoveredSlot != null && this.hoveredSlot.index < WingWagerMenu.STAKES && !this.hoveredSlot.hasItem()) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("wager.emeraldweapons.values"));
            for (var item : List.of(com.emerald.item.ModItems.SKIN_FEATHER.get(), net.minecraft.world.item.Items.NETHERITE_INGOT,
                    com.emerald.item.ModItems.FATE_SHARD.get(), com.emerald.item.ModItems.ARCENCIUM_INGOT.get(), net.minecraft.world.item.Items.NETHERITE_SCRAP,
                    net.minecraft.world.item.Items.DIAMOND, com.emerald.item.ModItems.ARCENCIUM_FEATHER.get())) {
                Component name = item == com.emerald.item.ModItems.SKIN_FEATHER.get() ? Component.translatable("item.emeraldweapons.skin_feather")
                        : new ItemStack(item).getHoverName();
                lines.add(Component.translatable("wager.emeraldweapons.value", name, WingWagerMenu.worth(item)).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
        }
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void press(int id) {
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.menu.result() != Result.ROLLING) {
            for (int i = 0; i <= WingSkin.values().length; i++) {
                if (inside(mx, my, this.leftPos + GRID_X + i % COLS * CELL, this.topPos + GRID_Y + i / COLS * CELL, CELL - 2, CELL - 2)) {
                    this.press(i == WingSkin.values().length ? WingWagerMenu.RANDOM : i);
                    return true;
                }
            }
            if (this.canBet() && inside(mx, my, this.leftPos + RIGHT, this.topPos + BET_Y, RIGHT_W, 17)) {
                this.press(WingWagerMenu.BET);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }
}
