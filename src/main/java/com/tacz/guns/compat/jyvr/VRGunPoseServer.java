package com.tacz.guns.compat.jyvr;

import com.tacz.guns.GunMod;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid=GunMod.MOD_ID)
public final class VRGunPoseServer {
    private record Entry(VRGunPoseMessage frame,long tick){}
    public record Shot(Vec3 muzzle,Vec3 direction){}
    private static final Map<UUID,Entry[]> frames=new HashMap<>();
    public static void receive(ServerPlayer p,VRGunPoseMessage frame){
        if(!frame.valid()||!p.isAlive()||p.isSpectator()||VivecraftAccess.serverPose(p)==null)return;
        ItemStack gun=p.getItemInHand(InteractionHand.values()[frame.hand()]);
        if(!(gun.getItem() instanceof IGun)||!gun.hasTag()||!gun.getTag().hasUUID(VRServer.ID)||!gun.getTag().getUUID(VRServer.ID).equals(frame.gun()))return;
        frames.computeIfAbsent(p.getUUID(),k->new Entry[2])[frame.hand()]=new Entry(frame,p.level().getGameTime());
    }
    private static VRGunPoseMessage frame(Player p,ItemStack gun){
        var entries=frames.get(p.getUUID());if(entries==null)return null;
        int hand=VRDualWield.sameGun(gun,p.getOffhandItem())?1:0;Entry entry=entries[hand];
        if(entry==null||p.level().getGameTime()<entry.tick()||p.level().getGameTime()-entry.tick()>20||!gun.hasTag()||!gun.getTag().hasUUID(VRServer.ID))return null;
        return entry.frame().gun().equals(gun.getTag().getUUID(VRServer.ID))?entry.frame():null;
    }
    public static Shot shot(Player p,ItemStack gun,VivecraftAccess.Pose pose){
        boolean off=VRDualWield.sameGun(gun,p.getOffhandItem());var hand=off?pose.off():pose.main();var f=frame(p,gun);
        if(f==null)return new Shot(hand.position().add(hand.direction().scale(.15)),hand.direction());
        // Keep absolute world coordinates in doubles; only local offsets use float model math.
        var rotation=new org.joml.Quaternionf(hand.rotation());
        var localMuzzle=new org.joml.Vector3f(f.muzzle()).mul(f.scale());
        var localSight=new org.joml.Vector3f(f.sight()).mul(f.scale());
        var direction=rotation.transform(GunPoseMath.aim(localMuzzle,localSight,f.forward()));
        return new Shot(hand.position().add(new Vec3(rotation.transform(localMuzzle))),new Vec3(direction));
    }
    public static boolean aiming(Player p,ItemStack gun){
        var f=frame(p,gun);var pose=VivecraftAccess.serverPose(p);
        if(f==null||!f.aiming()||pose==null)return false;
        var hand=f.hand()==0?pose.main():pose.off();
        Vec3 sight=hand.position().add(new Vec3(new org.joml.Quaternionf(hand.rotation()).transform(new org.joml.Vector3f(f.sight()).mul(f.scale()))));
        Vec3 direction=new Vec3(new org.joml.Quaternionf(hand.rotation()).transform(new org.joml.Vector3f(f.forward())));
        return sight.distanceTo(pose.head().position())/f.scale()<=.8&&direction.dot(pose.head().direction())>.6;
    }
    public static boolean unsupported(Player p,ItemStack gun){
        if(!(gun.getItem() instanceof IGun g))return false;
        var pose=VivecraftAccess.serverPose(p);if(pose==null)return false;
        String type=TimelessAPI.getCommonGunIndex(g.getGunId(gun)).map(i->i.getType()).orElse("rifle");
        boolean off=VRDualWield.sameGun(gun,p.getOffhandItem());ItemStack other=off?p.getMainHandItem():p.getOffhandItem();
        var f=frame(p,gun);boolean supported=false;
        if(f!=null&&f.gripped()&&other.isEmpty()){
            var hand=off?pose.off():pose.main();var free=off?pose.main():pose.off();
            supported=GunPoseMath.gripDistance(new org.joml.Vector3f(),hand.rotation(),f.scale(),f.support(),free.position().subtract(hand.position()).toVector3f())<=GunPoseMath.GRIP_RELEASE+.02;
        }
        return GunPoseMath.penalty(type,other.getItem() instanceof IGun,supported);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){frames.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void stop(ServerStoppedEvent e){frames.clear();}
}
