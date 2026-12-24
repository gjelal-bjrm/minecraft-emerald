package com.emerald.guide;

import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * L'objectif du moment d'un joueur (cahier §126), du serveur a son ecran.
 *
 * @param key      ce qu'on lui demande, en un mot ; vide : rien
 * @param title    la ligne a lire
 * @param detail   comment s'y prendre, montre le temps de le lire
 * @param target   ou aller (BlockPos.asLong), 0 sans lieu
 * @param progress l'avancee de 0 a 1, -1 sans mesure
 */
public record ObjectivePayload(String key, Component title, Component detail, long target, float progress) implements CustomPacketPayload {

    public static final ObjectivePayload NONE = new ObjectivePayload("", Component.empty(), Component.empty(), 0L, -1.0F);

    public static final CustomPacketPayload.Type<ObjectivePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "objective"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ObjectivePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ObjectivePayload::key,
            ComponentSerialization.STREAM_CODEC, ObjectivePayload::title,
            ComponentSerialization.STREAM_CODEC, ObjectivePayload::detail,
            ByteBufCodecs.VAR_LONG, ObjectivePayload::target,
            ByteBufCodecs.FLOAT, ObjectivePayload::progress,
            ObjectivePayload::new);

    @Override
    public CustomPacketPayload.Type<ObjectivePayload> type() {
        return TYPE;
    }
}
