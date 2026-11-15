package com.tacz.guns.compat.jyvr;

import com.tacz.guns.api.item.IGun;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Interaction roles only: never swaps inventory, tracked poses, or saved handedness settings. */
public final class VRHands {
    public static InteractionHand select(boolean mainGun,boolean offGun){
        return !mainGun&&offGun?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
    }
    public static InteractionHand gunHand(Player player){
        return player==null?InteractionHand.MAIN_HAND:select(player.getMainHandItem().getItem() instanceof IGun,player.getOffhandItem().getItem() instanceof IGun);
    }
    public static InteractionHand other(InteractionHand hand){return hand==InteractionHand.MAIN_HAND?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;}
    public static ItemStack gun(Player player){return player==null?ItemStack.EMPTY:player.getItemInHand(gunHand(player));}
    public static ItemStack free(Player player){return player==null?ItemStack.EMPTY:player.getItemInHand(other(gunHand(player)));}
    public static boolean armed(Player player){return player!=null&&(player.getMainHandItem().getItem() instanceof IGun||player.getOffhandItem().getItem() instanceof IGun);}
    public static VivecraftAccess.Pose interactionPose(VivecraftAccess.Pose physical,InteractionHand gunHand){
        return physical==null||gunHand==InteractionHand.MAIN_HAND?physical:new VivecraftAccess.Pose(physical.head(),physical.off(),physical.main());
    }
}
