import com.tacz.guns.compat.jyvr.*;
import com.tacz.guns.api.item.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import java.util.UUID;

/** Executes the unchanged production handler; environment doubles are built by check-mirrored-server.py. */
public class MirroredServerRegression {
    static int checks;
    static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    record Gun(String id) implements IGun {public ResourceLocation getGunId(ItemStack s){return new ResourceLocation("tacz",id);}}
    static class Ammo implements IAmmo {}
    static ItemStack gun(String type,int count){var s=new ItemStack(new Gun(type));s.getOrCreateTag().putUUID(VRServer.ID,UUID.randomUUID());((IGun)s.getItem()).setCurrentAmmoCount(s,count);return s;}
    static ServerPlayer player(int hand,String type){var p=new ServerPlayer();if(hand==0)p.main=gun(type,8);else p.off=gun(type,8);pose(p,hand,false);return p;}
    static void pose(ServerPlayer p,int hand,boolean belt){
        var head=new VivecraftAccess.Hand(new Vec3(0,1.7,0),new Vec3(0,0,-1),new Quaternionf());
        var holding=new VivecraftAccess.Hand(new Vec3(.2,1.4,-.4),new Vec3(0,0,-1),new Quaternionf());
        var helper=new VivecraftAccess.Hand(belt?new Vec3(-.2,.85,0):new Vec3(.1,1.4,-.7),new Vec3(0,0,-1),new Quaternionf());
        p.pose=new VivecraftAccess.Pose(head,hand==0?holding:helper,hand==0?helper:holding);
    }
    static int ammo(ItemStack s){return ((IGun)s.getItem()).getCurrentAmmoCount(s);}
    static void action(ServerPlayer p,int hand,int a){
        p.world.time+=10;var gun=p.getItemInHand(InteractionHand.values()[hand]);
        VRServer.handle(p,new VRActionMessage(p.inventory.selected,hand,gun.getTag().getUUID(VRServer.ID),a,71));
    }
    static void rejection(ServerPlayer p,VRActionMessage m,String why){
        int before=ammo(VRHands.gun(p));p.world.time+=10;VRServer.handle(p,m);
        check(ammo(VRHands.gun(p))==before&&!VRServer.detached(VRHands.gun(p))&&p.held.isEmpty(),why);
    }
    public static void main(String[] args){
        for(int hand=0;hand<2;hand++){
            var p=player(hand,"m4a1");var gun=VRHands.gun(p);var id=gun.getTag().getUUID(VRServer.ID);
            rejection(p,new VRActionMessage(0,1-hand,id,VRActionMessage.DETACH),"wrong hand cannot remove rounds");
            rejection(p,new VRActionMessage(1,hand,id,VRActionMessage.DETACH),"stale selected slot rejected");
            rejection(p,new VRActionMessage(0,hand,UUID.randomUUID(),VRActionMessage.DETACH),"stale gun UUID rejected");
            p.mainBusy=hand==0;p.offBusy=hand==1;
            rejection(p,new VRActionMessage(0,hand,id,VRActionMessage.DETACH),"correct hand cooldown blocks reload");
            p.mainBusy=hand==1;p.offBusy=hand==0; // the other gun's cooldown must not block this hand
            action(p,hand,VRActionMessage.DETACH);
            check(VRServer.detached(gun)&&ammo(gun)==0&&p.held.getTag().getInt("Rounds")==8,"detach transfers exactly eight rounds");
            VRServer.tick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(p));
            check(!p.held.isEmpty(),"server maintenance retains magazine for either active gun hand");
            action(p,hand,VRActionMessage.INSERT);
            check(!VRServer.detached(gun)&&ammo(gun)==8&&p.held.isEmpty(),"insert restores ammo in same hand");
            action(p,hand,VRActionMessage.INSERT);
            check(ammo(gun)==8,"duplicate insert cannot duplicate ammo");
            p.mainBusy=p.offBusy=false;
            action(p,hand,VRActionMessage.RACK);
            check(ammo(gun)==7&&((IGun)gun.getItem()).hasBulletInBarrel(gun),"rack chambers one round");
            var ack=(VRActionResultMessage)p.messages.get(p.messages.size()-1);
            check(ack.gun().equals(id)&&ack.ammo()==7&&ack.loaded()&&ack.result()==1,"ack carries the operated gun state");
            action(p,hand,VRActionMessage.DETACH);pose(p,hand,true);action(p,hand,VRActionMessage.STORE);
            check(p.held.isEmpty()&&p.persistent.getInt("Refunded")==7,"belt store uses helper hand and preserves remaining ammo");
            var reserve=new ItemStack(new Ammo());reserve.setCount(40);p.inventory.items.add(reserve);
            action(p,hand,VRActionMessage.TAKE);
            check(reserve.getCount()==10&&p.held.getTag().getInt("Rounds")==30,"belt take uses correct helper hand");
            pose(p,hand,false);action(p,hand,VRActionMessage.INSERT);
            check(ammo(gun)==30&&p.held.isEmpty(),"fresh magazine inserts in either gun hand");
            var click=new net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock(p);VRServer.mining(click);
            var breaking=new net.minecraftforge.event.level.BlockEvent.BreakEvent(p);VRServer.breaking(breaking);
            check(click.canceled&&breaking.canceled,"armed player cannot mine with either hand");
            if(hand==0)p.off=gun("deagle",4);else p.main=gun("deagle",4);
            var before=ammo(gun);action(p,hand,VRActionMessage.DETACH);
            check(ammo(gun)==before&&p.held.isEmpty(),"occupied helper blocks physical reload");
            p.main=p.off=ItemStack.EMPTY;
            var emptyClick=new net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock(p);VRServer.mining(emptyClick);
            check(!emptyClick.canceled,"empty hands can mine again");

            p=player(hand,"m700");gun=VRHands.gun(p);gun.getOrCreateTag().putInt(VRServer.SPENT,1);
            action(p,hand,VRActionMessage.RACK_OPEN);
            check(gun.getTag().getBoolean(VRServer.RACK_OPEN)&&gun.getTag().getInt(VRServer.SPENT)==0,"bolt opening immediately ejects spent casing");
            check(p.messages.stream().filter(m->m instanceof VRCasingMessage).count()==1,"one physical casing");
            action(p,hand,VRActionMessage.RACK_OPEN);action(p,hand,VRActionMessage.RACK);
            check(p.messages.stream().filter(m->m instanceof VRCasingMessage).count()==1,"open/close retries cannot duplicate casing");
            check(ammo(gun)==7&&((IGun)gun.getItem()).hasBulletInBarrel(gun)&&!gun.getTag().getBoolean(VRServer.RACK_OPEN),"bolt closes and chambers in either hand");

            p=player(hand,"m870");gun=VRHands.gun(p);((IGun)gun.getItem()).setCurrentAmmoCount(gun,0);
            reserve=new ItemStack(new Ammo());reserve.setCount(3);p.inventory.items.add(reserve);pose(p,hand,true);
            action(p,hand,VRActionMessage.TAKE);
            check(p.held.getTag().getBoolean("LooseRound")&&reserve.getCount()==2,"tube-fed gun takes a single shell");
            pose(p,hand,false);action(p,hand,VRActionMessage.LOAD);
            check(ammo(gun)==1&&p.held.isEmpty(),"loose round feeds either hand's tube");

            p=player(hand,"m4a1");gun=VRHands.gun(p);
            ((IGun)gun.getItem()).setCurrentAmmoCount(gun,0);
            action(p,hand,VRActionMessage.DETACH);
            pose(p,hand,true);action(p,hand,VRActionMessage.STORE);
            action(p,hand,VRActionMessage.TAKE);
            check(p.held.isEmpty(),"survival still requires reserve ammo");
            p.creative=true;
            action(p,hand,VRActionMessage.TAKE);
            check(!p.held.isEmpty()&&p.held.getTag().getInt("Rounds")==30&&p.inventory.items.isEmpty(),
                "creative takes a full magazine with empty reserves");
            pose(p,hand,false);action(p,hand,VRActionMessage.INSERT);
            check(ammo(gun)==30&&p.held.isEmpty(),"creative magazine inserts normally");

            p=player(hand,"m870");gun=VRHands.gun(p);p.creative=true;
            ((IGun)gun.getItem()).setCurrentAmmoCount(gun,0);
            reserve=new ItemStack(new Ammo());reserve.setCount(3);p.inventory.items.add(reserve);pose(p,hand,true);
            action(p,hand,VRActionMessage.TAKE);
            check(!p.held.isEmpty()&&p.held.getTag().getBoolean("LooseRound")&&p.held.getTag().getInt("Rounds")==1&&reserve.getCount()==3,
                "creative takes one loose round without consuming reserves");
            pose(p,hand,false);action(p,hand,VRActionMessage.LOAD);
            check(ammo(gun)==1&&p.held.isEmpty(),"creative loose round loads normally");
        }
        System.out.println("PASS MirroredServerRegression: "+checks+" checks; production VRServer, both-hand ammo cycles, rack/ejection, helper occupancy, stale packets, cooldown routing and mining guards (world doubles)");
    }
}
