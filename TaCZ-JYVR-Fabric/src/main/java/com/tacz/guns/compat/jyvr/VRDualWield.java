package com.tacz.guns.compat.jyvr;

import com.tacz.guns.GunMod;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.entity.ShootResult;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.gun.AbstractGunItem;
import com.tacz.guns.entity.shooter.*;
import com.tacz.guns.network.NetworkHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import com.tacz.guns.compat.jyvr.fabric.TickEvent;
import cn.sh1rocu.tacz.api.event.PlayerEvent;
import java.util.*;

public final class VRDualWield {
    private static final Map<UUID,State> STATES=new HashMap<>();
    private static final class State {
        final ShooterDataHolder data=new ShooterDataHolder();
        final LivingEntityDrawGun draw;
        final LivingEntityShoot shoot;
        final ItemStack stack;
        State(ServerPlayer p,ItemStack gun){
            stack=gun;draw=new LivingEntityDrawGun(p,data);shoot=new LivingEntityShoot(p,data,draw);
            VRShotContext.with(p,data,()->{draw.draw(p::getOffhandItem);return null;});
        }
    }
    public static boolean sameGun(ItemStack a,ItemStack b){
        if(a.isEmpty()||b.isEmpty())return false;
        if(a==b)return true;
        return com.tacz.guns.compat.jyvr.fabric.VRNbt.has(a)&&com.tacz.guns.compat.jyvr.fabric.VRNbt.has(b)&&com.tacz.guns.compat.jyvr.fabric.VRNbt.get(a).hasUUID(VRServer.ID)&&com.tacz.guns.compat.jyvr.fabric.VRNbt.get(b).hasUUID(VRServer.ID)
            &&com.tacz.guns.compat.jyvr.fabric.VRNbt.get(a).getUUID(VRServer.ID).equals(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(b).getUUID(VRServer.ID));
    }
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e){STATES.remove(e.getEntity().getUUID());}
    public static void stop(){STATES.clear();}
    public static void tick(TickEvent.PlayerTickEvent e){
        if(e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        ItemStack gun=p.getOffhandItem();
        if(!p.isAlive()||!(gun.getItem() instanceof IGun)||VivecraftAccess.serverPose(p)==null){STATES.remove(p.getUUID());return;}
        if(!com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).hasUUID(VRServer.ID)||sameGun(gun,p.getMainHandItem()))com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).putUUID(VRServer.ID,UUID.randomUUID());
        var state=STATES.get(p.getUUID());
        if(state==null||state.stack!=gun){state=new State(p,gun);STATES.put(p.getUUID(),state);}
        var current=state;
        VRShotContext.with(p,current.data,()->{
            if(gun.getItem() instanceof AbstractGunItem item)item.tickHeat(current.data,gun,p);
            return null;
        });
    }
    /** Manual interactions must use this gun's cooldown, never the empty/main hand's sync data. */
    public static boolean actionBusy(ServerPlayer p,ItemStack gun,boolean shotSensitive){
        var state=STATES.get(p.getUUID());
        if(state==null||state.stack!=gun)return true;
        return state.data.reloadStateType.isReloading()||state.data.isBolting||state.draw.getDrawCoolDown()>0
            ||(shotSensitive&&VRShotContext.with(p,state.data,()->state.shoot.getShootCoolDown())>0);
    }
    public static void shoot(ServerPlayer p,UUID id,float charge){
        if(!p.isAlive()||p.isSpectator()||p.containerMenu!=p.inventoryMenu)return;
        var pose=VivecraftAccess.serverPose(p);var state=STATES.get(p.getUUID());var gun=p.getOffhandItem();
        if(pose==null||state==null||state.stack!=gun||!com.tacz.guns.compat.jyvr.fabric.VRNbt.has(gun)||!com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).hasUUID(VRServer.ID)||!id.equals(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).getUUID(VRServer.ID)))return;
        // No client supplied aim, ammunition, cooldown or charge values are trusted.
        if(p.isSprinting()||VRShotContext.with(p,state.data,()->state.shoot.getShootCoolDown())>0||state.draw.getDrawCoolDown()!=0)return;
        if(!(gun.getItem() instanceof IGun g))return;
        var index=TimelessAPI.getCommonGunIndex(g.getGunId(gun));
        if(index.isEmpty()||!Float.isFinite(charge))return;
        var direction=pose.off().direction();
        float pitch=(float)-Math.toDegrees(Math.asin(net.minecraft.util.Mth.clamp(direction.y,-1,1)));
        float yaw=(float)Math.toDegrees(Math.atan2(-direction.x,direction.z));
        VRShotContext.with(p,state.data,()->state.shoot.shoot(()->pitch,()->yaw,com.tacz.guns.util.time.GunTime.nowMillis()-state.data.baseTimestamp,charge));
        p.getInventory().setChanged();p.inventoryMenu.broadcastChanges();
    }
    public static void fired(ServerPlayer p,ItemStack gun){
        if(sameGun(gun,p.getOffhandItem()))NetworkHandler.sendToClientPlayer(new VROffhandShotMessage(gun.copy()),p);
    }
}
