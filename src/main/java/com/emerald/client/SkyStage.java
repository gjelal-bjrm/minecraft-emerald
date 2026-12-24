package com.emerald.client;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Stage;
import com.emerald.main.EmeraldWeaponsMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * LE MOTEUR DES GRANDS CIELS DANS LE JEU (cahier §133, §134) : l'arene du boss (ArenaSky) et les meteos (WeatherSky) y dessinent
 * tour a tour. Il parle directement a la carte graphique ; ici, on lui prepare le terrain et on remet tout comme le jeu l'a laisse.
 */
final class SkyStage {

    private static final ResourceLocation MASS = ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "textures/fx/arena_mass.png");
    private static final ResourceLocation LIGHT = ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "textures/fx/arena_light.png");

    /** Un seul des deux dessine a la fois : une seule toile. */
    static final Canvas CANVAS = new Canvas();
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
            RenderSystem.activeTexture(GL13.GL_TEXTURE0 + unit);
            RenderSystem.bindTexture(id);
        }

        @Override
        public void volume(int unit, int id) {
            RenderSystem.activeTexture(GL13.GL_TEXTURE0 + unit);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, id);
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

    private SkyStage() {
    }

    /** Les planches se chargent en entrant dans un monde, pas quand le ciel s'ouvre. */
    static void sheets(Minecraft mc) {
        if (!sheets) {
            sheets = true;
            mc.getTextureManager().register(MASS, new SoftSheet(MASS));
            mc.getTextureManager().register(LIGHT, new SoftSheet(LIGHT));
        }
    }

    static boolean ready() {
        return sheets && state >= 0 && !ArenaDump.ON;
    }

    /** Compile un ciel avant qu'on en ait besoin ; faux si la carte graphique n'en veut pas. */
    static boolean warm(String paint, boolean fine) {
        boolean[] taken = new boolean[1];
        run(main(), () -> taken[0] = STAGE.warm(paint, fine));
        return taken[0];
    }

    /** L'image du jeu, telle qu'elle est a cet instant. */
    private static RenderTarget main() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        FRAME.width = main.width;
        FRAME.height = main.height;
        FRAME.target = main.frameBufferId;
        return main;
    }

    /** Met de cote l'image finie : une faille est toute proche, et si l'on y entre, c'est cette image qui se brisera. */
    static void keep() {
        run(main(), () -> STAGE.keep(FRAME));
    }

    /** L'image mise de cote se brise par-dessus celle-ci ; « gone » : de 0 a 1. */
    static void shatter(float gone, float[] tint) {
        run(main(), () -> STAGE.shatter(FRAME, gone, tint[0], tint[1], tint[2]));
    }

    /** Dessine la toile sur l'image du jeu. Rien d'autre ne doit toucher l'ecran entre-temps. */
    static void paint(RenderLevelStageEvent event, float partial, double time) {
        Minecraft mc = Minecraft.getInstance();
        Stage.Frame f = FRAME;
        RenderTarget main = main();
        f.depth = main.getDepthTextureId();
        f.near = 0.05F;
        f.far = mc.gameRenderer.getDepthFar();
        float[] planes = ArenaFar.planes(partial);
        f.farDepth = planes == null ? 0 : ArenaFar.depth();
        f.farNear = planes == null ? 1 : planes[0];
        f.farFar = planes == null ? 2 : planes[1];
        f.veil = 1.0e9F;
        if (WeatherClient.intensity() > 0.02F && !WeatherSky.paints(WeatherClient.current())) {
            float[] veil = WeatherClient.veilFor(WeatherClient.current(), 0.0);
            if (veil != null) {
                f.veil = Math.min(veil[5], mc.gameRenderer.getRenderDistance() * 0.9F) * 0.97F;
            }
        }
        new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix()).get(f.see);
        f.mass = mc.getTextureManager().getTexture(MASS).getId();
        f.light = mc.getTextureManager().getTexture(LIGHT).getId();
        f.blocks = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId();
        f.chests = mc.getTextureManager().getTexture(Sheets.CHEST_SHEET).getId();
        run(main, () -> STAGE.draw(CANVAS, f, time));
    }

    private static void run(RenderTarget main, Runnable work) {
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
            work.run();
        } catch (IOException | RuntimeException e) {
            state = -1;
            LogUtils.getLogger().error("le ciel ne peut pas se dessiner sur cette carte graphique", e);
        } finally {
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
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
