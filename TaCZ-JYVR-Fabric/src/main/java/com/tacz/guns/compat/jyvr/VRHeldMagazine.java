package com.tacz.guns.compat.jyvr;

import com.tacz.guns.GunMod;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.builder.AmmoItemBuilder;
import com.tacz.guns.init.ModItems;
import com.tacz.guns.network.NetworkHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import cn.sh1rocu.tacz.api.event.PlayerEvent;
import net.minecraft.world.entity.item.ItemEntity;
import java.util.UUID;

/** Server-owned temporary hand state. No stack is inserted into the player's inventory. */
public final class VRHeldMagazine {
    private static final String KEY="JYVRHeldMagazine";
    public static ItemStack get(ServerPlayer p) { return com.tacz.guns.compat.jyvr.fabric.VRNbt.load(((cn.sh1rocu.tacz.api.extension.IEntityPersistentData)p).tacz$getPersistentData().getCompound(KEY)); }
    public static void set(ServerPlayer p,ItemStack mag) {
        if(mag.isEmpty()) ((cn.sh1rocu.tacz.api.extension.IEntityPersistentData)p).tacz$getPersistentData().remove(KEY);
        else {
            if(!com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).hasUUID("HeldId"))com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).putUUID("HeldId",UUID.randomUUID());
            ((cn.sh1rocu.tacz.api.extension.IEntityPersistentData)p).tacz$getPersistentData().put(KEY,com.tacz.guns.compat.jyvr.fabric.VRNbt.save(mag));
        }
        sync(p);
    }
    public static void sync(ServerPlayer p) {
        NetworkHandler.sendToClientPlayer(new VRMagazineStateMessage(p.getUUID(),get(p)),p);
    }
    private static ResourceLocation ammoId(ItemStack mag) {
        if(!mag.is(com.tacz.guns.compat.jyvr.fabric.JYVRFabric.VR_MAGAZINE) || !com.tacz.guns.compat.jyvr.fabric.VRNbt.has(mag) || mag.getCount()!=1) return null;
        int n=com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).getInt("Rounds");
        if(n<0 || n>10000)return null;
        ResourceLocation id=ResourceLocation.tryParse(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).getString("AmmoId"));
        return id!=null && TimelessAPI.getCommonAmmoIndex(id).isPresent()?id:null;
    }
    private static void refund(ServerPlayer p,ItemStack mag,ResourceLocation id) {
        int left=com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).getInt("Rounds");
        while(left>0) {
            ItemStack ammo=AmmoItemBuilder.create().setId(id).build();
            int n=Math.min(left,ammo.getMaxStackSize());ammo.setCount(n);left-=n;
            p.getInventory().add(ammo);
            if(!ammo.isEmpty())p.drop(ammo,false); // Full inventory never deletes paid ammunition.
        }
    }
    public static boolean store(ServerPlayer p) {
        ItemStack mag=get(p);if(mag.isEmpty())return true;
        ResourceLocation id=ammoId(mag);if(id==null)return false;
        set(p,ItemStack.EMPTY);refund(p,mag,id);
        p.getInventory().setChanged();p.inventoryMenu.broadcastChanges();return true;
    }
    /** Convert old inventory magazines once, including an old occupied offhand. */
    public static void migrate(ServerPlayer p) {
        for(int i=0;i<p.getInventory().getContainerSize();i++) {
            ItemStack old=p.getInventory().getItem(i);
            if(!old.is(com.tacz.guns.compat.jyvr.fabric.JYVRFabric.VR_MAGAZINE))continue;
            ResourceLocation id=ammoId(old);if(id==null)continue;
            p.getInventory().setItem(i,ItemStack.EMPTY);refund(p,old,id);
            p.getInventory().setChanged();
        }
    }
    public static void clonePlayer(ServerPlayer original, ServerPlayer p, boolean alive) {
        if(alive || p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            var old = ((cn.sh1rocu.tacz.api.extension.IEntityPersistentData) original).tacz$getPersistentData();
            if(old.contains(KEY)) ((cn.sh1rocu.tacz.api.extension.IEntityPersistentData) p).tacz$getPersistentData().put(KEY,old.getCompound(KEY).copy());
        }
    }
    public static void drops(net.minecraft.world.entity.LivingEntity entity) {
        if(!(entity instanceof ServerPlayer p) || p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY))return;
        ItemStack mag=get(p);ResourceLocation id=ammoId(mag);if(id==null)return;
        int left=com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).getInt("Rounds");
        while(left>0) {
            ItemStack ammo=AmmoItemBuilder.create().setId(id).build();int n=Math.min(left,ammo.getMaxStackSize());ammo.setCount(n);left-=n;
            p.drop(ammo,false);
        }
        set(p,ItemStack.EMPTY);
    }
}
