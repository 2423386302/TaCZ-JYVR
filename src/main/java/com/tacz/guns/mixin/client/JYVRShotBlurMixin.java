package com.tacz.guns.mixin.client;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** After Vivecraft has copied/composited the scene to its final per-eye framebuffer. */
@Pseudo
@Mixin(targets="org.vivecraft.client_vr.render.helpers.ShaderHelper",remap=false)
public abstract class JYVRShotBlurMixin {
    @Inject(method="doVrPostProcess",at=@At("RETURN"),require=0,remap=false)
    private static void jyvr$finalEyeBlur(CallbackInfo ci){
        com.tacz.guns.compat.jyvr.VRShotBlur.render();
    }
}
