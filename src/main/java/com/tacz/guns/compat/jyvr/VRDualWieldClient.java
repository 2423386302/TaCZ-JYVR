package com.tacz.guns.compat.jyvr;
import com.tacz.guns.GunMod;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.gun.FireMode;
import com.tacz.guns.network.NetworkHandler;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
@Mod.EventBusSubscriber(value=Dist.CLIENT,modid=GunMod.MOD_ID)
public final class VRDualWieldClient {
    public static final KeyMapping FIRE=new KeyMapping("key.tacz.vr_offhand_fire",org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN,"key.category.tacz");
    public static final KeyMapping SWAP=new KeyMapping("key.tacz.vr_swap_hands",org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN,"key.category.tacz");
    private static final SwapLatch swapLatch=new SwapLatch();
    public static boolean fireBlocked(){return swapLatch.blocked();}
    public static long shootCooldown(){return Math.max(0,nextShot-System.currentTimeMillis());}
    public static void adjustShootInterval(long delta){nextShot+=delta;}
    public static float chargeProgress(){return trigger.progress();}
    public static boolean charging(){return trigger.charging();}
    public static long shootInterval(ItemStack gun){
        var p=Minecraft.getInstance().player;
        if(p==null||!(gun.getItem() instanceof IGun g))return 0;
        var index=TimelessAPI.getClientGunIndex(g.getGunId(gun));if(index.isEmpty())return 0;
        var data=index.get().getGunData();var mode=g.getFireMode(gun);
        if(mode==FireMode.BURST)return Math.max(0,(long)(data.getBurstData().getMinInterval()*1000));
        var localData=new com.tacz.guns.entity.shooter.ShooterDataHolder();
        localData.cacheProperty=new com.tacz.guns.resource.modifier.AttachmentCacheProperty();localData.cacheProperty.eval(gun,data);
        return Math.max(0,VRShotContext.with(p,localData,()->data.getShootInterval(p,mode,gun)));
    }
    public static int swapHands(){
        var mc=Minecraft.getInstance();var p=mc.player;
        if(!VRClient.active()||p==null||p.isSpectator()||!p.isAlive()||p.connection==null)return 0;
        if(p.containerMenu!=p.inventoryMenu)return 0;
        if(!(p.getMainHandItem().getItem() instanceof IGun)&&!(p.getOffhandItem().getItem() instanceof IGun))return 0;
        if(!VRClient.canSwapHands()){
            p.displayClientMessage(net.minecraft.network.chat.Component.literal("请先放好手中弹匣或完成当前拉栓动作，再换手。"),true);return 0;
        }
        if(!swapLatch.swap(System.currentTimeMillis()))return 0;
        reset();VRRecoil.clear();
        p.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerActionPacket(
            net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
            net.minecraft.core.BlockPos.ZERO,net.minecraft.core.Direction.DOWN));
        return 1;
    }
    private static final OffhandTrigger trigger=new OffhandTrigger();
    private static FireMode lastMode;
    private static long nextShot;
    private static java.util.UUID identity;
    public static void reset(){nextShot=0;identity=null;trigger.reset();lastMode=null;}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;var mc=Minecraft.getInstance();var p=mc.player;
        if(!VRClient.active()||p==null||!p.isAlive()||p.isSpectator()||mc.screen!=null||mc.isPaused()){
            while(SWAP.consumeClick()){}swapLatch.press(SWAP.isDown());reset();
            if(p==null||!p.isAlive()||!VRClient.active())swapLatch.reset();return;
        }
        boolean clicked=SWAP.consumeClick();while(SWAP.consumeClick()){}
        if(swapLatch.press(SWAP.isDown()||clicked))swapHands();
        boolean firing=FIRE.isDown()||mc.options.keyUse.isDown()||mc.options.keyAttack.isDown()||com.tacz.guns.client.input.ShootKey.SHOOT_KEY.isDown();
        swapLatch.update(firing,System.currentTimeMillis());
        if(swapLatch.blocked()){reset();return;}
        ItemStack gun=p.getOffhandItem();
        if(!(gun.getItem() instanceof IGun g)||!gun.hasTag()||!gun.getTag().hasUUID(VRServer.ID)){reset();return;}
        var id=gun.getTag().getUUID(VRServer.ID);
        boolean down=FIRE.isDown()||mc.options.keyUse.isDown();
        if(VRClient.gunHand()==InteractionHand.OFF_HAND&&VRClient.actionBusy()){trigger.reset();return;}
        if(!id.equals(identity)){identity=id;nextShot=0;trigger.reset();lastMode=null;return;}
        var index=TimelessAPI.getClientGunIndex(g.getGunId(gun));
        if(index.isEmpty())return;var data=index.get().getGunData();
        var mode=g.getFireMode(gun);
        boolean continuous=mode==FireMode.AUTO||(mode==FireMode.BURST&&data.getBurstData().isContinuousShoot());
        if(lastMode!=mode){trigger.reset();lastMode=mode;}
        var charge=data.getChargeData(mode);
        float progress=trigger.update(down,continuous,System.currentTimeMillis()>=nextShot,
            charge==null?null:charge.getChargeType().name(),charge==null?0:charge.getIncreasePerTick(),
            charge==null?0:charge.getDecreasePerTick(),charge==null?0:charge.getMaxCharge(),
            charge==null?0:charge.getFireThreshold(),charge==null?0:charge.getDecreaseOnFire(),charge!=null&&charge.isChargeDuringCooldown());
        if(progress>=0){
            VRGunGeometry.sendShot(gun,InteractionHand.OFF_HAND);
            NetworkHandler.CHANNEL.sendToServer(new VROffhandFireMessage(id,progress));
            nextShot=System.currentTimeMillis()+Math.max(50,shootInterval(gun));
        }
    }
    @SubscribeEvent public static void preventUse(net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered e){
        var p=Minecraft.getInstance().player;
        if(VRClient.active()&&p!=null&&p.getOffhandItem().getItem() instanceof IGun&&e.isUseItem()){e.setCanceled(true);e.setSwingHand(false);}
    }
    public static void fired(ItemStack gun){
        var mc=Minecraft.getInstance();if(mc.player==null||!VRDualWield.sameGun(gun,mc.player.getOffhandItem()))return;
        VRRecoil.fire(gun,InteractionHand.OFF_HAND);
        // The confirmation carries post-shot ammo, before the inventory's next sync tick.
        // Apply only these server-owned fields; do not replace unrelated local attachment data.
        ItemStack local=mc.player.getOffhandItem();
        if(gun.getItem() instanceof IGun source && local.getItem() instanceof IGun target){
            target.setCurrentAmmoCount(local,source.getCurrentAmmoCount(gun));
            target.setBulletInBarrel(local,source.hasBulletInBarrel(gun));
        }
        VROffhandAnimation.fired(local);
        if(!(gun.getItem() instanceof IGun g))return;
        TimelessAPI.getGunDisplay(gun).ifPresent(display->TimelessAPI.getClientGunIndex(g.getGunId(gun)).ifPresent(index->{
            var cache=new com.tacz.guns.resource.modifier.AttachmentCacheProperty();cache.eval(gun,index.getGunData());
            it.unimi.dsi.fastutil.Pair<Integer,Boolean> silence=cache.getCache(com.tacz.guns.resource.modifier.custom.SilenceModifier.ID);
            if(silence.right())com.tacz.guns.client.sound.SoundPlayManager.playSilenceSound(mc.player,display,index.getGunData());
            else com.tacz.guns.client.sound.SoundPlayManager.playShootSound(mc.player,display,index.getGunData());
        }));
    }
    public static int setMainHand(boolean left){
        var mc=Minecraft.getInstance();
        try{
            String owner="org.vivecraft.client_vr.ClientDataHolderVR";
            Object holder=VivecraftAccess.call(owner,"getInstance",null);
            Object settings=holder.getClass().getField("vrSettings").get(holder);
            settings.getClass().getField("reverseHands").setBoolean(settings,left);
            VivecraftAccess.call(settings.getClass().getName(),"saveOptions",settings);
            mc.options.mainHand().set(left?net.minecraft.world.entity.HumanoidArm.LEFT:net.minecraft.world.entity.HumanoidArm.RIGHT);
            mc.options.save();mc.options.broadcastOptions();
            reset();VRRecoil.clear();
            if(mc.player!=null)mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(left?"主持枪手已设为左手；若手柄按键尚未互换，请重启游戏。":"主持枪手已设为右手；若手柄按键尚未互换，请重启游戏。"),false);
            return 1;
        }catch(ReflectiveOperationException|LinkageError e){
            if(mc.player!=null)mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("请在 Vivecraft 设置中切换 Reverse Hands，并重启游戏。"),false);
            GunMod.LOGGER.warn("Unable to change Vivecraft handedness",e);return 0;
        }
    }
}
