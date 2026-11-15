package com.tacz.jyvr.test.mixin;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Test-only: keep the disposable test client out of the user's desktop. */
@Mixin(Window.class)
public abstract class HiddenWindowMixin {
    @Inject(method="<init>",at=@At("RETURN"))
    private void jyvr$hide(CallbackInfo ci) {
        if(Boolean.getBoolean("jyvr.test.render")) GLFW.glfwHideWindow(((Window)(Object)this).getWindow());
    }
}
