package com.tacz.guns.compat.jyvr;

import java.io.IOException;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.tacz.guns.GunMod;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;

/** Opaque scene color for magnified VR lenses. Reticles retain their own alpha. */
public final class VRScopeShader {
    private static ShaderInstance worldColor, shotBlur;

    private VRScopeShader() {}

    public static void register(CoreShaderRegistrationCallback.RegistrationContext event) throws IOException {
        VRShotBlur.close();
        event.register(
            ResourceLocation.fromNamespaceAndPath(GunMod.MOD_ID,"vr_shot_blur"),DefaultVertexFormat.POSITION_TEX,shader->shotBlur=shader);
        event.register(
            ResourceLocation.fromNamespaceAndPath(GunMod.MOD_ID, "vr_scope_world"), DefaultVertexFormat.POSITION_TEX_COLOR,
            shader -> worldColor = shader);
    }

    public static ShaderInstance shotBlur(){return shotBlur;}
    public static ShaderInstance worldColor() { return worldColor; }
}
