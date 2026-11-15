package com.tacz.guns.compat.jyvr;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.function.Supplier;
/** One server-accepted ejection, never triggered by an eye render or a speculative client shot. */
public record VRCasingMessage(ItemStack gun,int count)implements CustomPacketPayload {
    public static final Type<VRCasingMessage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tacz", "jyvr/v_r_casing_message"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VRCasingMessage> CODEC = new StreamCodec<>() {
        public VRCasingMessage decode(RegistryFriendlyByteBuf b) {return VRCasingMessage.decode(b);}
        public void encode(RegistryFriendlyByteBuf b, VRCasingMessage m) {VRCasingMessage.encode(m,b);}
    };
    @Override public Type<VRCasingMessage> type() {return TYPE;}

    public static void encode(VRCasingMessage m,RegistryFriendlyByteBuf b){ItemStack.OPTIONAL_STREAM_CODEC.encode(b,m.gun);b.writeVarInt(m.count);}
    public static VRCasingMessage decode(RegistryFriendlyByteBuf b){return new VRCasingMessage(ItemStack.OPTIONAL_STREAM_CODEC.decode(b),b.readVarInt());}
    
}
