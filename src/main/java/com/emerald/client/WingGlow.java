package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * LES LUEURS DES AILES, DESSINEES EN DERNIER (cahier §123). Avec le joueur, elles passaient avant le ciel des shaders :
 * sans ecrire la profondeur il les recouvrait, en l'ecrivant chaque halo y decoupait un disque pale. Comme les effets
 * des armes (ArcFx), elles attendent donc que l'eau, les nuages et les particules soient poses.
 */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID, value = Dist.CLIENT)
final class WingGlow {

    private record Entry(WingAura aura, PoseStack.Pose pose) {
    }

    private static final List<Entry> WAITING = new ArrayList<>();
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(262144));

    private WingGlow() {
    }

    static void add(WingAura aura, PoseStack.Pose pose) {
        if (WAITING.size() < 192) {
            WAITING.add(new Entry(aura, pose.copy()));
        }
    }

    /** Ce qui luit s'ajoute au ciel : la meme force la nuit et a midi laverait les couleurs. */
    static float tone() {
        ClientLevel level = Minecraft.getInstance().level;
        float day = level == null ? 0 : Mth.clamp(Mth.cos(level.getTimeOfDay(1) * Mth.TWO_PI) * 2 + 0.5F, 0, 1);
        return Mth.lerp(day, 0.72F, 0.40F);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || WAITING.isEmpty()) {
            return;
        }
        RenderType type = ModRenderTypes.wing(WingAura.sheet(), ModRenderTypes.Wing.AURA);
        VertexConsumer vc = BUFFER.getBuffer(type);
        float tone = tone();
        for (Entry entry : WAITING) {
            entry.aura.draw(entry.pose, vc, tone, false);
        }
        BUFFER.endBatch(type);
        WAITING.clear();
    }
}
