package com.emerald.client;

import com.emerald.client.arena.Abyss;
import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Cyclone;
import com.emerald.client.arena.Daylight;
import com.emerald.client.arena.Eruption;
import com.emerald.client.arena.Foundry;
import com.emerald.client.arena.Phenomenon;
import com.emerald.client.arena.Strikes;
import com.emerald.game.ArenaTheme;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.weather.Weather;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;


/**
 * LE CIEL DE L'ARENE DANS LE JEU (cahier §133) : le phenomene du boss, visible de tout le pays, et l'air de son arene.
 *
 * IL SE DESSINE EN DERNIER, a l'etape AFTER_LEVEL : le pack de shaders a rendu son image et la profondeur du monde est encore
 * la. Pendant le monde, un pack n'accepte que ses propres programmes ; le seul sans brouillard ni eclairage (celui des yeux
 * d'araignee) ne sait qu'AJOUTER de la lumiere -- la cendre noire y devenait blanche (mesure le 24 decembre).
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class ArenaSky {

    private static final Phenomenon[] SCENES = {new Eruption(), new Abyss(), new Foundry(), new Cyclone()};
    private ArenaSky() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        SkyStage.sheets(mc);
        if (!mc.isPaused()) {
            ArenaClient.tick();
            ArenaAmbience.tick(mc);
            ArenaCard.tick(mc);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ArenaClient.leave();
        ArenaAmbience.leave();
        ArenaCard.leave();
    }

    /** Pas d'etiquette au-dessus du geant quand on le vise : sa barre et sa carte disent deja son nom. */
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (ArenaClient.active() && EntityType.getKey(event.getEntity().getType()).toString().equals(ArenaClient.boss())
                && ArenaClient.away(event.getEntity().position()) < 200.0) {
            event.setCanRender(TriState.FALSE);
        }
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !SkyStage.ready() || !ArenaClient.active()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 eye = event.getCamera().getPosition();
        Vec3 at = eye.subtract(ArenaClient.centre());
        double time = (mc.level.getGameTime() + partial) / 20.0;
        Canvas c = SkyStage.CANVAS;
        Weather weather = WeatherClient.current();
        double dark = weather == Weather.ECLIPSE ? 0.8 * WeatherClient.intensity() : 0.0;
        Daylight.set(c, mc.level.getSunAngle(partial), Math.max(dark, 0.55 * mc.level.getRainLevel(partial)), ArenaClient.wind());
        c.begin(at.x, at.y, at.z);
        c.mood.inside = ArenaClient.inside(eye);
        ArenaTheme theme = ArenaClient.theme();
        SCENES[theme.ordinal()].draw(c, time, ArenaClient.grow(partial), ArenaClient.rage(), ArenaClient.fall(partial));
        // LES DANGERS, par-dessus : le serveur a dit ou et quand (game/ArenaHazards)
        ArenaClient.strikes().draw(c, time, (theme.color >> 16 & 255) / 255.0F, (theme.color >> 8 & 255) / 255.0F, (theme.color & 255) / 255.0F);
        if (theme == ArenaTheme.DESERT && ArenaClient.life() > 0 && !ArenaClient.won()) {
            Strikes.devils(c, time, c.mood.inside, ArenaClient.rage());
        }

        SkyStage.paint(event, partial, time);
    }
}
