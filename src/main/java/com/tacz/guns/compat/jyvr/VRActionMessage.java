package com.tacz.guns.compat.jyvr;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.UUID;
import java.util.function.Supplier;
public record VRActionMessage(int slot, int hand, UUID gun, int action, int sequence) {
    public VRActionMessage(int slot,int hand,UUID gun,int action){this(slot,hand,gun,action,0);}
    public boolean valid(){return slot>=0&&slot<=8&&hand>=0&&hand<2&&gun!=null&&action>=0&&action<=7;}
    public static final int DETACH = 0, TAKE = 1, INSERT = 2, RACK = 3, STORE = 4, TOGGLE = 5, LOAD = 6, RACK_OPEN = 7;
    public static void encode(VRActionMessage m, FriendlyByteBuf b) { b.writeByte(m.slot); b.writeByte(m.hand); b.writeUUID(m.gun); b.writeByte(m.action); b.writeVarInt(m.sequence); }
    public static VRActionMessage decode(FriendlyByteBuf b) { return new VRActionMessage(b.readUnsignedByte(), b.readUnsignedByte(), b.readUUID(), b.readUnsignedByte(), b.readVarInt()); }
    public static void handle(VRActionMessage m, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context c = supplier.get();
        c.enqueueWork(() -> { if (c.getSender() != null && m.valid()) VRServer.handle(c.getSender(), m); });
        c.setPacketHandled(true);
    }
}
