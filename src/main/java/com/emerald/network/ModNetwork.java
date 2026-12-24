package com.emerald.network;

import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.weapons.ArcenciumScepterItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public class ModNetwork {

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(ScepterFirePayload.TYPE, ScepterFirePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        onFireRequest(player);
                    }
                }));

        registrar.playToClient(ProbeInfoPayload.TYPE, ProbeInfoPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.ProbeHudClient.accept(payload)));

        registrar.playToClient(GameSyncPayload.TYPE, GameSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.GameHudClient.accept(payload)));

        registrar.playToClient(ArenaSyncPayload.TYPE, ArenaSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.ArenaClient.accept(payload)));

        registrar.playToClient(ArenaFxPayload.TYPE, ArenaFxPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.ArenaClient.accept(payload)));

        registrar.playToClient(QuestPayload.TYPE, QuestPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.QuestHudClient.accept(payload)));

        registrar.playToClient(StreakPayload.TYPE, StreakPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.StreakHudClient.accept(payload)));

        registrar.playToClient(VeinSyncPayload.TYPE, VeinSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.VeinHudClient.accept(payload)));

        registrar.playToClient(WeatherSyncPayload.TYPE, WeatherSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.WeatherClient.accept(payload)));

        registrar.playToClient(WeatherPulsePayload.TYPE, WeatherPulsePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.WeatherAtmosphere.accept(payload)));

        registrar.playToClient(RiftSyncPayload.TYPE, RiftSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.RiftClient.accept(payload)));

        registrar.playToClient(RiftSightPayload.TYPE, RiftSightPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.RiftClient.sight(payload)));

        registrar.playToClient(FissureSyncPayload.TYPE, FissureSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.FissureRenderer.accept(payload)));

        registrar.playToClient(WeatherFxPayload.TYPE, WeatherFxPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.WeatherFxClient.accept(payload)));

        registrar.playToClient(WeaponFxPayload.TYPE, WeaponFxPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.ArcFx.accept(payload)));

        registrar.playToClient(StormStrikePayload.TYPE, StormStrikePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.StormArcRenderer.accept(payload)));

        registrar.playToClient(WingsSyncPayload.TYPE, WingsSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.WingsClient.accept(payload)));

        registrar.playToClient(AnchorPulsePayload.TYPE, AnchorPulsePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.AnchorPulseRenderer.accept(payload)));

        registrar.playToClient(HeroSyncPayload.TYPE, HeroSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.HeroHudClient.accept(payload)));

        registrar.playToClient(DamagePopPayload.TYPE, DamagePopPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.DamagePopClient.accept(payload)));

        registrar.playToServer(HeroSpendPayload.TYPE, HeroSpendPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        onSpendRequest(player, payload);
                    }
                }));

        registrar.playToServer(ArtifactActionPayload.TYPE, ArtifactActionPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        switch (payload.action()) {
                            case DOUBLE_JUMP -> com.emerald.artifact.ArtifactActions.doubleJump(player);
                            case RETURN -> com.emerald.artifact.ArtifactActions.returnHome(player);
                            case WINGS_FLIGHT -> com.emerald.specialization.WingsFlight.start(player);
                        }
                    }
                }));

        // une fleche de la croix du Morph Gun : le serveur revalide tout et choisit la forme
        registrar.playToServer(com.emerald.jak.gun.GunSelectPayload.TYPE,
                com.emerald.jak.gun.GunSelectPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        com.emerald.jak.gun.MorphGunKeeper.onSelectRequest(player, payload);
                    }
                }));

        // la gachette du Morph Gun (clic gauche tenu ou relache) : le serveur revalide tout (GunFire)
        registrar.playToServer(com.emerald.jak.gun.GunTriggerPayload.TYPE,
                com.emerald.jak.gun.GunTriggerPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        com.emerald.jak.gun.GunFire.onTrigger(player, payload.down());
                    }
                }));

        // la detonation d'une Super Nova : eclair blanc et secousse chez les clients proches
        // le titre de la premiere arrivee dans Haven, joue quand le client peut le montrer
        registrar.playToClient(com.emerald.haven.journey.HavenTitlePayload.TYPE,
                com.emerald.haven.journey.HavenTitlePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.HavenJourneyClient.accept(payload)));

        // les pages de l'agenda de Haven, ouvertes dans l'ecran de livre
        registrar.playToClient(com.emerald.haven.journey.HavenAgendaPayload.TYPE,
                com.emerald.haven.journey.HavenAgendaPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.HavenAgendaClient.accept(payload)));

        registrar.playToClient(com.emerald.jak.gun.GunNovaPayload.TYPE,
                com.emerald.jak.gun.GunNovaPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.jak.gun.GunNovaClient.accept(payload)));

        // les traces des tirs instantanes du Morph Gun (Scatter Gun, Vulcan Fury)
        registrar.playToClient(com.emerald.jak.gun.GunTracePayload.TYPE,
                com.emerald.jak.gun.GunTracePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.jak.gun.GunClient.accept(payload)));

        // la touche E : l'inventaire d'Arcencium, ouvert par le serveur (cahier §111)
        registrar.playToServer(OpenArcInventoryPayload.TYPE, OpenArcInventoryPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()) {
                        com.emerald.menu.ArcInventoryMenu.open(player);
                    }
                }));

        // Alt+clic : une pile rangee dans le sac porte, de tout ecran de conteneur (cahier §112)
        registrar.playToServer(QuickStashPayload.TYPE, QuickStashPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player && player.isAlive()) {
                        com.emerald.menu.bag.QuickStash.stash(player, payload.containerId(), payload.slot(),
                                payload.bulk());
                    }
                }));

        // les munitions des sacs : l'arc se bande chez le client sans fleche dans l'inventaire (cahier §111)
        registrar.playToClient(BagAmmoPayload.TYPE, BagAmmoPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> com.emerald.item.BagAmmo.accept(payload)));

        // les cases d'artefacts de l'inventaire d'Arcencium, quand elles changent ecran ouvert (cahier §111)
        registrar.playToClient(CurioLayoutPayload.TYPE, CurioLayoutPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.ArcInventoryClient.acceptCurioLayout(payload)));

        // les onglets du panneau du sac : l'icone de chaque sac porte (cahier §111)
        registrar.playToClient(BagTabsPayload.TYPE, BagTabsPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.ArcInventoryClient.acceptTabs(payload)));

        // la touche du JET-Board : le serveur la sort sous les pieds, ou la range (cahier §100)
        registrar.playToServer(JetBoardTogglePayload.TYPE, JetBoardTogglePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        com.emerald.jak.board.JetBoard.toggle(player);
                    }
                }));

        // « changer de zone de survol » : seul le conducteur bascule sa voiture,
        // et c'est le serveur qui decide (la donnee d'entite du mode suit)
        registrar.playToServer(VehicleModePayload.TYPE, VehicleModePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player
                            && player.getVehicle() instanceof com.emerald.jak.vehicle.JakVehicleEntity car
                            && car.getControllingPassenger() == player) {
                        car.toggleMode();
                    }
                }));

        // l'equilibre de la voiture d'un joueur : son client la simule, le serveur le
        // publie a tous, seulement si l'expediteur la conduit (VehicleAttitude)
        registrar.playToServer(com.emerald.jak.vehicle.VehicleAttitudePayload.TYPE,
                com.emerald.jak.vehicle.VehicleAttitudePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player
                            && player.getVehicle() instanceof com.emerald.jak.vehicle.JakVehicleEntity car
                            && car.getControllingPassenger() == player) {
                        car.acceptDriverAttitude(payload.pitch(), payload.roll());
                    }
                }));

        // l'objectif du moment (cahier §126)
        registrar.playToClient(com.emerald.guide.ObjectivePayload.TYPE, com.emerald.guide.ObjectivePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> com.emerald.client.guide.ObjectiveHud.accept(payload)));
        // le contrat facultatif du moment (cahier §131)
        registrar.playToClient(com.emerald.guide.ContractPayload.TYPE, com.emerald.guide.ContractPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> com.emerald.client.guide.ObjectiveHud.accept(payload)));

        // turbo, glisse, figure : ce que montre la monture d'un joueur (RideFxPayload)
        registrar.playToServer(RideFxPayload.TYPE, RideFxPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player().getVehicle() instanceof com.emerald.jak.vehicle.JakVehicleEntity car
                            && car.getControllingPassenger() == context.player()) {
                        car.setFx(payload.fx() & 3);
                    } else if (context.player().getVehicle() instanceof com.emerald.jak.board.JetBoardEntity board
                            && board.getControllingPassenger() == context.player()) {
                        board.setFx(payload.fx() & 0xFFF);
                    }
                }));

        // le choc de la voiture d'un joueur, entendu par son client : le serveur le joue pour
        // tous, seulement si l'expediteur la conduit (VehicleImpacts.reported)
        registrar.playToServer(com.emerald.jak.vehicle.VehicleCrashPayload.TYPE,
                com.emerald.jak.vehicle.VehicleCrashPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        com.emerald.jak.vehicle.VehicleImpacts.reported(player, payload.force());
                    }
                }));

        // les quetes de Haven (lot 3) : les reperes des quetes, la bourse d'orbes, la boutique de Tess
        registrar.playToClient(QuestMarkersPayload.TYPE, QuestMarkersPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.QuestMarkersClient.accept(payload)));
        registrar.playToClient(HavenOrbsPayload.TYPE, HavenOrbsPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.HavenOrbsHud.accept(payload)));
        registrar.playToClient(HavenShopPayload.TYPE, HavenShopPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.client.HavenShopClient.accept(payload)));
        registrar.playToServer(HavenShopBuyPayload.TYPE, HavenShopBuyPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        com.emerald.haven.quest.HavenShop.buy(player, payload.article());
                    }
                }));

        // le souffle d'une explosion sur la voiture d'un joueur : c'est son client qui l'applique
        registrar.playToClient(com.emerald.jak.vehicle.VehicleImpulsePayload.TYPE,
                com.emerald.jak.vehicle.VehicleImpulsePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.emerald.jak.vehicle.JakVehicleClient.acceptImpulse(payload)));
    }

    /**
     * Le serveur revalide tout : l'objet tenu, puis la cadence et la fatigue,
     * qui sont gerees par l'objet lui-meme. Un client modifie qui enverrait le
     * paquet en rafale n'obtiendrait rien de plus qu'un joueur normal.
     */
    private static void onFireRequest(ServerPlayer player) {
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (stack.getItem() instanceof ArcenciumScepterItem) {
            ArcenciumScepterItem.tryFire(player, stack);
        }
    }

    /**
     * Le serveur place les points, ou refuse.
     *
     * Il revalide TOUT : le numero de voie, la quantite, les points libres et
     * le plafond. La fiche repart ensuite dans tous les cas, y compris quand
     * rien n'a ete place -- c'est ce qui remet l'ecran d'accord avec la verite
     * apres un clic refuse.
     */
    private static void onSpendRequest(ServerPlayer player,
                                       com.emerald.network.HeroSpendPayload payload) {
        com.emerald.hero.HeroStat[] all = com.emerald.hero.HeroStat.values();
        int which = payload.stat();
        if (which < 0 || which >= all.length) {
            return;
        }
        int amount = Math.max(1, Math.min(com.emerald.hero.HeroStat.MAX_PATH,
                payload.amount()));
        if (com.emerald.hero.HeroLevel.spend(player, all[which], amount) > 0) {
            com.emerald.hero.HeroEvents.apply(player);
        }
        com.emerald.hero.HeroEvents.sync(player);
    }
}
