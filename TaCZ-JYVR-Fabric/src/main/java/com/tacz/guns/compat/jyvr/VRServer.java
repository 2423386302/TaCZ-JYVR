package com.tacz.guns.compat.jyvr;

import com.tacz.guns.GunMod;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.api.event.common.GunReloadEvent;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.IAmmo;
import com.tacz.guns.init.ModItems;
import com.tacz.guns.resource.pojo.data.gun.FeedType;
import com.tacz.guns.util.AttachmentDataUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import com.tacz.guns.compat.jyvr.fabric.TickEvent;
import java.util.UUID;

public final class VRServer {
    public static final String ID = "JYVRGun", OUT = "JYVRMagazineOut";
    public static final String OPEN="JYVROpenAction", SPENT="JYVRSpentCases";
    public static boolean open(ItemStack gun){return com.tacz.guns.compat.jyvr.fabric.VRNbt.has(gun)&&com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).getBoolean(OPEN);}
    public static void fired(net.minecraft.world.entity.LivingEntity entity,ItemStack gun){
        if(!(entity instanceof ServerPlayer p)||VivecraftAccess.serverPose(p)==null)return;
        VRDualWield.fired(p,gun);
        var m=VRWeapon.get(gun);
        if(m.retainsCases())com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).putInt(SPENT,Math.min(64,com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).getInt(SPENT)+1));
        else effect(p,gun,1);
    }
    private static void effect(ServerPlayer p,ItemStack gun,int count){
        if(count>0)com.tacz.guns.network.NetworkHandler.sendToClientPlayer(new VRCasingMessage(gun.copy(),Math.min(64,count)),p);
    }
    private static void eject(ServerPlayer p,ItemStack gun){int count=com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).getInt(SPENT);com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).remove(SPENT);effect(p,gun,count);}
    public static final String RACK_OPEN="JYVRRackOpen";
    private static final String LAST_ACTION = "JYVRActionTick";
    public static boolean detached(ItemStack stack) { return com.tacz.guns.compat.jyvr.fabric.VRNbt.has(stack) && com.tacz.guns.compat.jyvr.fabric.VRNbt.get(stack).getBoolean(OUT); }
    public static boolean manual(net.minecraft.world.entity.LivingEntity entity, ItemStack stack) {
        if (!(entity instanceof net.minecraft.world.entity.player.Player player) || !(stack.getItem() instanceof IGun g)) return false;
        return !g.useInventoryAmmo(stack) && !g.useDummyAmmo(stack) &&
            TimelessAPI.getCommonGunIndex(g.getGunId(stack)).map(i -> (i.getGunData().getReloadData().getType()==FeedType.MAGAZINE || i.getGunData().getReloadData().getType()==FeedType.MANUAL) && !i.getGunData().getReloadData().isInfinite()).orElse(false)
            && VivecraftAccess.serverPose(player)!=null;
    }
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        if(p.tickCount%20==0) {
            VRHeldMagazine.migrate(p);
            if(!VRHeldMagazine.get(p).isEmpty() && (!manual(p,VRHands.gun(p)) || !VRHands.free(p).isEmpty()))VRHeldMagazine.store(p);
            VRHeldMagazine.sync(p);
        }
        ItemStack s = p.getMainHandItem();
        if (s.getItem() instanceof IGun && !com.tacz.guns.compat.jyvr.fabric.VRNbt.get(s).hasUUID(ID)) {
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(s).putUUID(ID, UUID.randomUUID());
            p.getInventory().setChanged();
        }
    }
    public static void reload(GunReloadEvent e) {
        if (manual(e.getEntity(),e.getGunItemStack())) {e.setCanceled(true);return;}
        if(e.getLogicalSide().isServer()&&e.getEntity() instanceof net.minecraft.world.entity.player.Player player&&VivecraftAccess.serverPose(player)==null){
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(e.getGunItemStack()).remove(RACK_OPEN);com.tacz.guns.compat.jyvr.fabric.VRNbt.get(e.getGunItemStack()).remove(OPEN);com.tacz.guns.compat.jyvr.fabric.VRNbt.get(e.getGunItemStack()).remove(SPENT);
        }
        if (!detached(e.getGunItemStack())) return;
        if (e.getEntity() instanceof net.minecraft.world.entity.player.Player player && VivecraftAccess.serverPose(player) == null) {
            if (e.getLogicalSide().isServer()) com.tacz.guns.compat.jyvr.fabric.VRNbt.get(e.getGunItemStack()).remove(OUT);
        } else e.setCanceled(true);
    }
    private static void hint(ServerPlayer p, String key) { p.displayClientMessage(Component.translatable("jyvr." + key), true); }
    
    
    public static void handle(ServerPlayer p, VRActionMessage m) {
        if(!m.valid())return;
        int result=handleAction(p,m);
        if(m.action()==VRActionMessage.RACK){
            ItemStack gun=p.getItemInHand(InteractionHand.values()[m.hand()]);
            if(gun.getItem() instanceof IGun g && com.tacz.guns.compat.jyvr.fabric.VRNbt.has(gun) && com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).hasUUID(ID) && m.gun().equals(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).getUUID(ID)))
                com.tacz.guns.network.NetworkHandler.sendToClientPlayer(new VRActionResultMessage(m.gun(),m.sequence(),result,g.getCurrentAmmoCount(gun),g.hasBulletInBarrel(gun)),p);
        }
    }
    private static void chamber(ItemStack gun,IGun g,com.tacz.guns.resource.pojo.data.gun.Bolt bolt){
        if(bolt==com.tacz.guns.resource.pojo.data.gun.Bolt.OPEN_BOLT)return;
        var result=MagazineMath.rack(g.getCurrentAmmoCount(gun),g.hasBulletInBarrel(gun));
        g.setCurrentAmmoCount(gun,result.magazine());g.setBulletInBarrel(gun,result.loaded());
    }
    private static int handleAction(ServerPlayer p, VRActionMessage m) {
        if (!m.valid() || !p.isAlive() || p.isSpectator() || p.containerMenu != p.inventoryMenu ||
            m.slot() != p.getInventory().selected || m.hand()!=VRHands.gunHand(p).ordinal()) return 0;
        ItemStack gun = p.getItemInHand(InteractionHand.values()[m.hand()]);
        if (!(gun.getItem() instanceof IGun g) || !com.tacz.guns.compat.jyvr.fabric.VRNbt.has(gun) || !com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).hasUUID(ID) ||
            !m.gun().equals(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).getUUID(ID))) return 0;
        var pose = VRHands.interactionPose(VivecraftAccess.serverPose(p),InteractionHand.values()[m.hand()]);
        if (pose == null) { hint(p, "server_vr_required"); return 0; }
        long now = p.level().getGameTime();
        var state = ((cn.sh1rocu.tacz.api.extension.IEntityPersistentData)p).tacz$getPersistentData();
        if (m.action()!=VRActionMessage.RACK_OPEN && state.contains(LAST_ACTION) && now >= state.getLong(LAST_ACTION) && now - state.getLong(LAST_ACTION) < 3) return 2;
        state.putLong(LAST_ACTION, now);
        var op = IGunOperator.fromLivingEntity(p);
        boolean shotSensitive=m.action()!=VRActionMessage.RACK&&m.action()!=VRActionMessage.RACK_OPEN;
        boolean busy=m.hand()==1?VRDualWield.actionBusy(p,gun,shotSensitive):
            op.getSynReloadState().getStateType().isReloading() || op.getSynIsBolting() ||
            op.getSynDrawCoolDown()>0 || (shotSensitive&&op.getSynShootCoolDown()>0);
        if (busy) {
            if (m.action()==VRActionMessage.INSERT) hint(p,"wait_gun");
            return 2;
        }
        var idx = TimelessAPI.getCommonGunIndex(g.getGunId(gun));
        if (idx.isEmpty() || g.useInventoryAmmo(gun) || g.useDummyAmmo(gun) ||
            (idx.get().getGunData().getReloadData().getType() != FeedType.MAGAZINE && idx.get().getGunData().getReloadData().getType()!=FeedType.MANUAL) ||
            idx.get().getGunData().getReloadData().isInfinite()) { hint(p, "unsupported_feed"); return 0; }
        var mechanics=VRWeapon.get(gun);
        // Old versions allowed tube-fed weapons to retain an irrelevant detached-magazine tag.
        if(mechanics.loose())com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).remove(OUT);
        int capacity = AttachmentDataUtils.getAmmoCountWithAttachment(gun, idx.get().getGunData());
        if (capacity < 1 || capacity > 10000) return 0;
        if(!VRHands.free(p).isEmpty()) { hint(p,"offhand_occupied"); return 0; }
        ItemStack off = VRHeldMagazine.get(p);
        double hands = pose.off().position().distanceTo(pose.main().position());
        double beltY = pose.head().position().y - pose.off().position().y;
        double beltXZ = Math.hypot(pose.head().position().x - pose.off().position().x, pose.head().position().z - pose.off().position().z);
        boolean belt = beltY > 0.35 && beltY < 1.25 && beltXZ < 0.8;
        if (m.action() == VRActionMessage.DETACH) {
            if (mechanics.loose() || (mechanics.gated()&&!open(gun)) || hands > 1.35 || !off.isEmpty() || detached(gun)) return 0;
            int rounds = g.getCurrentAmmoCount(gun);
            if (rounds < 0 || rounds > capacity) return 0;
            ItemStack mag = new ItemStack(com.tacz.guns.compat.jyvr.fabric.JYVRFabric.VR_MAGAZINE);
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).putString("GunId", g.getGunId(gun).toString());
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).putString("AmmoId", idx.get().getGunData().getAmmoId().toString());
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).putInt("Rounds", rounds);
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).put("VisualGun", com.tacz.guns.compat.jyvr.fabric.VRNbt.save(gun));
            g.setCurrentAmmoCount(gun, 0);
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).putBoolean(OUT, true);
            VRHeldMagazine.set(p,mag);
            hint(p, "detached");
        } else if (m.action() == VRActionMessage.STORE) {
            if (!belt || !off.is(com.tacz.guns.compat.jyvr.fabric.JYVRFabric.VR_MAGAZINE)) return 0;
            if(!VRHeldMagazine.store(p))hint(p,"invalid_magazine");
            else hint(p,"stored_ammo");
        } else if (m.action() == VRActionMessage.TAKE) {
            if (!belt || !off.isEmpty()) return 0;
            int limit=mechanics.loose()?1:capacity;
            int count = 0;
            for (ItemStack s : p.getInventory().items) {
                if (s.getItem() instanceof IAmmo a && a.isAmmoOfGun(gun, s)) {
                    int n = MagazineMath.take(s.getCount(), limit - count);
                    s.shrink(n); count += n;
                    if (count == limit) break;
                }
            }
            if (count == 0) { hint(p,"no_ammo"); return 0; }
            ItemStack mag = new ItemStack(com.tacz.guns.compat.jyvr.fabric.JYVRFabric.VR_MAGAZINE);
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).putString("GunId", g.getGunId(gun).toString());
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).putString("AmmoId", idx.get().getGunData().getAmmoId().toString());
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).putInt("Rounds", count);
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).putBoolean("LooseRound",mechanics.loose());
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).put("VisualGun", com.tacz.guns.compat.jyvr.fabric.VRNbt.save(gun));
            VRHeldMagazine.set(p,mag);
            hint(p, "taken");
        } else if (m.action() == VRActionMessage.INSERT) {
            if (hands > 1.35) { hint(p,"hands_too_far"); return 0; }
            if (mechanics.loose() || (mechanics.gated()&&!open(gun))) return 0;
            if (!detached(gun) || g.getCurrentAmmoCount(gun)!=0) { hint(p,"well_not_empty"); return 0; }
            if (!compatible(off,gun,g,capacity)) { hint(p,"wrong_magazine"); return 0; }
            var transfer = MagazineMath.insert(0, com.tacz.guns.compat.jyvr.fabric.VRNbt.get(off).getInt("Rounds"), capacity);
            g.setCurrentAmmoCount(gun, transfer.gun());
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).remove(OUT);
            VRHeldMagazine.set(p,ItemStack.EMPTY);
            hint(p, "inserted");
        } else if(m.action()==VRActionMessage.TOGGLE){
            if(!mechanics.gated()||hands>1.35||!off.isEmpty())return 0;
            boolean next=!open(gun);com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).putBoolean(OPEN,next);
            if(next)eject(p,gun);
            else if(mechanics.loose())chamber(gun,g,idx.get().getGunData().getBolt());
            hint(p,next?"action_open":"action_closed");
        } else if(m.action()==VRActionMessage.LOAD){
            int rounds=g.getCurrentAmmoCount(gun);
            if(!mechanics.loose()||hands>1.35||!WeaponMechanics.mayLoad(mechanics,open(gun),rounds+((mechanics.feed()==WeaponMechanics.Feed.CHAMBERS||mechanics.feed()==WeaponMechanics.Feed.SINGLE)&&g.hasBulletInBarrel(gun)?1:0),capacity)
                ||!compatible(off,gun,g,capacity)||!com.tacz.guns.compat.jyvr.fabric.VRNbt.get(off).getBoolean("LooseRound")||com.tacz.guns.compat.jyvr.fabric.VRNbt.get(off).getInt("Rounds")!=1)return 0;
            g.setCurrentAmmoCount(gun,rounds+1);
            if(mechanics.motion()==WeaponMechanics.Motion.NONE)chamber(gun,g,idx.get().getGunData().getBolt());
            VRHeldMagazine.set(p,ItemStack.EMPTY);hint(p,"round_loaded");
            p.serverLevel().playSound(null,p.getX(),p.getEyeY(),p.getZ(),idx.get().getGunData().getAmmoId().getPath().contains("12g")?com.tacz.guns.compat.jyvr.fabric.JYVRFabric.INSERT_SHELL:com.tacz.guns.compat.jyvr.fabric.JYVRFabric.INSERT_ROUND,net.minecraft.sounds.SoundSource.PLAYERS,.55f,1f);
        } else if (m.action() == VRActionMessage.RACK_OPEN) {
            if (!mechanics.returnStroke() || hands>1.35 || open(gun) || !off.isEmpty()) return 0;
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).putBoolean(RACK_OPEN,true);
            eject(p,gun); // Spent count is consumed here: reopening/retries cannot duplicate cases.
        } else if (m.action() == VRActionMessage.RACK) {
            if (hands > 1.35 || (!mechanics.loose()&&detached(gun)) || open(gun) || !off.isEmpty() || mechanics.motion()==WeaponMechanics.Motion.NONE) return 0;
            eject(p,gun); // Recovery only: normally SPENT was already consumed by RACK_OPEN.
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(gun).remove(RACK_OPEN);
            if (idx.get().getGunData().getBolt()!=com.tacz.guns.resource.pojo.data.gun.Bolt.OPEN_BOLT) {
                var chamber=MagazineMath.rack(g.getCurrentAmmoCount(gun),g.hasBulletInBarrel(gun));
                g.setCurrentAmmoCount(gun,chamber.magazine());
                g.setBulletInBarrel(gun,chamber.loaded());
            }
        }
        p.getInventory().setChanged();
        p.inventoryMenu.broadcastChanges();
        return 1;
    }
    private static boolean compatible(ItemStack s, ItemStack gun, IGun g, int capacity) {
        return s.is(com.tacz.guns.compat.jyvr.fabric.JYVRFabric.VR_MAGAZINE) && com.tacz.guns.compat.jyvr.fabric.VRNbt.has(s) && s.getCount() == 1 &&
            g.getGunId(gun).toString().equals(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(s).getString("GunId")) &&
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(s).getInt("Rounds") >= 0 && com.tacz.guns.compat.jyvr.fabric.VRNbt.get(s).getInt("Rounds") <= capacity;
    }
}
