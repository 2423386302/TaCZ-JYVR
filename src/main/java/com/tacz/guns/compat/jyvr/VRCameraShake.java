package com.tacz.guns.compat.jyvr;

import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/** Render-only camera rotation, latched once before Vivecraft renders all eyes for a frame. */
public final class VRCameraShake {
    private static final ShotCameraShake motion = new ShotCameraShake();
    private static ShotCameraShake.Angles frame = ShotCameraShake.Angles.ZERO;
    private static boolean rendering;
    public static void fire(long now, RecoilProfile profile, float side, boolean unsupported) {
        if (VRConfig.CAMERA_SHAKE.get()) motion.fire(now, profile, side, unsupported);
    }
    public static void clear() { motion.clear(); frame = ShotCameraShake.Angles.ZERO; rendering = false; }
    public static void beginFrame() {
        var mc = Minecraft.getInstance();
        rendering = VRClient.active() && mc.player != null && mc.level != null && !mc.isPaused();
        frame = rendering && VRConfig.CAMERA_SHAKE.get()
            ? motion.sample(System.nanoTime(), VRConfig.CAMERA_SHAKE_STRENGTH.get().floatValue())
            : ShotCameraShake.Angles.ZERO;
    }
    public static void endFrame() { rendering = false; }
    public static Matrix4f projection(Matrix4f original, String pass) {
        // The optical scope has its own gun-mounted camera. Do not alter it, third-person
        // cameras, tracking poses, bullet directions, or Vivecraft's cached eye projection.
        if (!rendering || !("LEFT".equals(pass) || "RIGHT".equals(pass) || "CENTER".equals(pass))
            || frame.equals(ShotCameraShake.Angles.ZERO)) return original;
        return new Matrix4f(original).rotateXYZ(frame.pitch(), frame.yaw(), frame.roll());
    }
}
