package com.emerald.guide;

import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Le contrat du moment (cahier §131), ecrit comme un objectif, avec ce qu'il rapporte.
 *
 * @param body   sa ligne, son explication, son lieu, son avancee ; la cle « rempli » : on vient de le finir
 * @param reward ce que chacun recoit
 */
public record ContractPayload(ObjectivePayload body, ItemStack reward) implements CustomPacketPayload {

    public static final ContractPayload NONE = new ContractPayload(ObjectivePayload.NONE, ItemStack.EMPTY);

    public static final CustomPacketPayload.Type<ContractPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "contract"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ContractPayload> STREAM_CODEC = StreamCodec.composite(
            ObjectivePayload.STREAM_CODEC, ContractPayload::body,
            ItemStack.OPTIONAL_STREAM_CODEC, ContractPayload::reward,
            ContractPayload::new);

    @Override
    public CustomPacketPayload.Type<ContractPayload> type() {
        return TYPE;
    }
}
