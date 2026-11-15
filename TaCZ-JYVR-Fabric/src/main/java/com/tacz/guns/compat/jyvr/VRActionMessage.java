package com.tacz.guns.compat.jyvr;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;
import java.util.function.Supplier;
public record VRActionMessage(int slot, int hand, UUID gun, int action, int sequence) implements CustomPacketPayload {
    public static final Type<VRActionMessage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tacz", "jyvr/v_r_action_message"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VRActionMessage> CODEC = new StreamCodec<>() {
        public VRActionMessage decode(RegistryFriendlyByteBuf b) {return VRActionMessage.decode(b);}
        public void encode(RegistryFriendlyByteBuf b, VRActionMessage m) {VRActionMessage.encode(m,b);}
    };
    @Override public Type<VRActionMessage> type() {return TYPE;}

    public VRActionMessage(int slot,int hand,UUID gun,int action){this(slot,hand,gun,action,0);}
    public boolean valid(){return slot>=0&&slot<=8&&hand>=0&&hand<2&&gun!=null&&action>=0&&action<=7;}
    public static final int DETACH = 0, TAKE = 1, INSERT = 2, RACK = 3, STORE = 4, TOGGLE = 5, LOAD = 6, RACK_OPEN = 7;
    public static void encode(VRActionMessage m, RegistryFriendlyByteBuf b) { b.writeByte(m.slot); b.writeByte(m.hand); b.writeUUID(m.gun); b.writeByte(m.action); b.writeVarInt(m.sequence); }
    public static VRActionMessage decode(RegistryFriendlyByteBuf b) { return new VRActionMessage(b.readUnsignedByte(), b.readUnsignedByte(), b.readUUID(), b.readUnsignedByte(), b.readVarInt()); }
    
}
