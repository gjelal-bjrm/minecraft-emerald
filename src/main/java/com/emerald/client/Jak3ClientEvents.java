package com.emerald.client;

import com.emerald.entity.KGDeathbotEntity;
import com.emerald.entity.WastelanderEntity;
import com.emerald.init.Jak3Registry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = "emeraldweapons", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class Jak3ClientEvents {

    @SubscribeEvent
    public static void registerScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(com.emerald.menu.ModMenus.SOCKET_BENCH.get(), SocketBenchScreen::new);
        event.register(com.emerald.menu.ModMenus.ARCENCIUM_FORGE.get(), ArcenciumForgeScreen::new);
        event.register(com.emerald.menu.ModMenus.SPECIALIZATION_ALTAR.get(), SpecializationAltarScreen::new);
        event.register(com.emerald.menu.ModMenus.HAVEN_VOTE.get(), HavenVoteScreen::new);
        event.register(com.emerald.menu.ModMenus.WING_WAGER.get(), WingWagerScreen::new);
        event.register(com.emerald.menu.ModMenus.ARC_INVENTORY.get(), ArcInventoryScreen::new);
    }

    /** Les modeles des voitures de Haven, relus a chaque rechargement des ressources. */
    @SubscribeEvent
    public static void registerReloadListeners(
            net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(com.emerald.jak.vehicle.JakVehicleModels.INSTANCE);
        // les portes de Jak 3 (cahier §95) : triangles et animation cuits par tools/jak_door.py
        event.registerReloadListener(HavenDoorModels.INSTANCE);
        // les masques des ailes, pour les reflets des ailes +20 (cahier §96)
        event.registerReloadListener(WingMasks.INSTANCE);
        // les bandes animees de chaque apparence d'ailes, relues au prochain affichage (cahier §97)
        event.registerReloadListener(WingAnims.INSTANCE);
        event.registerReloadListener(WingPaints.INSTANCE);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // le trait du sceptre est dessine par ArcFx, apres l'eau et les nuages (cahier §120)
        event.registerEntityRenderer(Jak3Registry.PRISMATIC_BOLT.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);

        event.registerBlockEntityRenderer(
                com.emerald.block.entity.ModBlockEntities.ARCENCIUM_CHEST.get(),
                ArcenciumChestRenderer::new);

        event.registerBlockEntityRenderer(
                com.emerald.block.entity.ModBlockEntities.OATH_BLADE.get(),
                OathBladeRenderer::new);

        // le ratelier du QG de Haven : le Morph Gun pose dessus
        event.registerBlockEntityRenderer(
                com.emerald.block.entity.ModBlockEntities.HAVEN_GUN_RACK.get(),
                HavenGunRackRenderer::new);

        // les portes de Jak 3 de la ville (cahier §95), et l'iris de ses vitres (§101)
        event.registerBlockEntityRenderer(
                com.emerald.block.entity.ModBlockEntities.HAVEN_DOOR.get(),
                HavenDoorRenderer::new);
        event.registerBlockEntityRenderer(com.emerald.block.entity.ModBlockEntities.HAVEN_WINDOW.get(),
                HavenWindowRenderer::new);

        // la porte precurseur de la victoire du Defi
        event.registerBlockEntityRenderer(
                com.emerald.block.entity.ModBlockEntities.HAVEN_GATE.get(),
                HavenGateRenderer::new);

        // les portails de l'Eclipse (cahier §88)
        event.registerBlockEntityRenderer(
                com.emerald.block.entity.ModBlockEntities.ECLIPSE_PORTAL.get(),
                EclipsePortalRenderer::new);

        // les portails d'Arcencium : Heure Doree, brumes de l'Aurore
        event.registerBlockEntityRenderer(
                com.emerald.block.entity.ModBlockEntities.ARC_PORTAL.get(),
                ArcPortalRenderer::new);

        event.registerEntityRenderer(Jak3Registry.ARCENCIUM_BOLT.get(),
                ArcenciumBoltRenderer::new);

        // voitures de Haven : triangles cuits par tools/jak_vehicle.py
        event.registerEntityRenderer(Jak3Registry.JET_BOARD.get(), com.emerald.jak.board.JetBoardRenderer::new);
        event.registerEntityRenderer(Jak3Registry.JAK_VEHICLE.get(),
                com.emerald.jak.vehicle.JakVehicleRenderer::new);

        event.registerEntityRenderer(Jak3Registry.WASTELANDER.get(),
                ctx -> new MobRenderer<WastelanderEntity, HumanoidModel<WastelanderEntity>>(ctx,
                        new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)), 0.5f) {
                    @Override
                    public ResourceLocation getTextureLocation(WastelanderEntity entity) {
                        return ResourceLocation.withDefaultNamespace("textures/entity/zombie/zombie.png");
                    }
                });

        // les quetes de Haven (lot 3) : les heros, les orbes caches, les cibles du stand de tir
        event.registerEntityRenderer(Jak3Registry.HAVEN_NPC.get(), HavenNpcRenderer::new);
        event.registerEntityRenderer(Jak3Registry.HAVEN_ORB.get(), HavenOrbRenderer::new);
        event.registerEntityRenderer(Jak3Registry.HAVEN_TARGET.get(), HavenTargetRenderer::new);

        event.registerEntityRenderer(Jak3Registry.KG_DEATHBOT.get(),
                ctx -> new MobRenderer<KGDeathbotEntity, HumanoidModel<KGDeathbotEntity>>(ctx,
                        new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)), 0.5f) {
                    @Override
                    public ResourceLocation getTextureLocation(KGDeathbotEntity entity) {
                        return ResourceLocation.withDefaultNamespace("textures/entity/iron_golem/iron_golem.png");
                    }
                });
    }
}