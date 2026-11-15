package com.tacz.jyvr.test;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.compat.jyvr.*;
import com.tacz.guns.compat.jyvr.fabric.VRNbt;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.joml.*;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.UUID;

/** Runs the real Vivecraft NULLVR stereo pipeline in a disposable world, not physical hardware. */
public final class RenderRuntimeChecks {
    public static int gunDraws;
    private static int ticks, poses, rotatedEyes, flashFixtures, renewFixtures, leftFrames, rightFrames;
    private static int cameraFrames, stereoPairs;
    private static Matrix4f leftCamera;
    private static boolean done, equipped, closing, fixturesDone;
    private static ScopeWorldCopy blurCopy;
    private static Field field(Class<?> type,String name)throws Exception {var f=type.getDeclaredField(name);f.setAccessible(true);return f;}
    private static Object holder()throws Exception{return VivecraftAccess.call("org.vivecraft.client_vr.ClientDataHolderVR","getInstance",null);}
    private static void check(boolean ok,String detail){if(!ok)throw new AssertionError(detail);}
    private static ItemStack gun(String id){
        var s=GunItemBuilder.create().setId(ResourceLocation.parse(id)).setFireMode(FireMode.SEMI).setAmmoCount(20).setAmmoInBarrel(true).build();
        check(!s.isEmpty(),"loaded fixture "+id);VRNbt.get(s).putUUID(VRServer.ID,UUID.randomUUID());return s;
    }
    public static void install(){
        if(!Boolean.getBoolean("jyvr.test.render"))return;
        WorldRenderEvents.AFTER_ENTITIES.register(context->{
            if(done||closing||!equipped||!VRClient.active()||Minecraft.getInstance().screen!=null)return;
            try{
                String pass=VRClient.pass();if(!pass.equals("LEFT")&&!pass.equals("RIGHT"))return;
                if(pass.equals("LEFT"))leftFrames++;else rightFrames++;
                String api="org.vivecraft.api.client.VRRenderingAPI";Object instance=VivecraftAccess.call(api,"instance",null);
                for(var hand:InteractionHand.values()){
                    var nativeHand=new PoseStack();
                    VivecraftAccess.call(api,"setupRenderingAtHand",instance,new Class<?>[]{InteractionHand.class,PoseStack.class},hand,nativeHand);
                    var actual=VRClient.handRenderSpace(hand);
                    check(actual.last().pose().equals(nativeHand.last().pose(),.00001f),"gun anchor differs from native Vivecraft hand in "+pass+" / "+hand);
                    poses++;
                }
                var cameraField=field(VRCameraShake.class,"frame");
                var angles=(ShotCameraShake.Angles)cameraField.get(null);
                Matrix4f shaken=Minecraft.getInstance().gameRenderer.getProjectionMatrix(90);
                Matrix4f original;
                try {
                    cameraField.set(null,ShotCameraShake.Angles.ZERO);
                    original=Minecraft.getInstance().gameRenderer.getProjectionMatrix(90);
                } finally { cameraField.set(null,angles); }
                if(!angles.equals(ShotCameraShake.Angles.ZERO)) {
                    Matrix4f rotation=new Matrix4f(original).invert().mul(shaken);
                    check(!shaken.equals(original,.000001f),"camera shake must reach actual game projection");
                    check(rotation.equals(new Matrix4f().rotateXYZ(angles.pitch(),angles.yaw(),angles.roll()),.00001f),"camera projection rotation");
                    check(VRCameraShake.projection(original,"SCOPER").equals(original),"scope camera unaffected");
                    check(VRCameraShake.projection(original,"THIRD").equals(original),"third-person camera unaffected");
                    cameraFrames++;
                    if(pass.equals("LEFT"))leftCamera=rotation;
                    else if(leftCamera!=null){check(rotation.equals(leftCamera,.00001f),"left/right camera rotation must match exactly within a frame");stereoPairs++;}
                }
                Object renderPass=VivecraftAccess.call(api,"getCurrentRenderPass",instance);
                var eye=(Matrix4f)VivecraftAccess.call(api,"getRenderPassMatrix",instance,new Class<?>[]{renderPass.getClass()},renderPass);
                if(!eye.equals(new Matrix4f(),.05f))rotatedEyes++;
                if(!fixturesDone&&ticks>30){
                    fixturesDone=true;VRConfig.FLASH_CHANCE.set(1.0);VRConfig.HAPTICS.set(false);
                    for(var entry:TimelessAPI.getAllClientGunIndex()){
                        ItemStack stack=gun(entry.getKey().toString());
                        var display=TimelessAPI.getGunDisplay(stack).orElseThrow();
                        if(display.getMuzzleFlash()!=null&&display.getMuzzleFlash().isRenew())renewFixtures++;
                        VRRecoil.fire(stack,InteractionHand.MAIN_HAND);
                        check(VRRecoil.flash(stack),"fixture flash must actually execute "+entry.getKey());
                        var pose=new PoseStack();pose.translate(0,0,-8);
                        VRMuzzleFlash.render(display,stack,pose,new Matrix4f());flashFixtures++;
                    }
                    check(renewFixtures>0,"real null-texture renew fixtures loaded");
                    check(GL11.glGetError()==GL11.GL_NO_ERROR,"flash rendering OpenGL error");
                }
            }catch(Throwable e){fail(e);}
        });
    }
    public static void tick(Minecraft client){
        if(done)return;
        try{
            if(Files.exists(Path.of("server-failure.txt")))throw new AssertionError(Files.readString(Path.of("server-failure.txt")));
            if(closing){
                check(blurCopy.texture()==-1,"queued disconnect did not release framebuffer on render thread");
                Files.writeString(Path.of("render-success.txt"),"PASS Vivecraft NULLVR stereo runtime: "+poses+" native hand matrix comparisons; "+rotatedEyes+" rotated eye checks; left/right frames="+leftFrames+"/"+rightFrames+"; "+gunDraws+" production gun render returns; "+flashFixtures+" real gun flash fixtures ("+renewFixtures+" renew); both-eye blur executed; camera projection frames="+cameraFrames+", identical stereo pairs="+stereoPairs+"; Netty-thread logout queued and GL target released safely. No physical headset.\n");
                System.out.println("JYVR render test PASS; writing marker "+Path.of("render-success.txt").toAbsolutePath());
                done=true;client.stop();return;
            }
            if(client.player==null||client.level==null||!Files.exists(Path.of("server-success.txt")))return;
            if(ticks%25==0)System.out.println("JYVR render test tick="+ticks+", eye frames="+leftFrames+"/"+rightFrames+", gun draws="+gunDraws+", fixtures="+flashFixtures);
            if(++ticks>250)throw new AssertionError("NULLVR render checks timeout, pass="+VRClient.pass()+", active="+VRClient.active()+", left/right="+leftFrames+"/"+rightFrames+", draws="+gunDraws);
            if(!equipped){
                check(VRClient.active(),"NULLVR must be active");
                var h=holder();var settings=h.getClass().getField("vrSettings").get(h);
                settings.getClass().getField("seated").setBoolean(settings,false);
                Object driver=h.getClass().getField("vr").get(h);
                field(driver.getClass(),"syncBodyparts").setBoolean(driver,false);
                VRConfig.FLASH_CHANCE.set(1.0);VRConfig.HAPTICS.set(false);
                client.getSingleplayerServer().execute(()->{
                    var serverPlayer=client.getSingleplayerServer().getPlayerList().getPlayer(client.player.getUUID());
                    try{
                        serverPlayer.setItemInHand(InteractionHand.MAIN_HAND,gun("tacz:deagle"));
                        serverPlayer.setItemInHand(InteractionHand.OFF_HAND,gun("tacz:glock_17"));
                        serverPlayer.inventoryMenu.broadcastChanges();
                    }catch(Throwable e){client.execute(()->fail(e));}
                });
                client.setScreen(null);equipped=true;
            }
            Object driver=holder().getClass().getField("vr").get(holder());
            var rotations=(Quaternionf[])field(driver.getClass(),"deviceRotations").get(driver);
            int head=field(driver.getClass(),"HEAD_TRACKER").getInt(null);
            rotations[head].rotationYXZ((float)java.lang.Math.toRadians(20+ticks*.2),(float)java.lang.Math.toRadians(15),.13f);
            rotations[0].rotationYXZ(.1f+(float)java.lang.Math.sin(ticks*.1)*.3f,0,0);
            rotations[1].rotationYXZ(-.5f,0,.2f);
            if(ticks%4==0&&ticks>20){
                VRRecoil.fire(client.player.getMainHandItem(),InteractionHand.MAIN_HAND);
                VRRecoil.fire(client.player.getOffhandItem(),InteractionHand.OFF_HAND);
            }
            if(ticks<100||leftFrames<20||rightFrames<20||!fixturesDone)return;
            check(gunDraws>20&&poses>40&&rotatedEyes>20,"real gun/rotated hand pipeline not exercised");
            check(cameraFrames>20&&stereoPairs>10,"real stereo camera shake not exercised");
            var draws=(long[])field(VRShotBlur.class,"lastDraw").get(null);
            check(draws[0]>0&&draws[1]>0,"both-eye shot blur must render");
            blurCopy=(ScopeWorldCopy)field(VRShotBlur.class,"copy").get(null);
            check(blurCopy.texture()>=0,"allocate blur texture before disconnect");
            var failure=new java.util.concurrent.atomic.AtomicReference<Throwable>();
            var worker=new Thread(()->{try{VRClient.logout();}catch(Throwable e){failure.set(e);}},"JYVR-Test-Netty-Disconnect");
            worker.start();worker.join(2000);check(!worker.isAlive()&&failure.get()==null,"network-thread logout threw "+failure.get());
            check(blurCopy.texture()>=0,"GL texture was released on network thread");
            closing=true;
        }catch(Throwable e){fail(e);}
    }
    private static void fail(Throwable error){
        if(done)return;done=true;error.printStackTrace();
        try{Files.writeString(Path.of("render-failure.txt"),error.toString());}catch(Exception ignored){}
        Minecraft.getInstance().stop();
    }
}
