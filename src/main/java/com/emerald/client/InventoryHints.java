package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.menu.ArcInventoryMenu;
import com.emerald.menu.ArcenciumForgeMenu;
import com.emerald.menu.SocketBenchMenu;
import com.emerald.menu.bag.BagMenu;
import com.emerald.menu.bag.BagSlot;
import com.emerald.menu.bag.Bags;
import com.emerald.menu.curio.CurioWindowSlot;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * LA LIGNE D'AIDE de nos ecrans a cases (cahier §132) : ce que fait chaque clic SUR L'OBJET SURVOLE, et rien quand on ne
 * survole rien. « S'il y a les commandes et les explications de facon non intrusive » (le joueur, 24 dec.).
 *
 * Les gestes existaient tous -- Maj+clic, Alt+clic, Suppr -- et rien ne les disait : la ligne du sac s'effacait des qu'on portait
 * deux sacs, le reste etait dans un fichier. Une liste fixe aurait encombre l'ecran ; celle-ci ne montre que ce qui vaut
 * MAINTENANT : la meme touche dit « equiper » sur un casque, « dans le sac » sur du fer, « sortir une pile » sur une case du sac.
 * Les touches sont celles que le joueur a choisies.
 *
 * Les messages du serveur (« Le sac est plein ») passent au meme endroit : au-dessus de la barre d'action, ils etaient
 * derriere l'ecran.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class InventoryHints {

    /** Une touche, et ce qu'elle fait a l'objet survole. */
    public record Hint(Component key, Component action) {
    }

    private static final int LINE = 13;
    private static final int GAP = 7;
    /** La ligne reste un instant quand la souris passe d'une case a l'autre. */
    private static final long HOLD = 260L;
    private static final long MESSAGE = 2600L;

    private static List<Hint> last = List.of();
    private static long seen;
    @Nullable
    private static Component message;
    private static long messageAt;
    /** Ce que la derniere case survolee permettait : relu quand la case ou sa pile change. */
    @Nullable
    private static Slot known;
    private static ItemStack knownStack = ItemStack.EMPTY;
    private static boolean knownRoom;

    private InventoryHints() {
    }

    // ================================================================ les touches

    static Component key(String name) {
        return Component.translatable("gui.emeraldweapons.key." + name);
    }

    /** La touche pour ranger : « Alt+clic », ou celle que le joueur a choisie. */
    static Component stash(boolean all) {
        if (QuickStashClient.STASH.isDefault()) {
            return key(all ? "alt_shift_click" : "alt_click");
        }
        Component chosen = QuickStashClient.STASH.getTranslatedKeyMessage();
        return all ? Component.translatable("gui.emeraldweapons.key.with_shift", chosen) : chosen;
    }

    /** La meme, pour le Guide. */
    public static Component stashKey() {
        return stash(false);
    }

    private static Component does(String what) {
        return Component.translatable("gui.emeraldweapons.does." + what);
    }

    // ================================================================ ce qui vaut maintenant

    static List<Hint> of(AbstractContainerScreen<?> screen, @Nullable Slot slot) {
        Player player = Minecraft.getInstance().player;
        if (player == null || !(screen.getMenu() instanceof BagMenu menu)) {
            return List.of();
        }
        List<Hint> out = new ArrayList<>();
        ItemStack carried = menu.getCarried();
        if (!carried.isEmpty()) {
            if (menu instanceof ArcInventoryMenu && slot != null && slot.index == ArcInventoryMenu.SLOT_TRASH) {
                out.add(new Hint(key("click"), does("trash_carried")));
            } else if (slot != null) {
                out.add(new Hint(key("click"), does("put_all")));
                if (carried.getCount() > 1) {
                    out.add(new Hint(key("right_click"), does("put_one")));
                }
            }
            return out;
        }
        if (slot == null || !slot.hasItem()) {
            return out;
        }
        ItemStack stack = slot.getItem();
        boolean bag = menu.bag() != null && menu.bag().present();
        boolean storable = bag && !Bags.forbidden(stack) && !QuickStashClient.STASH.isUnbound();
        String shift = shift(menu, player, slot, stack, bag);
        if (menu instanceof ArcInventoryMenu && slot.index == ArcInventoryMenu.SLOT_TRASH) {
            out.add(new Hint(key("click"), does("untrash")));
            return out;
        }
        if (shift != null) {
            out.add(new Hint(key("shift_click"), does(shift)));
        }
        if (slot instanceof BagSlot) {
            if (stack.getCount() > 1) {
                out.add(new Hint(key("right_click"), does("half")));
            }
        } else if (storable && !(menu instanceof ArcInventoryMenu && slot.index == ArcInventoryMenu.SLOT_RESULT)) {
            if ("bag".equals(shift)) {
                out.add(new Hint(stash(true), does("bag_all")));
            } else if (menu.stashable(slot.index)) {
                out.add(new Hint(stash(false), does("bag")));
            }
        }
        if (menu instanceof ArcInventoryMenu && !QuickStashClient.TRASH.isUnbound() && slot.index != ArcInventoryMenu.SLOT_RESULT
                && ArcInventoryMenu.trashable(stack)) {
            out.add(new Hint(QuickStashClient.TRASH.getTranslatedKeyMessage(), does("trash")));
        }
        return out;
    }

    /** Ce que fait Maj+clic ici : les regles de quickMoveStack, dites. */
    @Nullable
    private static String shift(BagMenu menu, Player player, Slot slot, ItemStack stack, boolean bag) {
        boolean inventory = slot.container instanceof Inventory && slot.getContainerSlot() < Inventory.INVENTORY_SIZE;
        if (slot instanceof BagSlot || inventory) {
            if (menu instanceof ArcenciumForgeMenu && free(menu, ArcenciumForgeMenu.SLOT_GEAR, stack)) {
                return "forge";
            }
            if (menu instanceof SocketBenchMenu && (free(menu, SocketBenchMenu.SLOT_GEAR, stack)
                    || free(menu, SocketBenchMenu.SLOT_ARTIFACT, stack))) {
                return "bench";
            }
        }
        if (slot instanceof BagSlot) {
            return "take_out";
        }
        if (!inventory) {
            if (menu instanceof ArcInventoryMenu) {
                return slot.index == ArcInventoryMenu.SLOT_RESULT ? "craft_all"
                        : slot instanceof CurioWindowSlot || slot.container instanceof Inventory ? "take_off" : "take_back";
            }
            return menu instanceof SocketBenchMenu && slot.index == SocketBenchMenu.SLOT_RESULT ? null : "take_back";
        }
        if (menu instanceof ArcInventoryMenu arc) {
            EquipmentSlot worn = player.getEquipmentSlotForItem(stack);
            if (worn.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && !menu.getSlot(8 - worn.getIndex()).hasItem()) {
                return "equip";
            }
            if (worn == EquipmentSlot.OFFHAND && !menu.getSlot(ArcInventoryMenu.SLOT_OFFHAND).hasItem()) {
                return "offhand";
            }
            if (arc.curios() != null && room(arc, slot, stack)) {
                return "wear";
            }
        }
        if (bag && !Bags.forbidden(stack)) {
            return "bag";
        }
        return menu instanceof ArcInventoryMenu ? slot.getContainerSlot() < Inventory.getSelectionSize() ? "to_inventory" : "to_hotbar" : null;
    }

    private static boolean free(BagMenu menu, int input, ItemStack stack) {
        Slot slot = menu.getSlot(input);
        return !slot.hasItem() && slot.mayPlace(stack);
    }

    /** Quatre-vingts cases a interroger : une fois par objet survole, pas une fois par image. */
    private static boolean room(ArcInventoryMenu menu, Slot slot, ItemStack stack) {
        if (known != slot || !ItemStack.matches(knownStack, stack)) {
            known = slot;
            knownStack = stack.copy();
            knownRoom = menu.curios().hasRoom(stack);
        }
        return knownRoom;
    }

    // ================================================================ le dessin

    /** L'ecran s'ouvre : rien de ce que le precedent disait. */
    static void reset() {
        last = List.of();
        message = null;
        known = null;
        knownStack = ItemStack.EMPTY;
    }

    /** Un mot du serveur, a la place de la ligne. */
    static void say(Component text) {
        message = text;
        messageAt = Util.getMillis();
    }

    /**
     * La ligne, centree sur « centre » et large de « width » au plus ; plusieurs lignes si tout n'y tient pas. Coordonnees de
     * l'ecran. Rien de survole : rien de dessine.
     */
    static void draw(GuiGraphics g, Font font, AbstractContainerScreen<?> screen, int centre, int y, int width) {
        long now = Util.getMillis();
        if (message != null && now - messageAt < MESSAGE) {
            float alpha = Math.min(1.0F, (MESSAGE - (now - messageAt)) / 300.0F);
            int w = font.width(message);
            plate(g, centre - w / 2 - 6, y, w + 12, LINE, alpha);
            g.drawString(font, message, centre - w / 2, y + 3, ink(0xFFD36B, alpha), false);
            return;
        }
        List<Hint> hints = of(screen, screen.getSlotUnderMouse());
        float alpha = 1.0F;
        if (!hints.isEmpty()) {
            last = hints;
            seen = now;
        } else {
            hints = last;
            alpha = 1.0F - (now - seen) / (float) HOLD;
        }
        if (hints.isEmpty() || alpha <= 0.06F) {
            return;
        }
        int at = 0;
        int row = 0;
        while (at < hints.size()) {
            int to = at;
            int total = 0;
            while (to < hints.size() && (to == at || total + GAP + size(font, hints.get(to)) <= width - 10)) {
                total += (to == at ? 0 : GAP) + size(font, hints.get(to));
                to++;
            }
            float scale = Math.min(1.0F, (width - 10) / (float) total);
            line(g, font, hints.subList(at, to), centre, y + row * (LINE + 1), total, scale, alpha);
            at = to;
            row++;
        }
    }

    private static int size(Font font, Hint hint) {
        return font.width(hint.key()) + 6 + 4 + font.width(hint.action());
    }

    private static void line(GuiGraphics g, Font font, List<Hint> hints, int centre, int y, int total, float scale, float alpha) {
        int drawn = Math.round(total * scale);
        plate(g, centre - drawn / 2 - 5, y, drawn + 10, LINE, alpha);
        g.pose().pushPose();
        g.pose().translate(centre - drawn / 2.0F, y + LINE / 2.0F * (1.0F - scale), 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        int x = 0;
        for (Hint hint : hints) {
            int w = font.width(hint.key()) + 6;
            cap(g, x, 1, w, 11, alpha);
            g.drawString(font, hint.key(), x + 3, 3, ink(0xFFE9A8, alpha), false);
            g.drawString(font, hint.action(), x + w + 4, 3, ink(0xE6E8F2, alpha), false);
            x += size(font, hint) + GAP;
        }
        g.pose().popPose();
    }

    private static int ink(int rgb, float alpha) {
        return Math.max(8, Math.round(alpha * 255.0F)) << 24 | rgb;
    }

    /** Le fond : sombre, a demi transparent, les coins rabattus. */
    private static void plate(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        int c = ink(0x101218, alpha * 0.82F);
        g.fill(x + 1, y, x + w - 1, y + h, c);
        g.fill(x, y + 1, x + 1, y + h - 1, c);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    /** Une touche de clavier, vue de face. */
    static void cap(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        g.fill(x + 1, y, x + w - 1, y + h, ink(0x2C303B, alpha));
        g.fill(x, y + 1, x + w, y + h - 1, ink(0x2C303B, alpha));
        g.fill(x + 1, y, x + w - 1, y + 1, ink(0x6B7180, alpha));
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, ink(0x15171D, alpha));
    }

    /** Le message d'au-dessus de la barre d'action, quand un de nos ecrans la couvre. */
    @SubscribeEvent
    public static void onMessage(ClientChatReceivedEvent.System event) {
        if (event.isOverlay() && Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen
                && screen.getMenu() instanceof BagMenu) {
            say(event.getMessage());
            event.setCanceled(true);
        }
    }
}
