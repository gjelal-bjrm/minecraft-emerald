package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Prepare et greffe {@link ArcenciumArmorLayer}.
 *
 * Les deux modeles declares ici sont des coques LEGEREMENT PLUS LARGES que
 * l'armure : 1,15 contre 1,0 pour la couche exterieure, 0,65 contre 0,5 pour
 * l'interieure. Sans ce decalage, la coque lumineuse partage exactement la
 * geometrie de l'armure et perd le test de profondeur des qu'on tourne autour
 * du personnage -- les fissures ne s'allument alors que sous certains angles.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT,
        bus = EventBusSubscriber.Bus.MOD)
public class ArcenciumArmorClient {

    private static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "arcencium_glow");

    public static final ModelLayerLocation GLOW_OUTER = new ModelLayerLocation(MODEL, "outer");
    public static final ModelLayerLocation GLOW_INNER = new ModelLayerLocation(MODEL, "inner");
    /** Les os seuls, sans gonflement : la lueur des pieces ameliorees s'y accroche (cahier §116). */
    public static final ModelLayerLocation BONES = new ModelLayerLocation(MODEL, "bones");

    @SubscribeEvent
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(GLOW_OUTER, () -> LayerDefinition.create(
                HumanoidModel.createMesh(new CubeDeformation(1.15F), 0.0F), 64, 32));
        event.registerLayerDefinition(GLOW_INNER, () -> LayerDefinition.create(
                HumanoidModel.createMesh(new CubeDeformation(0.65F), 0.0F), 64, 32));
        event.registerLayerDefinition(BONES, () -> LayerDefinition.create(
                HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F), 64, 32));
    }

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        UpgradeArmorLayer.forget();
        HumanoidModel<AbstractClientPlayer> inner =
                new HumanoidModel<>(event.getEntityModels().bakeLayer(GLOW_INNER));
        HumanoidModel<AbstractClientPlayer> outer =
                new HumanoidModel<>(event.getEntityModels().bakeLayer(GLOW_OUTER));
        HumanoidModel<AbstractClientPlayer> bones = new HumanoidModel<>(event.getEntityModels().bakeLayer(BONES));

        for (var skin : event.getSkins()) {
            LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer =
                    event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new ArcenciumArmorLayer(renderer, inner, outer));
                renderer.addLayer(new UpgradeArmorLayer<>(renderer, bones));
                // les ailes de specialisation, dans le dos
                renderer.addLayer(new WingsLayer<>(renderer));
            }
        }
        armMonsters(event, bones);
    }

    /**
     * L'armure amelioree brille sur TOUT ce qui en porte une, mannequins et monstres du modpack compris :
     * on greffe le calque partout ou le modele est un humanoide, sans citer personne. L'arme, elle, n'a pas
     * besoin de calque : sa lueur est dans le rendu de l'objet (ItemRendererMixin).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void armMonsters(EntityRenderersEvent.AddLayers event, HumanoidModel bones) {
        for (net.minecraft.world.entity.EntityType<?> type : event.getEntityTypes()) {
            net.minecraft.client.renderer.entity.EntityRenderer<?> renderer;
            try {
                renderer = event.getRenderer((net.minecraft.world.entity.EntityType) type);
            } catch (RuntimeException ignored) {
                continue;               // un type sans rendu vivant : on passe
            }
            if (renderer instanceof LivingEntityRenderer<?, ?> living && living.getModel() instanceof HumanoidModel) {
                ((LivingEntityRenderer) living).addLayer(new UpgradeArmorLayer((RenderLayerParent) living, bones));
            }
        }
    }
}
