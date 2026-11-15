package com.tacz.guns.compat.jyvr;

import org.joml.*;
import java.util.Locale;

/** Controller-local metres, shared by rendering, networking and server-side shot placement. */
public final class GunPoseMath {
    public static final float GRIP_RADIUS=.09f, GRIP_RELEASE=.12f;
    public static boolean validPoint(Vector3fc v,float limit){
        return Float.isFinite(v.x())&&Float.isFinite(v.y())&&Float.isFinite(v.z())&&v.lengthSquared()<=limit*limit;
    }
    public static Vector3f worldPoint(Vector3fc hand,Quaternionfc rotation,float scale,Vector3fc local){
        return new Quaternionf(rotation).transform(new Vector3f(local).mul(scale)).add(hand);
    }
    public static Vector3f forward(Matrix4fc frame){
        return frame.transformDirection(new Vector3f(0,0,-1)).normalize();
    }
    public static Vector3f aim(Vector3fc muzzle,Vector3fc sight,Vector3fc forward){
        // The same optic axis for both hands; finite-distance zero removes lateral parallax.
        return new Vector3f(forward).mul(128).add(sight).sub(muzzle).normalize();
    }
    public static boolean oneHanded(String type){
        String t=type==null?"":type.toLowerCase(Locale.ROOT);
        return t.equals("pistol")||t.equals("handgun")||t.equals("revolver");
    }
    public static boolean penalty(String type,boolean otherGun,boolean supported){
        return otherGun||(!oneHanded(type)&&!supported);
    }
    public static boolean gripping(boolean pressed,boolean wasGripped,float distance){
        return pressed&&Float.isFinite(distance)&&distance<=(wasGripped?GRIP_RELEASE:GRIP_RADIUS);
    }
    public static float gripDistance(Vector3fc hand,Quaternionfc rotation,float scale,Vector3fc support,Vector3fc free){
        Vector3f delta=new Quaternionf(rotation).conjugate().transform(new Vector3f(free).sub(hand)).div(scale).sub(support);
        return java.lang.Math.max(java.lang.Math.abs(delta.x),java.lang.Math.max(java.lang.Math.abs(delta.y),java.lang.Math.abs(delta.z)));
    }
    public static float spread(float base,boolean penalty){return penalty?java.lang.Math.max(2.0f,base*4f):base;}
}
