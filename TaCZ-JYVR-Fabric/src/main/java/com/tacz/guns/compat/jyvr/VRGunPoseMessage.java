package com.tacz.guns.compat.jyvr;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import java.util.UUID;
import java.util.function.Supplier;

/** Local model measurements only. World placement always uses the server's current tracked hand. */
public record VRGunPoseMessage(int hand,UUID gun,Vector3f muzzle,Vector3f sight,Vector3f forward,
                               Vector3f support,float scale,boolean gripped,boolean aiming)implements CustomPacketPayload {
    public static final Type<VRGunPoseMessage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("tacz", "jyvr/v_r_gun_pose_message"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VRGunPoseMessage> CODEC = new StreamCodec<>() {
        public VRGunPoseMessage decode(RegistryFriendlyByteBuf b) {return VRGunPoseMessage.decode(b);}
        public void encode(RegistryFriendlyByteBuf b, VRGunPoseMessage m) {VRGunPoseMessage.encode(m,b);}
    };
    @Override public Type<VRGunPoseMessage> type() {return TYPE;}

    public boolean valid(){
        return hand>=0&&hand<2&&Float.isFinite(scale)&&scale>=.1f&&scale<=10
            &&GunPoseMath.validPoint(muzzle,3)&&GunPoseMath.validPoint(sight,3)
            &&GunPoseMath.validPoint(support,2)&&GunPoseMath.validPoint(forward,1.01f)&&forward.lengthSquared()>.98f;
    }
    private static void put(RegistryFriendlyByteBuf b,Vector3f v){b.writeFloat(v.x);b.writeFloat(v.y);b.writeFloat(v.z);}
    private static Vector3f get(RegistryFriendlyByteBuf b){return new Vector3f(b.readFloat(),b.readFloat(),b.readFloat());}
    public static void encode(VRGunPoseMessage m,RegistryFriendlyByteBuf b){
        b.writeByte(m.hand);b.writeUUID(m.gun);put(b,m.muzzle);put(b,m.sight);put(b,m.forward);put(b,m.support);
        b.writeFloat(m.scale);b.writeBoolean(m.gripped);b.writeBoolean(m.aiming);
    }
    public static VRGunPoseMessage decode(RegistryFriendlyByteBuf b){return new VRGunPoseMessage(b.readUnsignedByte(),b.readUUID(),get(b),get(b),get(b),get(b),b.readFloat(),b.readBoolean(),b.readBoolean());}
    
}
