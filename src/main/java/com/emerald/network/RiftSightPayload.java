package com.emerald.network;

import com.emerald.main.EmeraldWeaponsMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Le lieu d'arrivee d'une faille, en blocs et en lumiere (weather/RiftSight). Envoye une fois a chacun.
 *
 * @param x      le pied de la fenetre dans la photo, depuis son coin
 * @param turn   de combien tourner le regard, en radians
 * @param biome  son rang au registre : la couleur de l'herbe et des feuilles
 * @param states les blocs presents ; « cells » en donne le rang (0 : de l'air), x d'abord, puis z, puis y
 * @param light  ciel et lampes, quatre bits chacun
 */
public record RiftSightPayload(int id, int wide, int tall, float x, float y, float z, float turn, int biome,
                               List<Integer> states, byte[] cells, byte[] light) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<RiftSightPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "rift_sight"));

    public static final StreamCodec<ByteBuf, RiftSightPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                ByteBufCodecs.VAR_INT.encode(buf, p.id());
                buf.writeByte(p.wide());
                buf.writeByte(p.tall());
                buf.writeFloat(p.x());
                buf.writeFloat(p.y());
                buf.writeFloat(p.z());
                buf.writeFloat(p.turn());
                ByteBufCodecs.VAR_INT.encode(buf, p.biome());
                ByteBufCodecs.VAR_INT.encode(buf, p.states().size());
                for (int state : p.states()) {
                    ByteBufCodecs.VAR_INT.encode(buf, state);
                }
                buf.writeBytes(p.cells());
                buf.writeBytes(p.light());
            },
            buf -> {
                int id = ByteBufCodecs.VAR_INT.decode(buf);
                int wide = buf.readByte();
                int tall = buf.readByte();
                float x = buf.readFloat();
                float y = buf.readFloat();
                float z = buf.readFloat();
                float turn = buf.readFloat();
                int biome = ByteBufCodecs.VAR_INT.decode(buf);
                int n = ByteBufCodecs.VAR_INT.decode(buf);
                List<Integer> states = new ArrayList<>(Math.min(n, 255));
                for (int i = 0; i < n; i++) {
                    states.add(ByteBufCodecs.VAR_INT.decode(buf));
                }
                byte[] cells = new byte[Math.max(0, wide) * Math.max(0, tall) * Math.max(0, wide)];
                byte[] light = new byte[cells.length];
                buf.readBytes(cells);
                buf.readBytes(light);
                return new RiftSightPayload(id, wide, tall, x, y, z, turn, biome, states, cells, light);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
