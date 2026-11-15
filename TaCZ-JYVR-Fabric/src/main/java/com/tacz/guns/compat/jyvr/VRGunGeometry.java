package com.tacz.guns.compat.jyvr;

import com.tacz.guns.GunMod;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.resource.GunDisplayInstance;
import com.tacz.guns.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import com.tacz.guns.compat.jyvr.fabric.TickEvent;
import org.joml.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Pack-authored anchors in controller space; no per-gun coordinate table. */
public final class VRGunGeometry {
    private static final class Measured {
        GunDisplayInstance display;ItemStack gun=ItemStack.EMPTY;
        Matrix4f muzzle=new Matrix4f();Vector3f support=new Vector3f();
        long rendered;boolean gripped;boolean authored;
    }
    private static final Measured[] measured={new Measured(),new Measured()};
    private static final AtomicReferenceArray<VRGunPoseMessage> packets=new AtomicReferenceArray<>(2);
    private static InteractionHand nativeGrip;
    public static void clear(){
        for(int i=0;i<2;i++){measured[i]=new Measured();packets.set(i,null);}nativeGrip=null;
    }
    public static List<BedrockPart> muzzlePath(BedrockGunModel model){
        var path=model.getMuzzleFlashPosPath();
        if(path==null)path=model.getVRPartPath("muzzle_pos");
        if(path==null)path=model.getVRPartPath("barrel");
        return path;
    }
    private static Matrix4f fallbackMuzzle(BedrockGunModel model,ItemStack gun){
        var body=VRRig.shape(model.getVRPartPath(model.getRootNode()==null?"root":model.getRootNode().name),VRClient.modelToHand(model,gun),gun);
        Matrix4f base=VRClient.modelToHand(model,gun);
        Vector3f axis=GunPoseMath.forward(base),tip=new Vector3f();float end=Float.NEGATIVE_INFINITY;int samples=0;
        for(var box:body.boxes())for(int corner=0;corner<8;corner++){
            Vector3f point=box.matrix().transformPosition(new Vector3f((corner&1)==0?box.min().x:box.max().x,
                (corner&2)==0?box.min().y:box.max().y,(corner&4)==0?box.min().z:box.max().z));
            if(!GunPoseMath.validPoint(point,3))continue;
            float projection=point.dot(axis);
            if(projection>end+.00001f){end=projection;tip.set(point);samples=1;}
            else if(java.lang.Math.abs(projection-end)<=.00001f){tip.add(point);samples++;}
        }
        // Center the forward face instead of selecting a corner; also respect gun calibration.
        return base.setTranslation(samples==0?new Vector3f(axis).mul(.45f):tip.div(samples));
    }
    private static Vector3f support(GunDisplayInstance display,ItemStack gun){
        var machine=display.getAnimationStateMachine();
        return AuthoredGunAnchors.support(display.getGunModel(),machine==null?null:machine.getAnimationController(),VRClient.modelToHand(display.getGunModel(),gun));
    }
    private static Measured measure(GunDisplayInstance display,ItemStack gun,InteractionHand hand){
        var m=measured[hand.ordinal()];var model=display.getGunModel();if(model==null)return null;
        if(m.display!=display||!VRDualWield.sameGun(m.gun,gun)){
            m.display=display;m.gun=gun;m.gripped=false;m.rendered=0;
            var path=muzzlePath(model);
            m.muzzle=path==null?fallbackMuzzle(model,gun):VRClient.modelToHand(model,gun).mul(VRClient.restPathMatrix(path));
            Vector3f point=support(display,gun);m.authored=point!=null&&GunPoseMath.validPoint(point,2);
            m.support=m.authored?point:new Vector3f(m.muzzle.getTranslation(new Vector3f())).mul(.45f);
        }
        return m;
    }
    /** Called after stabilization and before cleanup; same animated transform as the visible muzzle. */
    public static Matrix4f capture(GunDisplayInstance display,ItemStack gun,InteractionHand hand,Matrix4f recoil){
        var m=measure(display,gun,hand);if(m==null)return new Matrix4f();
        var path=muzzlePath(display.getGunModel());
        Matrix4f frame=path==null?fallbackMuzzle(display.getGunModel(),gun):VRClient.modelToHand(display.getGunModel(),gun).mul(VRClient.pathMatrix(path));
        m.muzzle=new Matrix4f(recoil).mul(frame);m.rendered=System.nanoTime();
        var last=packets.get(hand.ordinal());
        if(last!=null&&com.tacz.guns.compat.jyvr.fabric.VRNbt.has(gun)&&com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).hasUUID(VRServer.ID)&&last.gun().equals(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).getUUID(VRServer.ID))){
            packets.set(hand.ordinal(),new VRGunPoseMessage(last.hand(),last.gun(),m.muzzle.getTranslation(new Vector3f()),last.sight(),last.forward(),last.support(),last.scale(),last.gripped(),last.aiming()));
        }
        return new Matrix4f(m.muzzle);
    }
    private static String type(ItemStack gun){
        return gun.getItem() instanceof IGun g?TimelessAPI.getClientGunIndex(g.getGunId(gun)).map(i->i.getType()).orElse("rifle"):"pistol";
    }
    public static boolean eligible(InteractionHand gunHand){
        var p=Minecraft.getInstance().player;if(p==null)return false;
        return p.getItemInHand(gunHand).getItem() instanceof IGun&&!GunPoseMath.oneHanded(type(p.getItemInHand(gunHand)))
            &&!(p.getItemInHand(other(gunHand)).getItem() instanceof IGun);
    }
    public static InteractionHand other(InteractionHand hand){return hand==InteractionHand.MAIN_HAND?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;}
    private static float distance(InteractionHand hand){
        var pose=VRClient.pose(false);if(pose==null)return Float.POSITIVE_INFINITY;
        var holding=hand==InteractionHand.MAIN_HAND?pose.main():pose.off();var free=hand==InteractionHand.MAIN_HAND?pose.off():pose.main();
        return GunPoseMath.gripDistance(new Vector3f(),holding.rotation(),VRClient.worldScale(),measured[hand.ordinal()].support,free.position().subtract(holding.position()).toVector3f());
    }
    public static boolean canGrip(InteractionHand freeHand){
        var mc=Minecraft.getInstance();var p=mc.player;var hand=other(freeHand);
        if(p!=null){
            ItemStack gun=p.getItemInHand(hand);
            // A pump/bolt needing a cycle must remain available to the existing manual-action module.
            if(gun.getItem() instanceof IGun g&&((VRWeapon.get(gun).returnStroke()&&!g.hasBulletInBarrel(gun))
                ||VRServer.open(gun)||(com.tacz.guns.compat.jyvr.fabric.VRNbt.has(gun)&&com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).getBoolean(VRServer.RACK_OPEN))))return false;
        }
        return VRClient.active()&&p!=null&&mc.screen==null&&p.isAlive()&&!p.isSpectator()&&p.getItemInHand(freeHand).isEmpty()
            &&eligible(hand)&&measured[hand.ordinal()].display!=null&&VRClient.canSwapHands()
            &&GunPoseMath.gripping(true,measured[hand.ordinal()].gripped,distance(hand));
    }
    public static boolean nativeGrip(InteractionHand freeHand,boolean down){
        if(!down){if(nativeGrip==freeHand)nativeGrip=null;return false;}
        boolean accepted=canGrip(freeHand);nativeGrip=accepted?freeHand:null;return accepted;
    }
    public static boolean supported(InteractionHand hand){return measured[hand.ordinal()].gripped&&eligible(hand);}
    public static boolean unsupported(InteractionHand hand){
        var p=Minecraft.getInstance().player;if(p==null)return false;
        var gun=p.getItemInHand(hand);
        return gun.getItem() instanceof IGun&&GunPoseMath.penalty(type(gun),p.getItemInHand(other(hand)).getItem() instanceof IGun,supported(hand));
    }
    public static VRRig.Shape shape(InteractionHand hand){
        if(!eligible(hand)||measured[hand.ordinal()].display==null)return new VRRig.Shape(List.of(),new Vector3f());
        var center=new Vector3f(measured[hand.ordinal()].support);
        float r=measured[hand.ordinal()].gripped?GunPoseMath.GRIP_RELEASE:GunPoseMath.GRIP_RADIUS;
        return new VRRig.Shape(List.of(new VRRig.Box(new Matrix4f().translation(center),new Vector3f(-r),new Vector3f(r))),center);
    }
    /** Thread-safe cached metadata; called immediately before each shoot request. */
    public static void sendShot(ItemStack gun,InteractionHand hand){
        var packet=packets.get(hand.ordinal());
        if(packet!=null&&com.tacz.guns.compat.jyvr.fabric.VRNbt.has(gun)&&com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).hasUUID(VRServer.ID)&&packet.gun().equals(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).getUUID(VRServer.ID)))net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(packet);
    }
    public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.START)return;var mc=Minecraft.getInstance();var p=mc.player;
        if(!VRClient.active()||p==null||!p.isAlive()||p.isSpectator()){clear();return;}
        if(mc.isPaused())return;
        for(var hand:InteractionHand.values()){
            ItemStack gun=p.getItemInHand(hand);var display=hand==InteractionHand.OFF_HAND?VROffhandAnimation.currentDisplay(gun):TimelessAPI.getGunDisplay(gun).orElse(null);
            if(display==null||!com.tacz.guns.compat.jyvr.fabric.VRNbt.has(gun)||!com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).hasUUID(VRServer.ID)){measured[hand.ordinal()]=new Measured();packets.set(hand.ordinal(),null);continue;}
            var m=measure(display,gun,hand);if(m==null)continue;
            var free=other(hand);
            boolean pressed=mc.screen==null&&(VRInput.grabDown()||nativeGrip==free);
            m.gripped=canGrip(free)&&GunPoseMath.gripping(pressed,m.gripped,distance(hand));
            if(System.nanoTime()-m.rendered>150_000_000L){
                var path=muzzlePath(display.getGunModel());
                m.muzzle=path==null?fallbackMuzzle(display.getGunModel(),gun):VRClient.modelToHand(display.getGunModel(),gun).mul(VRClient.restPathMatrix(path));
            }
            var optic=VRClient.aimingViewInHand(gun);
            var packet=new VRGunPoseMessage(hand.ordinal(),com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).getUUID(VRServer.ID),m.muzzle.getTranslation(new Vector3f()),
                optic.getTranslation(new Vector3f()),GunPoseMath.forward(optic),new Vector3f(m.support),VRClient.worldScale(),m.gripped,VRScopes.aiming(hand));
            if(packet.valid()){packets.set(hand.ordinal(),packet);net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(packet);}
        }
    }
}
