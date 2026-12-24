package com.emerald.client;

import com.emerald.client.arena.Abyss;
import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Cyclone;
import com.emerald.client.arena.Daylight;
import com.emerald.client.arena.Eruption;
import com.emerald.client.arena.Foundry;
import com.emerald.client.arena.Phenomenon;
import com.emerald.client.arena.Stage;
import com.emerald.client.arena.Strikes;
import com.emerald.game.ArenaTheme;
import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.weather.Weather;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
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
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * LE CIEL DE L'ARENE DANS LE JEU (cahier §133) : le phenomene du boss, visible de tout le pays, et l'air de son arene.
 *
 * IL SE DESSINE EN DERNIER, a l'etape AFTER_LEVEL : le pack de shaders a rendu son image et la profondeur du monde est encore
 * la. Pendant le monde, un pack n'accepte que ses propres programmes ; le seul sans brouillard ni eclairage (celui des yeux
 * d'araignee) ne sait qu'AJOUTER de la lumiere -- la cendre noire y devenait blanche (mesure le 24 decembre).
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class ArenaSky {

    private static final ResourceLocation MASS = ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "textures/fx/arena_mass.png");
    private static final ResourceLocation LIGHT = ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "textures/fx/arena_light.png");

    private static final Phenomenon[] SCENES = {new Eruption(), new Abyss(), new Foundry(), new Cyclone()};
    private static final Canvas CANVAS = new Canvas();
    private static final Stage.Frame FRAME = new Stage.Frame();
    private static final Stage STAGE = new Stage(new Stage.Host() {
        @Override
        public String text(String name) throws IOException {
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(
                    ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "shaders/arena/" + name))) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }

        @Override
        public void texture(int unit, int id) {
            RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0 + unit);
            RenderSystem.bindTexture(id);
        }

        @Override
        public void blend(boolean over, boolean add) {
            if (over || add) {
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(GL11.GL_ONE, over ? GL11.GL_ONE_MINUS_SRC_ALPHA : GL11.GL_ONE);
            } else {
                RenderSystem.disableBlend();
            }
        }
    });

    /** 0 : pas encore ouvert ; 1 : pret ; -1 : la carte graphique a refuse, on ne dessine rien. */
    private static int state;
    private static boolean sheets;

    private ArenaSky() {
    }

    /** Les planches se chargent en entrant dans un monde, pas quand le ciel s'ouvre. */
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (!sheets) {
            sheets = true;
            mc.getTextureManager().register(MASS, new SoftSheet(MASS));
            mc.getTextureManager().register(LIGHT, new SoftSheet(LIGHT));
        }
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
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !sheets || state < 0 || ArenaDump.ON || !ArenaClient.active()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 eye = event.getCamera().getPosition();
        Vec3 at = eye.subtract(ArenaClient.centre());
        double time = (mc.level.getGameTime() + partial) / 20.0;
        Canvas c = CANVAS;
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

        Stage.Frame f = FRAME;
        RenderTarget main = mc.getMainRenderTarget();
        f.width = main.width;
        f.height = main.height;
        f.target = main.frameBufferId;
        f.depth = main.getDepthTextureId();
        f.near = 0.05F;
        f.far = mc.gameRenderer.getDepthFar();
        float[] planes = ArenaFar.planes(partial);
        f.farDepth = planes == null ? 0 : ArenaFar.depth();
        f.farNear = planes == null ? 1 : planes[0];
        f.farFar = planes == null ? 2 : planes[1];
        f.veil = 1.0e9F;
        if (WeatherClient.intensity() > 0.02F) {
            float[] veil = WeatherClient.veilFor(weather, 0.0);
            if (veil != null) {
                f.veil = Math.min(veil[5], mc.gameRenderer.getRenderDistance() * 0.9F) * 0.97F;
            }
        }
        new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix()).get(f.see);
        f.mass = mc.getTextureManager().getTexture(MASS).getId();
        f.light = mc.getTextureManager().getTexture(LIGHT).getId();
        paint(c, f, time, main);
    }

    /** Le moteur parle directement a la carte : on lui prepare le terrain, et on remet tout comme le jeu l'a laisse. */
    private static void paint(Canvas c, Stage.Frame f, double time, RenderTarget main) {
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        BufferUploader.reset();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.disableScissor();
        try {
            if (state == 0) {
                STAGE.open();
                state = 1;
            }
            STAGE.draw(c, f, time);
        } catch (IOException | RuntimeException e) {
            state = -1;
            LogUtils.getLogger().error("le ciel de l'arene ne peut pas se dessiner sur cette carte graphique", e);
        } finally {
            RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
            GlStateManager._glUseProgram(program);
            BufferUploader.reset();
            main.bindWrite(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }
}
