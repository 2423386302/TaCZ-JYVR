package com.tacz.guns.compat.jyvr;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.function.Supplier;
public record VROffhandShotMessage(ItemStack gun)implements CustomPacketPayload {
    public static final Type<VROffhandShotMessage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tacz", "jyvr/v_r_offhand_shot_message"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VROffhandShotMessage> CODEC = new StreamCodec<>() {
        public VROffhandShotMessage decode(RegistryFriendlyByteBuf b) {return VROffhandShotMessage.decode(b);}
        public void encode(RegistryFriendlyByteBuf b, VROffhandShotMessage m) {VROffhandShotMessage.encode(m,b);}
    };
    @Override public Type<VROffhandShotMessage> type() {return TYPE;}

    public static void encode(VROffhandShotMessage m,RegistryFriendlyByteBuf b){ItemStack.OPTIONAL_STREAM_CODEC.encode(b,m.gun());}
    public static VROffhandShotMessage decode(RegistryFriendlyByteBuf b){return new VROffhandShotMessage(ItemStack.OPTIONAL_STREAM_CODEC.decode(b));}
    
}
