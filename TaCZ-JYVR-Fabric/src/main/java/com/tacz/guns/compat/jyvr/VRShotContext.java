package com.tacz.guns.compat.jyvr;
import com.tacz.guns.entity.shooter.ShooterDataHolder;
import net.minecraft.world.entity.LivingEntity;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
/** Scoped operator state, including deferred burst callbacks. Never swaps inventory slots. */
public final class VRShotContext {
    private record Context(LivingEntity player,ShooterDataHolder data) {}
    private static final ThreadLocal<Context> CURRENT=new ThreadLocal<>();
    public static boolean isScoped(LivingEntity player,ShooterDataHolder data){
        var c=CURRENT.get();return c!=null&&c.player()==player&&c.data()==data;
    }
    public static ShooterDataHolder data(LivingEntity player,ShooterDataHolder fallback){
        var c=CURRENT.get();return c!=null&&c.player()==player?c.data():fallback;
    }
    public static <T> T with(LivingEntity player,ShooterDataHolder data,Supplier<T> action){
        var previous=CURRENT.get();CURRENT.set(new Context(player,data));
        try{return action.get();}finally{if(previous==null)CURRENT.remove();else CURRENT.set(previous);}
    }
    public static BooleanSupplier capture(BooleanSupplier task){
        var c=CURRENT.get();return c==null?task:()->with(c.player(),c.data(),task::getAsBoolean);
    }
}
