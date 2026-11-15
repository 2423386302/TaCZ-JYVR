import com.tacz.guns.compat.jyvr.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.vivecraft.api.client.*;
import org.vivecraft.api.client.event.VivecraftClientRegistrationEvent;

/** Production input proxies, with test-only API/input doubles. */
public class MirroredInputRegression {
    static int checks;
    static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        VRInput.install();var event=new VivecraftClientRegistrationEvent();VRClientAPI.instance().handler.accept(event);
        check(event.modules.length==2,"both interaction modules registered");
        HeldInteractModule magazine=null,support=null;
        for(var m:event.modules){if(m.getId().getPath().equals("jyvr_magazine"))magazine=(HeldInteractModule)m;else support=(HeldInteractModule)m;}
        check(support.getPriority()<magazine.getPriority(),"support priority preserved");
        var mc=Minecraft.getInstance();
        for(int hand=0;hand<2;hand++){
            mc.player=MirroredServerRegression.player(hand,"m4a1");
            InteractionHand gun=InteractionHand.values()[hand],free=VRHands.other(gun);
            check(magazine.isActive(mc.player,free,Vec3.ZERO)&&!magazine.isActive(mc.player,gun,Vec3.ZERO),"physical interactions follow free hand");
            check(magazine.onPress(mc.player,free)&&VRInput.gripping,"native helper grip begins");
            magazine.reset(mc.player,gun);check(VRInput.gripping,"other hand reset cannot cancel held interaction");
            check(magazine.onHoldTick(mc.player,free),"helper keeps interaction while held");
            magazine.onRelease(mc.player,free);check(!VRInput.gripping,"helper release clears interaction");
            check(support.isActive(mc.player,free,Vec3.ZERO)&&support.onPress(mc.player,free)&&VRGunGeometry.held==free,"support proxy follows free hand");
            support.onRelease(mc.player,free);check(VRGunGeometry.held==null,"support releases");
            mc.options.keyAttack.down=hand==1;mc.options.keyUse.down=hand==0;
            check(VRInput.grabDown(),"default helper trigger temporarily mirrors");
            mc.options.keyAttack.down=hand==0;mc.options.keyUse.down=hand==1;
            check(!VRInput.grabDown(),"gun trigger cannot manipulate own magazine");
            mc.options.keyAttack.down=mc.options.keyUse.down=false;
            VRClient.GRAB.down=true;check(VRInput.grabDown(),"explicit grab binding retained");VRClient.GRAB.down=false;
            if(hand==0)mc.player.off=MirroredServerRegression.gun("deagle",4);else mc.player.main=MirroredServerRegression.gun("deagle",4);
            check(VRHands.gunHand(mc.player)==InteractionHand.MAIN_HAND,"dual restores original main-hand layout");
            check(!magazine.isActive(mc.player,free,Vec3.ZERO)&&!support.isActive(mc.player,free,Vec3.ZERO),"dual has no free grip hand");
            mc.options.keyAttack.down=mc.options.keyUse.down=true;check(!VRInput.grabDown(),"dual fire inputs never become helper grip");
            mc.options.keyAttack.down=mc.options.keyUse.down=false;
            mc.player.main=mc.player.off=ItemStack.EMPTY;check(!VRInput.grabDown(),"empty hands restore normal controls");
        }
        System.out.println("PASS MirroredInputRegression: "+checks+" checks; actual VRInput proxies, both native helper hands, trigger routing, dual/empty transitions (API doubles)");
    }
}
