import com.tacz.guns.compat.jyvr.*;

public class CameraShakeRegression {
    static int checks;
    static final long START = 8_000_000_000L;
    static void check(boolean b, String detail) { checks++; if (!b) throw new AssertionError(detail); }
    static float peak(ShotCameraShake motion) {
        float peak = 0;
        for (int ms = 0; ms < 500; ms++) {
            var a = motion.sample(START + ms * 1_000_000L, 1);
            check(Float.isFinite(a.pitch()) && Float.isFinite(a.yaw()) && Float.isFinite(a.roll()), "finite camera");
            check(Math.abs(a.pitch()) <= Math.toRadians(2.50001), "bounded pitch");
            peak = Math.max(peak, Math.abs(a.pitch()));
        }
        check(motion.sample(START + 500_000_000L, 1).equals(ShotCameraShake.Angles.ZERO), "returns exactly to tracking");
        return peak;
    }
    public static void main(String[] args) {
        float previous = 0;
        for (String type : new String[]{"smg", "pistol", "rifle", "mg", "shotgun", "sniper", "rpg"}) {
            var motion = new ShotCameraShake();
            check(motion.sample(START, 1).equals(ShotCameraShake.Angles.ZERO), "no idle shake");
            motion.fire(START, RecoilProfile.of(type), 1, false);
            check(motion.sample(START - 1, 1).equals(ShotCameraShake.Angles.ZERO), "not before the shot");
            float value = peak(motion); check(value > previous, "weapon type amplitude order: " + type); previous = value;
            var one = motion.sample(START + 10_000_000L, 1);
            var doubled = motion.sample(START + 10_000_000L, 2);
            check(Math.abs(one.pitch() * 2 - doubled.pitch()) < .000001, "strength scales the effect");
            check(motion.sample(START + 10_000_000L, 0).equals(ShotCameraShake.Angles.ZERO), "zero disables");
            check(motion.sample(START + 10_000_000L, Float.NaN).equals(ShotCameraShake.Angles.ZERO), "invalid strength ignored");
            motion.clear(); check(motion.sample(START + 10_000_000L, 1).equals(ShotCameraShake.Angles.ZERO), "logout/swap reset");
        }
        var a = new ShotCameraShake(); var b = new ShotCameraShake(); var p = RecoilProfile.of("rifle");
        a.fire(START, p, 1, false); b.fire(START, p, -1, false);
        var right = a.sample(START + 20_000_000L, 1); var left = b.sample(START + 20_000_000L, 1);
        check(right.pitch() == left.pitch() && right.yaw() == -left.yaw(), "offhand has equal shot feedback");
        b.clear(); b.fire(START, p, 1, true);
        check(Math.abs(b.sample(START + 20_000_000L, 1).pitch()) > Math.abs(right.pitch()) * 1.6, "unsupported shot stronger");
        a.fire(START, p, -1, false);
        check(Math.abs(a.sample(START + 20_000_000L, 1).pitch()) > Math.abs(right.pitch()), "dual shots both contribute");
        for (int i = 0; i < 10000; i++) a.fire(START, RecoilProfile.of("rpg"), 1, true);
        peak(a);
        var bounded = a.sample(START + 10_000_000L, 3);
        check(Math.abs(bounded.yaw()) <= Math.toRadians(.90001) && Math.abs(bounded.roll()) <= Math.toRadians(.50001), "rapid dual fire remains bounded");
        System.out.println("PASS CameraShakeRegression: " + checks + " assertions (type strength, both hands, support, recovery, reset, sustained fire bounds)");
    }
}
