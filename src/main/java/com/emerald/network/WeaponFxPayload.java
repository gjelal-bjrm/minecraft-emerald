package com.emerald.network;

import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Un effet d'arme a dessiner (fx/WeaponFx, client/ArcFx) : lequel, ou, vers ou, sa couleur, sa taille, qui il suit. */
public record WeaponFxPayload(int kind, Vec3 at, Vec3 dir, int colour, float scale, int entity)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<WeaponFxPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "weapon_fx"));

    public static final StreamCodec<FriendlyByteBuf, WeaponFxPayload> STREAM_CODEC = StreamCodec.of(
            (buf, fx) -> {
                buf.writeByte(fx.kind);
                buf.writeVec3(fx.at);
                buf.writeFloat((float) fx.dir.x);
                buf.writeFloat((float) fx.dir.y);
                buf.writeFloat((float) fx.dir.z);
                buf.writeByte(fx.colour);
                buf.writeFloat(fx.scale);
                buf.writeVarInt(fx.entity + 1);
            },
            buf -> new WeaponFxPayload(buf.readByte(), buf.readVec3(),
                    new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()), buf.readByte(), buf.readFloat(),
                    buf.readVarInt() - 1));

    @Override
    public CustomPacketPayload.Type<WeaponFxPayload> type() {
        return TYPE;
    }
}
