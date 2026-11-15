import com.tacz.guns.compat.jyvr.SwapLatch;
public class SwapLatchRegression {
    static void check(boolean v,String s){if(!v)throw new AssertionError(s);}
    public static void main(String[] args){
        var latch=new SwapLatch();
        check(latch.press(true),"button down");check(!latch.press(true),"held button does not repeat");
        check(latch.swap(1000),"swap accepted");check(latch.blocked(),"new weapon cannot immediately fire");
        latch.update(false,1100);check(latch.blocked(),"wait for slot update");
        latch.update(true,1500);check(latch.blocked(),"held trigger remains blocked");
        latch.update(false,1501);check(!latch.blocked(),"released trigger unlocks");
        check(!latch.press(false)&&latch.press(true),"second press accepted");
        check(latch.swap(1600)&&!latch.swap(1601),"rapid duplicate prevented");
        latch.reset();check(!latch.blocked()&&latch.press(true),"new world reset");
        System.out.println("PASS SwapLatchRegression: single press, cooldown, trigger release and reset");
    }
}
