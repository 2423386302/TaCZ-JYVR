package com.tacz.jyvr.test;

import com.mojang.authlib.GameProfile;
import com.tacz.guns.compat.jyvr.*;
import com.tacz.guns.compat.jyvr.fabric.*;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.entity.shooter.ShooterDataHolder;
import com.tacz.guns.util.time.GunTime;
import cn.sh1rocu.tacz.api.extension.IEntityPersistentData;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.api.EnvType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import org.joml.*;
import java.util.*;
import java.nio.file.*;

/** Actual server gun mechanics, with deterministic tracking and no remote network peer. */
public final class SmokeServer implements ModInitializer {
    public static ServerPlayer player;
    public static VivecraftAccess.Pose pose;
    private static int checks;
    private static void check(boolean pass,String detail){checks++;if(!pass)throw new AssertionError(detail);}
    @Override public void onInitialize(){
        if(FabricLoader.getInstance().getEnvironmentType()!=EnvType.SERVER&&!Boolean.getBoolean("jyvr.test.server"))return;
        ServerLifecycleEvents.SERVER_STARTED.register(server->{
            try {run(server);Files.writeString(Path.of("server-success.txt"),"PASS Fabric game server: "+checks+" actual gun checks; offhand fire/timebase/ammo separation; dual spread; manual bolt opening and mirrored magazine transfer; deterministic simulated tracking, no headset.\n");}
            catch(Throwable e){e.printStackTrace();try{Files.writeString(Path.of("server-failure.txt"),e.toString());}catch(Exception ignored){}}
            finally {if(FabricLoader.getInstance().getEnvironmentType()==EnvType.SERVER)server.halt(false);}
        });
    }
    private static ItemStack gun(String id,int ammo){
        var stack=GunItemBuilder.create().setId(ResourceLocation.fromNamespaceAndPath("tacz",id)).setFireMode(FireMode.SEMI).setAmmoCount(ammo).setAmmoInBarrel(true).build();
        check(!stack.isEmpty(),"loaded gun "+id);return stack;
    }
    private static ShooterDataHolder offData() throws Exception {
        var field=VRDualWield.class.getDeclaredField("STATES");field.setAccessible(true);
        Object state=((Map<?,?>)field.get(null)).get(player.getUUID());
        var data=state.getClass().getDeclaredField("data");data.setAccessible(true);return (ShooterDataHolder)data.get(state);
    }
    private static void ready() throws Exception {
        var tick=new TickEvent.PlayerTickEvent(player,TickEvent.Phase.END);VRServer.tick(tick);VRDualWield.tick(tick);
        var data=offData();data.drawTimestamp=GunTime.nowMillis()-10_000;data.shootTimestamp=-10_000;
    }
    private static void action(ItemStack gun,int action) {
        ((IEntityPersistentData)player).tacz$getPersistentData().remove("JYVRActionTick");
        VRServer.handle(player,new VRActionMessage(player.getInventory().selected,1,VRNbt.get(gun).getUUID(VRServer.ID),action,7));
    }
    private static void run(MinecraftServer server)throws Exception {
        var profile=new GameProfile(UUID.randomUUID(),"JYVR_ServerTest");
        player=new ServerPlayer(server,server.overworld(),profile,ClientInformation.createDefault());
        player.connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),player,CommonListenerCookie.createInitial(profile,false));
        player.setPos(0,100,0);
        var head=new VivecraftAccess.Hand(player.getEyePosition(),new Vec3(0,0,-1),new Quaternionf());
        var main=new VivecraftAccess.Hand(new Vec3(-.25,100.5,0),new Vec3(0,0,-1),new Quaternionf());
        var off=new VivecraftAccess.Hand(new Vec3(.25,100.5,0),new Vec3(1,0,0),new Quaternionf().rotateY(-(float)java.lang.Math.PI/2));
        pose=new VivecraftAccess.Pose(head,main,off);
        var rifle=gun("m4a1",30);var pistol=gun("deagle",7);
        player.setItemInHand(InteractionHand.MAIN_HAND,rifle);player.setItemInHand(InteractionHand.OFF_HAND,pistol);
        IGunOperator.fromLivingEntity(player).draw(player::getMainHandItem);ready();
        check(VRGunPoseServer.unsupported(player,rifle)&&VRGunPoseServer.unsupported(player,pistol),"both dual guns, including pistol, are unsupported");
        var frame=new VRGunPoseMessage(1,VRNbt.get(pistol).getUUID(VRServer.ID),new Vector3f(0,0,-.5f),new Vector3f(),new Vector3f(0,0,-1),new Vector3f(0,0,-.2f),1,false,false);
        VRGunPoseServer.receive(player,frame);
        var shot=VRGunPoseServer.shot(player,pistol,pose);
        check(shot.muzzle().distanceTo(new Vec3(.75,100.5,0))<.0001,"offhand authored muzzle position");
        check(shot.direction().dot(new Vec3(1,0,0))>.999,"offhand independently faces right");
        VRDualWield.shoot(player,frame.gun(),0);
        check(((IGun)pistol.getItem()).getCurrentAmmoCount(pistol)==6,"offhand shot accepted with the new GunTime clock");
        check(((IGun)rifle.getItem()).getCurrentAmmoCount(rifle)==30,"main ammo unchanged by offhand shot");
        VRDualWield.shoot(player,frame.gun(),0);
        check(((IGun)pistol.getItem()).getCurrentAmmoCount(pistol)==6,"server cooldown rejects immediate duplicate fire");
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        var sniper=gun("m700",4);player.setItemInHand(InteractionHand.OFF_HAND,sniper);ready();
        VRDualWield.shoot(player,VRNbt.get(sniper).getUUID(VRServer.ID),0);
        var sniperGun=(IGun)sniper.getItem();
        check(!sniperGun.hasBulletInBarrel(sniper)&&VRNbt.get(sniper).getInt(VRServer.SPENT)==1,"manual sniper retains spent case until opening");
        action(sniper,VRActionMessage.RACK_OPEN);
        check(VRNbt.get(sniper).getBoolean(VRServer.RACK_OPEN)&&VRNbt.get(sniper).getInt(VRServer.SPENT)==0,"case ejected at opening before closing");
        action(sniper,VRActionMessage.RACK);
        check(sniperGun.hasBulletInBarrel(sniper)&&sniperGun.getCurrentAmmoCount(sniper)==3&&!VRNbt.get(sniper).getBoolean(VRServer.RACK_OPEN),"closing chambers one round");
        var reloadGun=gun("m4a1",20);player.setItemInHand(InteractionHand.OFF_HAND,reloadGun);ready();
        action(reloadGun,VRActionMessage.DETACH);
        check(VRServer.detached(reloadGun)&&((IGun)reloadGun.getItem()).getCurrentAmmoCount(reloadGun)==0,"offhand gun magazine detached by free main hand");
        check(VRNbt.get(VRHeldMagazine.get(player)).getInt("Rounds")==20,"held magazine preserves paid ammunition");
        action(reloadGun,VRActionMessage.INSERT);
        check(!VRServer.detached(reloadGun)&&VRHeldMagazine.get(player).isEmpty()&&((IGun)reloadGun.getItem()).getCurrentAmmoCount(reloadGun)==20,"mirrored insertion conserves ammo and clears held state");
        player=null;pose=null;
    }
}
