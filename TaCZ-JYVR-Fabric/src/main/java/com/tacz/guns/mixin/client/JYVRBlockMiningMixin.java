package com.tacz.guns.mixin.client;

import com.tacz.guns.compat.jyvr.VRClient;
import com.tacz.guns.compat.jyvr.VRHands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Covers vanilla clicks, continued mining, and Vivecraft's direct swing-mining calls. */
@Mixin(MultiPlayerGameMode.class)
public class JYVRBlockMiningMixin {
    @Inject(method={"startDestroyBlock","continueDestroyBlock"},at=@At("HEAD"),cancellable=true)
    private void jyvr$armedMining(BlockPos pos,Direction face,CallbackInfoReturnable<Boolean> ci){
        if(VRClient.active()&&VRHands.armed(Minecraft.getInstance().player)){
            ((MultiPlayerGameMode)(Object)this).stopDestroyBlock();
            ci.setReturnValue(false);
        }
    }
}
