package com.tacz.guns.compat.jyvr;

import com.tacz.guns.GunMod;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.entity.ReloadState;
import com.tacz.guns.client.animation.statemachine.GunAnimationConstant;
import com.tacz.guns.client.animation.statemachine.GunAnimationStateContext;
import com.tacz.guns.client.resource.GunDisplayInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** A bounded, independent runtime for the local offhand. */
@Mod.EventBusSubscriber(value=Dist.CLIENT,modid=GunMod.MOD_ID)
public final class VROffhandAnimation {
    private static GunDisplayInstance source, runtime;
    private static ItemStack boundGun=ItemStack.EMPTY;
    private static long lastShot=-1, previousShot=-1;
    public static GunDisplayInstance currentDisplay(ItemStack gun){
        return runtime!=null&&VRDualWield.sameGun(gun,boundGun)?runtime:TimelessAPI.getGunDisplay(gun).orElse(null);
    }

    public static void clear() {
        if(runtime!=null){
            var machine=runtime.getAnimationStateMachine();
            if(machine!=null&&machine.isInitialized())machine.exit();
        }
        source=runtime=null;boundGun=ItemStack.EMPTY;lastShot=previousShot=-1;
    }

    private static GunDisplayInstance bind(ItemStack gun,float partialTick) {
        var next=TimelessAPI.getGunDisplay(gun).orElse(null);
        if(next==null){clear();return null;}
        // Source identity changes on resource reload, even when the gun ID stays the same.
        if(source!=next||!VRDualWield.sameGun(gun,boundGun)) {
            clear();source=next;runtime=next.createRuntimeCopy();boundGun=gun;
        }
        var machine=runtime.getAnimationStateMachine();
        if(machine!=null) {
            if(!machine.isInitialized()) {
                var context=new Context();
                context.setPartialTicks(partialTick);context.setCurrentGunItem(gun,runtime);
                machine.setContext(context);machine.initialize();machine.trigger(GunAnimationConstant.INPUT_DRAW);
            } else machine.processContextIfExist(context->{
                context.setPartialTicks(partialTick);context.setCurrentGunItem(gun,runtime);
            });
        }
        return runtime;
    }

    public static GunDisplayInstance prepare(ItemStack gun,float partialTick) {
        var display=bind(gun,partialTick);
        if(display!=null){
            var machine=display.getAnimationStateMachine();
            if(machine!=null)machine.update();
        }
        return display;
    }

    public static void fired(ItemStack gun) {
        var display=bind(gun,Minecraft.getInstance().getFrameTime());
        if(display==null)return;
        previousShot=lastShot;lastShot=System.currentTimeMillis();
        var machine=display.getAnimationStateMachine();
        if(machine!=null)machine.trigger(GunAnimationConstant.INPUT_SHOOT);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();var p=mc.player;
        if(!VRClient.active()||p==null||!p.isAlive()||p.isSpectator()) {clear();return;}
        if(TimelessAPI.getGunDisplay(p.getOffhandItem()).isEmpty()){clear();return;}
        if(mc.isPaused())return;
        var display=bind(p.getOffhandItem(),mc.getFrameTime());
        if(display!=null&&display.getAnimationStateMachine()!=null)display.getAnimationStateMachine().visualUpdate();
    }

    /** Read this hand's state, even while the other hand shoots/reloads/aims. */
    public static final class Context extends GunAnimationStateContext {
        private ItemStack gun=ItemStack.EMPTY;
        @Override public void setCurrentGunItem(ItemStack gun,GunDisplayInstance display){
            super.setCurrentGunItem(gun,display);this.gun=gun;
        }
        @Override public long getShootInterval(){return VRDualWieldClient.shootInterval(gun);}
        @Override public long getLastShootTimestamp(){return previousShot;}
        @Override public long getShootCoolDown(){return VRDualWieldClient.shootCooldown();}
        @Override public void adjustClientShootInterval(long delta){VRDualWieldClient.adjustShootInterval(delta);}
        @Override public boolean isAiming(){return VRScopes.aiming(InteractionHand.OFF_HAND);}
        @Override public float getAimingProgress(){return isAiming()?1:0;}
        @Override public int getReloadStateType(){return ReloadState.StateType.NOT_RELOADING.ordinal();}
        @Override public float getChargeProgress(){return VRDualWieldClient.chargeProgress();}
        @Override public boolean isCharging(){return VRDualWieldClient.charging();}
        // VRServer owns physical casings; scripts must not also queue desktop shells.
        @Override public void popShellFrom(int index){}
    }
}
