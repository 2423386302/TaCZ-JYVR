package com.tacz.guns.compat.jyvr;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;
import java.util.List;

/** A persistent magazine; ammo lives here while detached, never in a client-only counter. */
public final class VRMagazineItem extends Item {
    public VRMagazineItem() { super(new Item.Properties().stacksTo(1)); }
    
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (com.tacz.guns.compat.jyvr.fabric.VRNbt.has(stack)) {
            lines.add(Component.literal(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(stack).getString("GunId")));
            lines.add(Component.translatable("jyvr.magazine_rounds", com.tacz.guns.compat.jyvr.fabric.VRNbt.get(stack).getInt("Rounds")));
        }
    }
}
