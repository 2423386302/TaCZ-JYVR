package com.tacz.jyvr.test.mixin;
import com.tacz.jyvr.test.SmokeServer;
import com.tacz.guns.compat.jyvr.VivecraftAccess;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=VivecraftAccess.class,remap=false)
public abstract class TrackingMixin {
    @Inject(method="serverPose",at=@At("HEAD"),cancellable=true,remap=false)
    private static void testPose(Player p,CallbackInfoReturnable<VivecraftAccess.Pose> ci){
        if(p==SmokeServer.player&&SmokeServer.pose!=null)ci.setReturnValue(SmokeServer.pose);
    }
}
