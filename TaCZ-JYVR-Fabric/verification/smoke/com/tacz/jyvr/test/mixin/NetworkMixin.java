package com.tacz.jyvr.test.mixin;
import com.tacz.jyvr.test.SmokeServer;
import com.tacz.guns.network.NetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=NetworkHandler.class,remap=false)
public abstract class NetworkMixin {
    @Inject(method={"sendToClientPlayer","sendToTrackingEntity","sendToTrackingEntityAndSelf"},at=@At("HEAD"),cancellable=true,remap=false)
    private static void noPeer(CallbackInfo ci){if(SmokeServer.player!=null)ci.cancel();}
}
