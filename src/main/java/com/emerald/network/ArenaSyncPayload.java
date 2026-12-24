package com.emerald.network;

import com.emerald.main.EmeraldWeaponsMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * L'arene du boss, pour le ciel, l'ambiance et l'interface (cahier §133).
 *
 * @param pos   le centre du sol de l'arene, ou 0 : pas d'arene
 * @param theme l'ordinal d'ArenaTheme
 * @param since quand elle s'est levee (heure de jeu) : le phenomene grandit depuis
 * @param won   quand le boss est tombe, ou 0
 * @param wind  l'angle du vent, en travers du regard de qui vient du village
 * @param life  ce qu'il reste de vie au boss, en centiemes ; -1 tant qu'il n'est pas la
 * @param boss  l'identifiant du boss : son nom s'affiche quand on l'approche
 */
public record ArenaSyncPayload(long pos, int theme, long since, long won, float wind, int life, String boss) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<ArenaSyncPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "arena_sync"));

    public static final StreamCodec<ByteBuf, ArenaSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeLong(p.pos());
                buf.writeByte(p.theme());
                buf.writeLong(p.since());
                buf.writeLong(p.won());
                buf.writeFloat(p.wind());
                buf.writeByte(p.life());
                net.minecraft.network.Utf8String.write(buf, p.boss(), 128);
            },
            buf -> new ArenaSyncPayload(buf.readLong(), buf.readByte(), buf.readLong(), buf.readLong(), buf.readFloat(), buf.readByte(),
                    net.minecraft.network.Utf8String.read(buf, 128)));

    @Override
    public CustomPacketPayload.Type<ArenaSyncPayload> type() {
        return TYPE;
    }
}
