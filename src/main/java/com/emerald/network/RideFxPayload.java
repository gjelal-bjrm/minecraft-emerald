package com.emerald.network;

import com.emerald.main.EmeraldWeaponsMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Ce que fait la monture que ce joueur conduit -- turbo, glisse, figure --, pour que les autres le voient et l'entendent
 * (cahier §125). C'est son client qui simule la voiture ou la planche : sans ce paquet, personne d'autre n'en saurait rien.
 * Le serveur ne fait que le poser dans la donnee d'entite, si l'expediteur la conduit bien.
 */
public record RideFxPayload(int fx) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<RideFxPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "ride_fx"));

    public static final StreamCodec<ByteBuf, RideFxPayload> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(RideFxPayload::new, RideFxPayload::fx);

    @Override
    public CustomPacketPayload.Type<RideFxPayload> type() {
        return TYPE;
    }
}
