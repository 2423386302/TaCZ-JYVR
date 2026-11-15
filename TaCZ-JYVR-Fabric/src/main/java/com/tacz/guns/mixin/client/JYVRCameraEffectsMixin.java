package com.tacz.guns.mixin.client;

import com.tacz.guns.client.event.CameraSetupEvent;
import com.tacz.guns.compat.jyvr.VRClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Desktop camera effects must not change physical headset tracking or the VR eye FOV. */
@Mixin(value=CameraSetupEvent.class,remap=false)
public abstract class JYVRCameraEffectsMixin {
    @Inject(method={"applyLevelCameraAnimation","applyItemInHandCameraAnimation","applyScopeMagnification",
        "applyGunModelFovModifying","initialCameraRecoil","applyCameraRecoil","onComputeMovementFov"},
        at=@At("HEAD"),cancellable=true,remap=false)
    private static void jyvr$physicalCamera(CallbackInfo ci){if(VRClient.active())ci.cancel();}
}
