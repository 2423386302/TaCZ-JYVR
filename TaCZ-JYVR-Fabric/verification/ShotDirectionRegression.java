import com.tacz.guns.compat.jyvr.ShotDirection;
import java.util.Random;
public class ShotDirectionRegression {
    static int count;
    static void close(double a,double b){count++;if(Math.abs(a-b)>1e-6)throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        var main=ShotDirection.angles(0,0,1);
        var off=ShotDirection.angles(1,0,0);
        var mainRay=ShotDirection.direction(main.pitch(),main.yaw(),0);
        var offRay=ShotDirection.direction(off.pitch(),off.yaw(),0);
        close(mainRay.z(),1);close(mainRay.x(),0);close(offRay.x(),1);close(offRay.z(),0);
        // Each sampled hand survives pitch/yaw conversion, including reverse hands, up/down and opposite aim.
        Random random=new Random(21);
        for(int i=0;i<2000;i++){
            double x=random.nextDouble()*2-1,y=random.nextDouble()*2-1,z=random.nextDouble()*2-1;
            var a=ShotDirection.angles(x,y,z);var d=ShotDirection.direction(a.pitch(),a.yaw(),0);
            double length=Math.sqrt(x*x+y*y+z*z);
            close(d.x(),x/length);close(d.y(),y/length);close(d.z(),z/length);
        }
        var up=ShotDirection.angles(0,1,0);var down=ShotDirection.angles(0,-1,0);
        close(ShotDirection.direction(up.pitch(),up.yaw(),0).y(),1);
        close(ShotDirection.direction(down.pitch(),down.yaw(),0).y(),-1);
        System.out.println("PASS ShotDirectionRegression: "+count+" assertions; independent, opposite and vertical controller aim");
    }
}
