import com.tacz.guns.compat.jyvr.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.RegistryFriendlyByteBuf;
import io.netty.buffer.Unpooled;
import org.joml.*;
import java.util.Random;
import java.util.UUID;

/** Real packet codec and pose routing; no game or headset. */
public class VRMirrorRegression {
    static int checks;
    static void check(boolean b,String message){checks++;if(!b)throw new AssertionError(message);}
    public static void main(String[] args){
        check(VRHands.select(true,false)==InteractionHand.MAIN_HAND,"main-only roles");
        check(VRHands.select(false,true)==InteractionHand.OFF_HAND,"off-only mirrored roles");
        check(VRHands.select(true,true)==InteractionHand.MAIN_HAND,"dual keeps main controls");
        check(VRHands.select(false,false)==InteractionHand.MAIN_HAND,"empty restores normal roles");
        Random random=new Random(311);
        for(int i=0;i<1000;i++){
            Quaternionf rotation=new Quaternionf().rotationXYZ(random.nextFloat()*6,random.nextFloat()*6,random.nextFloat()*6);
            Vec3 origin=new Vec3(100,68,30);
            Vector3f local=new Vector3f(.1f,-.25f,-.2f);
            var holder=new VivecraftAccess.Hand(origin,new Vec3(0,0,-1),rotation);
            var helper=new VivecraftAccess.Hand(origin.add(new Vec3(rotation.transform(new Vector3f(local)))),new Vec3(0,0,-1),new Quaternionf());
            var head=new VivecraftAccess.Hand(new Vec3(100,69,30),new Vec3(0,0,-1),new Quaternionf());
            for(var hand:InteractionHand.values()){
                var physical=hand==InteractionHand.MAIN_HAND?new VivecraftAccess.Pose(head,holder,helper):new VivecraftAccess.Pose(head,helper,holder);
                var roles=VRHands.interactionPose(physical,hand);
                check(roles.head()==head&&roles.main()==holder&&roles.off()==helper,"only interaction roles swap");
                var relative=VRSpatialMath.relative(roles.off().position().subtract(roles.main().position()).toVector3f(),roles.main().rotation(),1);
                check(relative.distance(local)<.00001f,"identical magazine/rack coordinate system in both hands");
                check(physical.main()==(hand==InteractionHand.MAIN_HAND?holder:helper),"physical pose not mutated");
            }
        }
        UUID id=UUID.randomUUID();
        for(int hand=0;hand<2;hand++)for(int action=0;action<8;action++)for(int slot:new int[]{0,8}){
            var m=new VRActionMessage(slot,hand,id,action,1537);
            var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),net.minecraft.core.RegistryAccess.EMPTY);
            try{VRActionMessage.encode(m,b);var decoded=VRActionMessage.decode(b);check(decoded.valid()&&m.equals(decoded)&&b.readableBytes()==0,"each hand/action packet roundtrip");}finally{b.release();}
        }
        for(int hand:new int[]{-1,2,255})check(!new VRActionMessage(0,hand,id,0).valid(),"reject invalid hand");
        for(int slot:new int[]{-1,9,255})check(!new VRActionMessage(slot,0,id,0).valid(),"reject invalid slot");
        for(int action:new int[]{-1,8,255})check(!new VRActionMessage(0,0,id,action).valid(),"reject invalid action");
        System.out.println("PASS VRMirrorRegression: "+checks+" checks; both-hand reload/rack coordinates, role transitions, dual controls, action packet codec");
    }
}
