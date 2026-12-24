package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * POUR L'ATELIER SEULEMENT (variable d'environnement EMERALDWEAPONS_ARENE_RELEVE) : l'image finie du jeu, sa profondeur, celle
 * de Distant Horizons et les matrices, dans run/arene/. Le banc d'essai (tools/ArenaBench.java) rejoue le ciel de l'arene
 * dessus en une seconde, avec le vrai moteur, au lieu de deux minutes de jeu.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
public final class ArenaDump {

    public static final boolean ON = System.getenv("EMERALDWEAPONS_ARENE_RELEVE") != null;
    /** Le nom du prochain releve, ou null ; pose par PhotoClient a la place de la prise d'image. */
    static volatile String wanted;

    private ArenaDump() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (!ON || wanted == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        String name = wanted;
        wanted = null;
        try {
            write(name, event);
        } catch (Exception e) {
            LogUtils.getLogger().error("releve de l'arene {}", name, e);
        }
    }

    private static void write(String name, RenderLevelStageEvent event) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width;
        int h = main.height;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        ByteBuffer head = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        head.putInt(w).putInt(h);
        put(head, new Matrix4f(event.getProjectionMatrix()));
        put(head, new Matrix4f(event.getModelViewMatrix()));
        head.putFloat(0.05F).putFloat(mc.gameRenderer.getDepthFar());
        float[] far = ArenaFar.planes(partial);
        head.putFloat(far == null ? 0 : far[0]).putFloat(far == null ? 0 : far[1]);
        Vec3 eye = event.getCamera().getPosition().subtract(ArenaClient.centre());
        head.putDouble(eye.x).putDouble(eye.y).putDouble(eye.z);
        head.putFloat(mc.level.getSunAngle(partial)).putFloat(mc.level.getRainLevel(partial));
        head.putDouble((mc.level.getGameTime() + partial) / 20.0).putFloat(ArenaClient.wind());
        int dh = far == null ? 0 : ArenaFar.depth();
        int[] size = new int[2];
        if (dh > 0) {
            com.mojang.blaze3d.systems.RenderSystem.bindTexture(dh);
            size[0] = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            size[1] = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        }
        head.putInt(size[0]).putInt(size[1]);
        head.clear();
        Path file = Path.of("arene", name + ".bin");
        Files.createDirectories(file.getParent());
        try (FileChannel out = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            out.write(head);
            texture(out, main.getColorTextureId(), w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE);
            texture(out, main.getDepthTextureId(), w, h, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT);
            if (dh > 0) {
                texture(out, dh, size[0], size[1], GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT);
            }
        }
        LogUtils.getLogger().info("releve de l'arene : {} ({} x {}, lointain {} x {}, plans {})", file, w, h, size[0], size[1], java.util.Arrays.toString(far));
    }

    private static void put(ByteBuffer out, Matrix4f m) {
        float[] f = new float[16];
        m.get(f);
        for (float v : f) {
            out.putFloat(v);
        }
    }

    private static void texture(FileChannel out, int id, int w, int h, int format, int type) throws Exception {
        ByteBuffer pixels = MemoryUtil.memAlloc(w * h * 4);
        try {
            com.mojang.blaze3d.systems.RenderSystem.bindTexture(id);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, format, type, pixels);
            while (pixels.hasRemaining()) {
                out.write(pixels);
            }
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }
}
