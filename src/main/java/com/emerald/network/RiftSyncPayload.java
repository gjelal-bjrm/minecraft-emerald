package com.emerald.network;

import com.emerald.main.EmeraldWeaponsMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Les failles de la Dechirure, telles que le serveur les tient (weather/Rifts). La liste entiere, chaque fois qu'elle change et
 * une fois par seconde : quelques failles, le cout est nul, et le client n'a rien a deviner.
 */
public record RiftSyncPayload(List<Entry> rifts) implements CustomPacketPayload {

    /**
     * @param id   le meme toute sa vie : le client sait laquelle s'ouvre et laquelle vient de se refermer
     * @param kind le rang de sa sorte (weather/Rifts.Kind)
     * @param y    son pied
     * @param age  depuis combien de tiques l'air est fendu ; « open » : depuis combien elle a cede, -1 tant qu'elle est fermee
     * @param left ce qu'il lui reste
     */
    public record Entry(int id, int kind, double x, double y, double z, int age, int open, int left) {

        public static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.of(
                (buf, e) -> {
                    ByteBufCodecs.VAR_INT.encode(buf, e.id());
                    buf.writeByte(e.kind());
                    buf.writeDouble(e.x());
                    buf.writeDouble(e.y());
                    buf.writeDouble(e.z());
                    ByteBufCodecs.VAR_INT.encode(buf, e.age());
                    buf.writeInt(e.open());
                    ByteBufCodecs.VAR_INT.encode(buf, e.left());
                },
                buf -> new Entry(ByteBufCodecs.VAR_INT.decode(buf), buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        ByteBufCodecs.VAR_INT.decode(buf), buf.readInt(), ByteBufCodecs.VAR_INT.decode(buf)));
    }

    public static final CustomPacketPayload.Type<RiftSyncPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(
                    EmeraldWeaponsMod.MODID, "rift_sync"));

    public static final StreamCodec<ByteBuf, RiftSyncPayload> STREAM_CODEC =
            StreamCodec.composite(
                    Entry.STREAM_CODEC.apply(ByteBufCodecs.list()), RiftSyncPayload::rifts,
                    RiftSyncPayload::new);

    @Override
    public CustomPacketPayload.Type<RiftSyncPayload> type() {
        return TYPE;
    }
}
