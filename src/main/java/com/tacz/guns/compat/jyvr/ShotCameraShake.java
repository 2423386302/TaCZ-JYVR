package com.tacz.guns.compat.jyvr;

/** Bounded shot impulses in radians. Sampling never changes tracking or accumulates camera angles. */
public final class ShotCameraShake {
    public record Angles(float pitch, float yaw, float roll) {
        public static final Angles ZERO = new Angles(0, 0, 0);
    }
    private record Shot(long start, RecoilProfile profile, float side, float support) {}
    private final Shot[] shots = new Shot[32];
    private int next;
    public void clear() { java.util.Arrays.fill(shots, null); next = 0; }
    public void fire(long now, RecoilProfile profile, float side, boolean unsupported) {
        shots[next] = new Shot(now, profile, side < 0 ? -1 : 1, unsupported ? 1.65f : 1f);
        next = (next + 1) % shots.length;
    }
    public Angles sample(long now, float strength) {
        if (!Float.isFinite(strength) || strength <= 0) return Angles.ZERO;
        float pitch = 0, yaw = 0, roll = 0;
        for (Shot shot : shots) {
            if (shot == null) continue;
            float t = (now - shot.start()) / 1e9f;
            float envelope = shot.profile().envelope(t);
            if (envelope == 0) continue;
            float amplitude = shot.profile().cameraRadians() * envelope * shot.support();
            // Quick upward kick, a small alternating lateral pulse, then exact return to neutral.
            pitch -= amplitude * (.75f + .25f * (float) Math.cos(t * 65));
            yaw += amplitude * .32f * shot.side() * (float) Math.sin(t * 82);
            roll += amplitude * .18f * shot.side() * (float) Math.sin(t * 65);
        }
        float scale = Math.min(strength, 3);
        return new Angles(limit(pitch * scale, 2.5f), limit(yaw * scale, .9f), limit(roll * scale, .5f));
    }
    private static float limit(float value, float degrees) {
        float bound = (float) Math.toRadians(degrees);
        return Math.max(-bound, Math.min(bound, value));
    }
}
