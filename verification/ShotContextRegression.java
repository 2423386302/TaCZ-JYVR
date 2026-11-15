import com.tacz.guns.compat.jyvr.VRShotContext;
import com.tacz.guns.entity.shooter.ShooterDataHolder;
import net.minecraft.world.entity.LivingEntity;
import java.util.function.BooleanSupplier;
/** Compile against minimal test doubles; verifies scope lifetimes, not Forge loading. */
public class ShotContextRegression {
    static void check(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        var player=new LivingEntity();var other=new LivingEntity();
        var main=new ShooterDataHolder();var off=new ShooterDataHolder();
        BooleanSupplier burst=VRShotContext.with(player,off,()->{
            check(VRShotContext.data(player,main)==off);check(VRShotContext.data(other,main)==main);
            try{VRShotContext.with(player,main,()->{throw new IllegalStateException();});}catch(IllegalStateException expected){}
            check(VRShotContext.data(player,main)==off);
            return VRShotContext.capture(()->VRShotContext.data(player,main)==off);
        });
        check(VRShotContext.data(player,main)==main);check(burst.getAsBoolean());check(VRShotContext.data(player,main)==main);
        try{VRShotContext.with(player,off,()->{throw new IllegalStateException();});}catch(IllegalStateException expected){}
        check(VRShotContext.data(player,main)==main);
        System.out.println("PASS ShotContextRegression: separate players, nested scopes, exceptions and deferred burst isolation");
    }
}
