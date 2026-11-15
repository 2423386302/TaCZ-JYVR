package com.tacz.guns.compat.jyvr;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.joml.Vector3f;
import java.util.UUID;
import java.util.function.Supplier;

/** Local model measurements only. World placement always uses the server's current tracked hand. */
public record VRGunPoseMessage(int hand,UUID gun,Vector3f muzzle,Vector3f sight,Vector3f forward,
                               Vector3f support,float scale,boolean gripped,boolean aiming){
    public boolean valid(){
        return hand>=0&&hand<2&&Float.isFinite(scale)&&scale>=.1f&&scale<=10
            &&GunPoseMath.validPoint(muzzle,3)&&GunPoseMath.validPoint(sight,3)
            &&GunPoseMath.validPoint(support,2)&&GunPoseMath.validPoint(forward,1.01f)&&forward.lengthSquared()>.98f;
    }
    private static void put(FriendlyByteBuf b,Vector3f v){b.writeFloat(v.x);b.writeFloat(v.y);b.writeFloat(v.z);}
    private static Vector3f get(FriendlyByteBuf b){return new Vector3f(b.readFloat(),b.readFloat(),b.readFloat());}
    public static void encode(VRGunPoseMessage m,FriendlyByteBuf b){
        b.writeByte(m.hand);b.writeUUID(m.gun);put(b,m.muzzle);put(b,m.sight);put(b,m.forward);put(b,m.support);
        b.writeFloat(m.scale);b.writeBoolean(m.gripped);b.writeBoolean(m.aiming);
    }
    public static VRGunPoseMessage decode(FriendlyByteBuf b){return new VRGunPoseMessage(b.readUnsignedByte(),b.readUUID(),get(b),get(b),get(b),get(b),b.readFloat(),b.readBoolean(),b.readBoolean());}
    public static void handle(VRGunPoseMessage m,Supplier<NetworkEvent.Context> supplier){
        var c=supplier.get();c.enqueueWork(()->{if(c.getSender()!=null&&m.valid())VRGunPoseServer.receive(c.getSender(),m);});c.setPacketHandled(true);
    }
}
