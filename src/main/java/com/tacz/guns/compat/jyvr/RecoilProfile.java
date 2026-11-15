package com.tacz.guns.compat.jyvr;
/** Deterministic envelope; units are metres, radians and seconds. */
public record RecoilProfile(float kick, float pitch, float blur, float duration) {
    public static RecoilProfile of(String type) {
        return switch (type) {
            case "pistol" -> new RecoilProfile(.035f,.105f,.35f,.15f);
            case "smg" -> new RecoilProfile(.027f,.075f,.25f,.12f);
            case "mg" -> new RecoilProfile(.055f,.135f,.65f,.19f);
            case "sniper" -> new RecoilProfile(.080f,.195f,.90f,.24f);
            case "shotgun" -> new RecoilProfile(.075f,.180f,.80f,.22f);
            case "rpg" -> new RecoilProfile(.090f,.210f,1f,.28f);
            default -> new RecoilProfile(.045f,.120f,.50f,.17f);
        };
    }
    /** Base camera amplitude: SMG .30, pistol .42, rifle .60, MG .78, shotgun .96, sniper 1.08, RPG 1.20 degrees. */
    public float cameraRadians() { return (float) Math.toRadians(blur * 1.2f); }
    public float blurEnvelope(float seconds){
        if(!Float.isFinite(seconds)||seconds<0||seconds>=duration+.08f)return 0;
        if(seconds<.04f)return 1;
        float decay=1-(seconds-.04f)/(duration+.04f);
        return decay*decay;
    }
    public float envelope(float seconds) {
        if (!Float.isFinite(seconds) || seconds < 0 || seconds >= duration) return 0;
        float decay=1-seconds/duration;
        return Math.min(1,seconds/.008f)*decay*decay;
    }
}
