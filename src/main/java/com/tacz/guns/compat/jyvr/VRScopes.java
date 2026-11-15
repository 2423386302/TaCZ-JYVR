package com.tacz.guns.compat.jyvr;

import com.tacz.guns.GunMod;
import com.tacz.guns.api.item.IGun;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/** Aim detection is independent of the main-hand operator and manual reload logic. */
@Mod.EventBusSubscriber(value=Dist.CLIENT,modid=GunMod.MOD_ID)
public final class VRScopes {
    private static final boolean[] aiming = new boolean[2];
    private static final ItemStack[] guns = {ItemStack.EMPTY, ItemStack.EMPTY};
    public static boolean aiming(InteractionHand hand) { return aiming[hand.ordinal()]; }
    public static boolean anyAiming() { return aiming[0] || aiming[1]; }
    public static void clear() {
        for (int i=0;i<2;i++) { aiming[i]=false; guns[i]=ItemStack.EMPTY; }
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();var p=mc.player;
        if(!VRClient.active()||p==null||!p.isAlive()||p.isSpectator()||mc.screen!=null||mc.isPaused()) {
            clear(); return;
        }
        var pose=VRClient.pose(false);
        if(pose==null){clear();return;}
        float scale=VRClient.worldScale();
        for(InteractionHand hand:InteractionHand.values()) {
            int i=hand.ordinal();ItemStack gun=p.getItemInHand(hand);
            if(!(gun.getItem() instanceof IGun)){aiming[i]=false;guns[i]=ItemStack.EMPTY;continue;}
            if(!VRDualWield.sameGun(gun,guns[i]))aiming[i]=false;
            guns[i]=gun;
            var device=hand==InteractionHand.OFF_HAND?pose.off():pose.main();
            Vector3f local=VRClient.aimingViewInHand(gun).getTranslation(new Vector3f());
            device.rotation().transform(local);
            Vec3 eye=device.position().add(new Vec3(local).scale(scale));
            aiming[i]=InteractionGate.aiming(aiming[i],eye.distanceTo(pose.head().position())/scale,
                new Vec3(new org.joml.Quaternionf(device.rotation()).transform(GunPoseMath.forward(VRClient.aimingViewInHand(gun)))).dot(pose.head().direction()),VRConfig.AIM_DISTANCE.get());
        }
    }
}
