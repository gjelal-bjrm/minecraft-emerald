package com.emerald.network;

import com.emerald.main.EmeraldWeaponsMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Un evenement de meteo que les clients dessinent eux-memes (cahier §115) : un meteore qui tombe
 * (le point vise, l'oblique, la duree de la chute), l'annonce d'un choc de gravite, le choc, et le passage d'une faille.
 */
public record WeatherFxPayload(int kind, double x, double y, double z, double a, double b, int ticks)
        implements CustomPacketPayload {

    public static final int METEOR = 0;
    public static final int GRAVITY_WARN = 1;
    public static final int GRAVITY_SHOCK = 2;
    /** On vient de passer une faille : l'image d'avant se brise. « a » : la sorte de faille (weather/Rifts.Kind). */
    public static final int RIFT_JUMP = 3;

    public static final CustomPacketPayload.Type<WeatherFxPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(
                    EmeraldWeaponsMod.MODID, "weather_fx"));

    public static final StreamCodec<ByteBuf, WeatherFxPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeByte(p.kind());
                buf.writeDouble(p.x());
                buf.writeDouble(p.y());
                buf.writeDouble(p.z());
                buf.writeDouble(p.a());
                buf.writeDouble(p.b());
                buf.writeShort(p.ticks());
            },
            buf -> new WeatherFxPayload(buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readShort()));

    @Override
    public CustomPacketPayload.Type<WeatherFxPayload> type() {
        return TYPE;
    }
}
