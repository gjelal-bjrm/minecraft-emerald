package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.menu.bag.BagMenu;
import com.emerald.network.BagTabsPayload;
import com.emerald.network.OpenArcInventoryPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * La touche E ouvre l'inventaire d'Arcencium (cahier §111).
 *
 * Le jeu ouvre son inventaire cote client, sans rien demander au serveur. Le notre est
 * un menu du serveur (le sac et les cases d'artefacts y vivent) : quand le jeu veut
 * afficher son inventaire, on l'en empeche et l'on demande le notre. Seul l'ecran de
 * l'inventaire du jeu est detourne -- pas celui du mode creatif, pas les ecrans des
 * autres mods qui en heriteraient --, et le bouton du livre vert le laisse passer une
 * fois (openClassic).
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class ArcInventoryClient {

    /** La prochaine ouverture de l'inventaire du jeu passe : on l'a demandee. */
    private static boolean classic;

    /** Notre inventaire a ete ouvert ; un coffre a ete ouvert, un sac au dos : les deux fiches du Guide (cahier §132). */
    private static boolean opened;
    private static boolean looted;

    private ArcInventoryClient() {
    }

    public static boolean opened() {
        return opened;
    }

    public static boolean looted() {
        return looted;
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        Screen next = event.getNewScreen();
        opened |= next instanceof ArcInventoryScreen;
        if (next instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen && Minecraft.getInstance().player != null) {
            looted |= com.emerald.menu.bag.Bags.worn(Minecraft.getInstance().player).stream()
                    .anyMatch(stack -> com.emerald.menu.bag.Bags.isContainer(stack) || net.minecraft.core.registries.BuiltInRegistries.ITEM
                            .getKey(stack.getItem()).getNamespace().equals("sophisticatedbackpacks"));
        }
        if (next == null || next.getClass() != InventoryScreen.class) {
            return;
        }
        if (classic) {
            classic = false;
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.gameMode == null || minecraft.getConnection() == null
                || minecraft.gameMode.hasInfiniteItems() || minecraft.player.isSpectator()) {
            return;
        }
        event.setCanceled(true);
        PacketDistributor.sendToServer(OpenArcInventoryPayload.INSTANCE);
    }

    /** Le livre vert : fermer notre ecran, ouvrir celui du jeu (livre de recettes, effets). */
    public static void openClassic() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        minecraft.player.closeContainer();
        classic = true;
        minecraft.setScreen(new InventoryScreen(minecraft.player));
        classic = false;
    }

    /** La liste des cases d'artefacts, quand elle change ecran ouvert. */
    public static void acceptCurioLayout(com.emerald.network.CurioLayoutPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.containerMenu instanceof com.emerald.menu.ArcInventoryMenu menu
                && menu.containerId == payload.containerId() && menu.curios() != null) {
            menu.curios().setRefs(payload.refs());
        }
    }

    /** Les icones des onglets du panneau du sac, pour le menu ouvert. */
    public static void acceptTabs(BagTabsPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.containerMenu instanceof BagMenu menu
                && menu.containerId == payload.containerId() && menu.bag() != null) {
            menu.bag().setIcons(payload.icons());
        }
    }
}
