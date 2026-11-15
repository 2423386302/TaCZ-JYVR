package com.tacz.guns.compat.jyvr;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;
public record VROffhandShotMessage(ItemStack gun){
    public static void encode(VROffhandShotMessage m,FriendlyByteBuf b){b.writeItem(m.gun());}
    public static VROffhandShotMessage decode(FriendlyByteBuf b){return new VROffhandShotMessage(b.readItem());}
    public static void handle(VROffhandShotMessage m,Supplier<NetworkEvent.Context> s){var c=s.get();c.enqueueWork(()->VRDualWieldClient.fired(m.gun()));c.setPacketHandled(true);}
}
