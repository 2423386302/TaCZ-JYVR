import com.tacz.guns.compat.jyvr.*;
import org.joml.*;
import java.util.Random;
public class GunPoseRegression {
    static int checks;
    static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
    public static void main(String[] args){
        Random random=new Random(310);
        for(int i=0;i<2000;i++){
            Quaternionf rotation=new Quaternionf().rotationXYZ(random.nextFloat()*6,random.nextFloat()*6,random.nextFloat()*6);
            float scale=.1f+random.nextFloat()*9.9f;
            Vector3f local=new Vector3f(random.nextFloat()-.5f,random.nextFloat()-.5f,-random.nextFloat()*2);
            Vector3f main=new Vector3f(120,65,-40),off=new Vector3f(-30,70,20);
            for(var hand:new Vector3f[]{main,off}){
                var expected=new Matrix4f().translation(hand).rotate(rotation).scale(scale).transformPosition(new Vector3f(local));
                var point=GunPoseMath.worldPoint(hand,rotation,scale,local);
                check(expected.distance(point)<.0001f,"both hands use rendered muzzle transform");
                var sight=GunPoseMath.worldPoint(hand,rotation,scale,new Vector3f(.04f,.12f,.3f));
                var forward=rotation.transform(new Vector3f(0,0,-1));
                var dir=GunPoseMath.aim(point,sight,forward);
                var localDir=rotation.transform(GunPoseMath.aim(new Vector3f(local).mul(scale),new Vector3f(.04f,.12f,.3f).mul(scale),new Vector3f(0,0,-1)));
                check(localDir.distance(dir)<.00001f,"local offset aim equals world aim without world-coordinate precision loss");
                var target=new Vector3f(forward).mul(128).add(sight);
                check(new Vector3f(dir).mul(point.distance(target)).add(point).distance(target)<.0001f,"no hand-specific lateral aim bias");
                var support=new Vector3f(-.08f,0,-.35f);
                for(float offset:new float[]{0,.08f,.10f,.13f}){
                    var free=GunPoseMath.worldPoint(hand,rotation,scale,new Vector3f(support).add(offset,offset,offset));
                    float distance=GunPoseMath.gripDistance(hand,rotation,scale,support,free);
                    check(java.lang.Math.abs(distance-offset)<.0002f,"server/controller-scale grip distance");
                    check(GunPoseMath.gripping(true,false,distance)==(offset<.09f),"entry matches F8 cube");
                    check(GunPoseMath.gripping(true,true,distance)==(offset<.12f),"held exit hysteresis");
                    check(!GunPoseMath.gripping(false,true,distance),"release always drops support");
                }
            }
        }
        for(String pistol:new String[]{"pistol","handgun","revolver"})check(!GunPoseMath.penalty(pistol,false,false),"one-handed category exempt");
        for(String longGun:new String[]{"rifle","sniper","shotgun","smg","mg","rpg"}){
            check(GunPoseMath.penalty(longGun,false,false),"unsupported long gun penalized");
            check(!GunPoseMath.penalty(longGun,false,true),"support restores normal handling");
            check(GunPoseMath.penalty(longGun,true,false),"dual wield cannot stabilize either gun");
        }
        check(GunPoseMath.spread(.1f,true)==2f&&GunPoseMath.spread(3,true)==12&&GunPoseMath.spread(.1f,false)==.1f,"scatter multiplier and floor");
        check(GunPoseMath.penalty("pistol",true,false)&&GunPoseMath.penalty("pistol",true,true),"dual pistols cannot bypass dual-wield penalty");
        System.out.println("PASS GunPoseRegression: "+checks+" checks; per-hand muzzle/aim, scale, grip/release, gun categories and server scatter");
    }
}
