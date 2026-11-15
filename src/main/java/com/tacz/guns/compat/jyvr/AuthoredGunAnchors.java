package com.tacz.guns.compat.jyvr;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.api.client.animation.AnimationController;
import org.joml.*;
import java.util.*;
/** Read authored support-hand pose without mutating the running gun animation. */
public final class AuthoredGunAnchors {
    private record BoneState(BedrockPart p,float ox,float oy,float oz,float x,float y,float z,float sx,float sy,float sz,Quaternionf q){
        BoneState(BedrockPart p){this(p,p.offsetX,p.offsetY,p.offsetZ,p.xRot,p.yRot,p.zRot,p.xScale,p.yScale,p.zScale,new Quaternionf(p.additionalQuaternion));}
        void restore(){p.offsetX=ox;p.offsetY=oy;p.offsetZ=oz;p.xRot=x;p.yRot=y;p.zRot=z;p.xScale=sx;p.yScale=sy;p.zScale=sz;p.additionalQuaternion.set(q);}
    }
    /** Sample only the support path, restoring every bone afterwards. Do not run a second state machine. */
    public static Vector3f support(BedrockGunModel model,AnimationController controller,Matrix4f modelToHand){
        var path=model.getVRPartPath("lefthand_pos");
        if(path==null)return null;
        var clip=controller==null?null:controller.copyPrototype("static_idle");
        if(clip==null)return null;
        var saved=path.stream().map(BoneState::new).toList();
        Set<BedrockPart> stabilized=new HashSet<>();
        if(model.getThirdPersonHandOriginPath()!=null)stabilized.addAll(model.getThirdPersonHandOriginPath());
        if(model.getVRMagazinePath()!=null)stabilized.addAll(model.getVRMagazinePath());
        try{
            for(var p:path){
                p.offsetX=p.offsetY=p.offsetZ=0;p.xRot=p.getInitRotX();p.yRot=p.getInitRotY();p.zRot=p.getInitRotZ();
                p.xScale=p.yScale=p.zScale=1;p.additionalQuaternion.identity();
                var channels=clip.getChannels().get(p.name);
                if(channels!=null&&!stabilized.contains(p))for(var c:channels){
                    if(c.content.keyframeTimeS.length==0)continue;
                    var listener=model.supplyListeners(p.name,c.type);
                    if(listener!=null)listener.update(c.getResult(0).clone(),false);
                }
            }
            var pose=new com.mojang.blaze3d.vertex.PoseStack();
            for(var part:path)part.translateAndRotateAndScale(pose);
            // lefthand_pos is the vanilla ARM origin, not the palm. LeftHandRender flips Z by PI;
            // the normal player left palm is at (6,10,0) model pixels, i.e. (-6,-10,0) here.
            // This fixed skeleton offset is shared by packs; the authored hand pose supplies the grip.
            return new Matrix4f(modelToHand).mul(pose.last().pose()).transformPosition(new Vector3f(-6f/16,-10f/16,0));
        }finally{saved.forEach(BoneState::restore);}
    }
}
