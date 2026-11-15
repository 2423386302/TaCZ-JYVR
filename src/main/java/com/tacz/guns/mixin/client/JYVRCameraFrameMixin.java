package com.tacz.guns.mixin.client;

import com.tacz.guns.compat.jyvr.VRCameraShake;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "org.vivecraft.client_vr.render.helpers.VRPassHelper", remap = false)
public abstract class JYVRCameraFrameMixin {
    @Inject(method = "renderAndSubmit", at = @At("HEAD"), remap = false)
    private static void jyvr$cameraFrame(CallbackInfo ci) { VRCameraShake.beginFrame(); }

    @Inject(method = "renderAndSubmit", at = @At("RETURN"), remap = false)
    private static void jyvr$cameraFrameEnd(CallbackInfo ci) { VRCameraShake.endFrame(); }
}
