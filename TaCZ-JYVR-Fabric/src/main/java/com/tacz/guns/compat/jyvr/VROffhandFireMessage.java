package com.tacz.guns.compat.jyvr;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;
import java.util.function.Supplier;
public record VROffhandFireMessage(UUID gun,float charge)implements CustomPacketPayload {
    public static final Type<VROffhandFireMessage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tacz", "jyvr/v_r_offhand_fire_message"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VROffhandFireMessage> CODEC = new StreamCodec<>() {
        public VROffhandFireMessage decode(RegistryFriendlyByteBuf b) {return VROffhandFireMessage.decode(b);}
        public void encode(RegistryFriendlyByteBuf b, VROffhandFireMessage m) {VROffhandFireMessage.encode(m,b);}
    };
    @Override public Type<VROffhandFireMessage> type() {return TYPE;}

    public static void encode(VROffhandFireMessage m,RegistryFriendlyByteBuf b){b.writeUUID(m.gun());b.writeFloat(m.charge());}
    public static VROffhandFireMessage decode(RegistryFriendlyByteBuf b){return new VROffhandFireMessage(b.readUUID(),b.readFloat());}
    
}
