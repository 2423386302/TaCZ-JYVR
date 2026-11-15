import com.tacz.guns.compat.jyvr.VRGunPoseMessage;
import net.minecraft.network.RegistryFriendlyByteBuf;
import io.netty.buffer.Unpooled;
import org.joml.Vector3f;
import java.util.UUID;
public class GunPosePacketRegression {
    static int checks;
    static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
    static VRGunPoseMessage frame(int hand,Vector3f muzzle,Vector3f direction,float scale){
        return new VRGunPoseMessage(hand,UUID.randomUUID(),muzzle,new Vector3f(0,.1f,.2f),direction,new Vector3f(0,0,-.3f),scale,true,true);
    }
    public static void main(String[] args){
        for(int hand=0;hand<2;hand++){
            var message=frame(hand,new Vector3f(.01f,.12f,-1.5f),new Vector3f(0,0,-1),1);
            check(message.valid(),"normal model frame valid");
            var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),net.minecraft.core.RegistryAccess.EMPTY);
            try{VRGunPoseMessage.encode(message,b);var copy=VRGunPoseMessage.decode(b);check(copy.equals(message)&&b.readableBytes()==0,"exact packet roundtrip");}finally{b.release();}
        }
        check(!frame(2,new Vector3f(),new Vector3f(0,0,-1),1).valid(),"invalid hand");
        check(!frame(0,new Vector3f(4,0,0),new Vector3f(0,0,-1),1).valid(),"unbounded muzzle rejected");
        for(float value:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY}){
            check(!frame(0,new Vector3f(value,0,0),new Vector3f(0,0,-1),1).valid(),"non-finite muzzle rejected");
            check(!frame(0,new Vector3f(),new Vector3f(0,0,-1),value).valid(),"non-finite scale rejected");
        }
        check(!frame(0,new Vector3f(),new Vector3f(),1).valid(),"zero direction rejected");
        check(!frame(0,new Vector3f(),new Vector3f(0,0,-2),1).valid(),"non-unit direction rejected");
        check(!frame(0,new Vector3f(),new Vector3f(0,0,-1),11).valid(),"unbounded scale rejected");
        System.out.println("PASS GunPosePacketRegression: "+checks+" checks; real network codec and malformed frame validation");
    }
}
