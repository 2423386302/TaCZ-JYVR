package com.tacz.guns.compat.jyvr;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.UUID;
import java.util.function.Supplier;
public record VROffhandFireMessage(UUID gun,float charge){
    public static void encode(VROffhandFireMessage m,FriendlyByteBuf b){b.writeUUID(m.gun());b.writeFloat(m.charge());}
    public static VROffhandFireMessage decode(FriendlyByteBuf b){return new VROffhandFireMessage(b.readUUID(),b.readFloat());}
    public static void handle(VROffhandFireMessage m,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->{if(c.getSender()!=null)VRDualWield.shoot(c.getSender(),m.gun(),m.charge());});c.setPacketHandled(true);}
}
