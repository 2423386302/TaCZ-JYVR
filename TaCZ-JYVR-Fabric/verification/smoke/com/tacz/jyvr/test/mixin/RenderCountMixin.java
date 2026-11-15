package com.tacz.jyvr.test.mixin;
import com.tacz.guns.compat.jyvr.VRClient;
import com.tacz.jyvr.test.RenderRuntimeChecks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=VRClient.class,remap=false)
public abstract class RenderCountMixin {
    @Inject(method="render",at=@At("RETURN"),remap=false)
    private static void count(CallbackInfo ci){if(Boolean.getBoolean("jyvr.test.render"))RenderRuntimeChecks.gunDraws++;}
}
