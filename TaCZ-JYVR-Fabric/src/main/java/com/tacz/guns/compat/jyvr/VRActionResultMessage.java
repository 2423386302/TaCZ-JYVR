package com.tacz.guns.compat.jyvr;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;
import java.util.function.Supplier;
/** Authoritative chamber acknowledgment, scoped to a gun and the current gesture. */
public record VRActionResultMessage(UUID gun,int sequence,int result,int ammo,boolean loaded)implements CustomPacketPayload {
    public static final Type<VRActionResultMessage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tacz", "jyvr/v_r_action_result_message"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VRActionResultMessage> CODEC = new StreamCodec<>() {
        public VRActionResultMessage decode(RegistryFriendlyByteBuf b) {return VRActionResultMessage.decode(b);}
        public void encode(RegistryFriendlyByteBuf b, VRActionResultMessage m) {VRActionResultMessage.encode(m,b);}
    };
    @Override public Type<VRActionResultMessage> type() {return TYPE;}

    public static void encode(VRActionResultMessage m,RegistryFriendlyByteBuf b){b.writeUUID(m.gun);b.writeVarInt(m.sequence);b.writeByte(m.result);b.writeVarInt(m.ammo);b.writeBoolean(m.loaded);}
    public static VRActionResultMessage decode(RegistryFriendlyByteBuf b){return new VRActionResultMessage(b.readUUID(),b.readVarInt(),b.readUnsignedByte(),b.readVarInt(),b.readBoolean());}
    
}
