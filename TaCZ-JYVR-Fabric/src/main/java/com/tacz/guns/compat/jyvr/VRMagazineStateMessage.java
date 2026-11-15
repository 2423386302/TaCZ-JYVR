package com.tacz.guns.compat.jyvr;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;
import java.util.function.Supplier;

public record VRMagazineStateMessage(UUID player,ItemStack magazine) implements CustomPacketPayload {
    public static final Type<VRMagazineStateMessage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tacz", "jyvr/v_r_magazine_state_message"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VRMagazineStateMessage> CODEC = new StreamCodec<>() {
        public VRMagazineStateMessage decode(RegistryFriendlyByteBuf b) {return VRMagazineStateMessage.decode(b);}
        public void encode(RegistryFriendlyByteBuf b, VRMagazineStateMessage m) {VRMagazineStateMessage.encode(m,b);}
    };
    @Override public Type<VRMagazineStateMessage> type() {return TYPE;}

    public static void encode(VRMagazineStateMessage m,RegistryFriendlyByteBuf b){b.writeUUID(m.player);ItemStack.OPTIONAL_STREAM_CODEC.encode(b,m.magazine);}
    public static VRMagazineStateMessage decode(RegistryFriendlyByteBuf b){return new VRMagazineStateMessage(b.readUUID(),ItemStack.OPTIONAL_STREAM_CODEC.decode(b));}
    
}
