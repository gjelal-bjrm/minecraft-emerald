package com.emerald.network;

import com.emerald.main.EmeraldWeaponsMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Un danger de l'arene s'annonce (cahier §133) : le client en dessine l'annonce, puis le coup, a l'heure dite. Un seul
 * paquet par danger ; tout le reste se calcule.
 *
 * @param kind   voir game/ArenaPaths
 * @param x,y,z  sa place, le centre du sol de l'arene pour origine
 * @param size   jusqu'ou il touche
 * @param angle  sa direction (la fissure ; d'ou vient la bombe)
 * @param length la longueur de la fissure ; la hauteur du trou au-dessus du sol ; pour une bombe, 1 sous un plafond
 * @param born   quand il s'annonce, en heure de jeu
 * @param hit    quand il frappe
 */
public record ArenaFxPayload(int kind, float x, float y, float z, float size, float angle, float length, long born, long hit)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ArenaFxPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "arena_fx"));

    public static final StreamCodec<ByteBuf, ArenaFxPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeByte(p.kind());
                buf.writeFloat(p.x());
                buf.writeFloat(p.y());
                buf.writeFloat(p.z());
                buf.writeFloat(p.size());
                buf.writeFloat(p.angle());
                buf.writeFloat(p.length());
                buf.writeLong(p.born());
                buf.writeLong(p.hit());
            },
            buf -> new ArenaFxPayload(buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readLong(), buf.readLong()));

    @Override
    public CustomPacketPayload.Type<ArenaFxPayload> type() {
        return TYPE;
    }
}
