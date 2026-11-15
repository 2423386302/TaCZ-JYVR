package com.tacz.guns.compat.jyvr;

/** Render-thread publication, after world AND entity composition. One texture per logical hand. */
public final class ScopeSceneFrame {
    private static final int[] completed = {-1, -1};
    private ScopeSceneFrame() {}
    // Controller 0/1 are logical main/off; reverseHands is applied by Vivecraft itself.
    public static int hand(String pass) {
        return "SCOPER".equals(pass)?0:"SCOPEL".equals(pass)?1:-1;
    }
    public static String pass(int hand) {
        if(hand<0||hand>1)throw new IllegalArgumentException("Invalid scope hand");
        return hand==0?"SCOPER":"SCOPEL";
    }
    public static void begin() { completed[0]=completed[1]=-1; }
    public static void complete(int hand,int texture) {
        if(hand>=0&&hand<2)completed[hand]=texture>0?texture:-1;
    }
    public static int texture(int hand) { return hand>=0&&hand<2?completed[hand]:-1; }
    public static void complete(int texture) { complete(0,texture); }
    public static int texture() { return texture(0); }
}
