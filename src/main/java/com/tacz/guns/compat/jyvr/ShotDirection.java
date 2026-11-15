package com.tacz.guns.compat.jyvr;
/** Minecraft pitch/yaw convention, independent of Vivecraft's generic projectile aim override. */
public final class ShotDirection {
    public record Angles(float pitch,float yaw) {}
    public record Direction(double x,double y,double z) {}
    public static Angles angles(double x,double y,double z){
        double length=Math.sqrt(x*x+y*y+z*z);
        if(!Double.isFinite(length)||length<1e-9)throw new IllegalArgumentException("Invalid shot direction");
        return new Angles((float)-Math.toDegrees(Math.asin(Math.max(-1,Math.min(1,y/length)))),
            (float)Math.toDegrees(Math.atan2(-x,z)));
    }
    public static Direction direction(float pitch,float yaw,float roll){
        double p=Math.toRadians(pitch),y=Math.toRadians(yaw);
        return new Direction(-Math.sin(y)*Math.cos(p),-Math.sin(Math.toRadians(pitch+roll)),Math.cos(y)*Math.cos(p));
    }
}
