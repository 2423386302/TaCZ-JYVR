import com.google.gson.GsonBuilder;
import com.tacz.guns.api.client.animation.*;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.resource.pojo.model.*;
import com.tacz.guns.client.resource.pojo.animation.bedrock.*;
import com.tacz.guns.client.resource.serialize.*;
import com.tacz.guns.compat.jyvr.*;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.*;
import java.nio.file.*;
import java.util.*;

/** Real shipped geometry and animation controllers, without a running game or headset. */
public class GunAnchorsRegression {
    static int checks;
    static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
    static Matrix4f rest(java.util.List<com.tacz.guns.client.model.bedrock.BedrockPart> path){
        Matrix4f m=new Matrix4f();if(path!=null)for(var p:path)m.mul(VRRig.restPartMatrix(p));return m;
    }
    public static void main(String[] args)throws Exception{
        var gson=new GsonBuilder().registerTypeAdapter(CubesItem.class,new CubesItem.Deserializer())
            .registerTypeAdapter(AnimationKeyframes.class,new AnimationKeyframesSerializer())
            .registerTypeAdapter(SoundEffectKeyframes.class,new SoundEffectKeyframesSerializer()).create();
        Path root=Path.of(args[0]);int guns=0,supports=0;
        try(var files=Files.list(root.resolve("geo_models/gun"))){
            for(var file:files.filter(p->p.toString().endsWith("_geo.json")).sorted().toList()){
                String id=file.getFileName().toString().replace("_geo.json","");
                var model=new BedrockGunModel(gson.fromJson(Files.readString(file),BedrockModelPOJO.class),BedrockVersion.NEW);
                var animation=gson.fromJson(Files.readString(root.resolve("animations/"+id+".animation.json")),BedrockAnimationFile.class);
                var controller=new AnimationController(Animations.createAnimationFromBedrock(animation),model);
                var base=VRSpatialMath.modelToHand(rest(model.getThirdPersonHandOriginPath()),new Vector3f(.6f),new Vector3f(),new Quaternionf());
                check(model.getMuzzleFlashPosPath()!=null,id+" muzzle anchor");
                Vector3f muzzle=new Matrix4f(base).mul(rest(model.getMuzzleFlashPosPath())).getTranslation(new Vector3f());
                check(GunPoseMath.validPoint(muzzle,3)&&muzzle.length()>.10,id+" physical muzzle position "+muzzle);
                // Simulate active animation on every support ancestor, then verify sampling restores it.
                var path=model.getVRPartPath("lefthand_pos");
                if(path!=null)for(var p:path){p.offsetX=.017f;p.offsetY=-.023f;p.additionalQuaternion.rotateX(.18f);}
                var support=AuthoredGunAnchors.support(model,controller,base);
                if(support!=null){supports++;check(GunPoseMath.validPoint(support,2),id+" finite support point "+support);}
                if(path!=null)for(var p:path){check(java.lang.Math.abs(p.offsetX-.017f)<1e-6&&java.lang.Math.abs(p.offsetY+.023f)<1e-6,id+" restores position");check(java.lang.Math.abs(p.additionalQuaternion.x-(float)java.lang.Math.sin(.09))<1e-6,id+" restores rotation");}
                if(Set.of("ai_awp","m700","m4a1","deagle","r870").contains(id))System.out.println(id+" muzzle="+muzzle+" support="+support);
                guns++;
            }
        }
        check(guns>=50&&supports>=50,"broad pack coverage");
        System.out.println("PASS GunAnchorsRegression: "+guns+" gun muzzles, "+supports+" authored support poses, "+checks+" checks; real models/controllers, no headset");
    }
}
