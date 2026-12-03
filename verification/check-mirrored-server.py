"""Run the production VRServer action handler against small world/inventory doubles.

Exercises mirrored ammo transfers and rejection paths, not Forge/Mixin loading or VR hardware.
The real FriendlyByteBuf and NBT classes come from the Gradle runtime classpath.
"""
from pathlib import Path
import subprocess, os

repo=Path(__file__).resolve().parent.parent
out=repo/'build/verification/mirror-server'
out.mkdir(parents=True,exist_ok=True)
cp=(repo/'build/verification-classpath.txt').read_text()
stubs={
'com.tacz.guns.GunMod':'public class GunMod {public static final String MOD_ID="tacz";}',
'com.tacz.guns.api.event.common.GunReloadEvent':'''import net.minecraft.world.entity.*;import net.minecraft.world.item.*;
public class GunReloadEvent {public LivingEntity getEntity(){return null;}public ItemStack getGunItemStack(){return ItemStack.EMPTY;}
 public net.minecraftforge.fml.LogicalSide getLogicalSide(){return net.minecraftforge.fml.LogicalSide.SERVER;}public void setCanceled(boolean b){} }''',
'net.minecraft.world.entity.LivingEntity':'public class LivingEntity {}',
'net.minecraft.world.entity.player.Player':'''import net.minecraft.world.item.*;import net.minecraft.world.*;
public class Player extends net.minecraft.world.entity.LivingEntity {
 public ItemStack main=ItemStack.EMPTY,off=ItemStack.EMPTY;
 public ItemStack getMainHandItem(){return main;} public ItemStack getOffhandItem(){return off;}
 public ItemStack getItemInHand(InteractionHand h){return h==InteractionHand.MAIN_HAND?main:off;}
}''',
'net.minecraft.world.item.ItemStack':'''import net.minecraft.nbt.*;
public class ItemStack {public static final ItemStack EMPTY=new ItemStack(null);private final Object item;private CompoundTag tag;private int count=1;
 public ItemStack(Object item){this.item=item;} public Object getItem(){return item;} public boolean isEmpty(){return item==null||count<=0;}
 public boolean is(Object item){return this.item==item;} public boolean hasTag(){return tag!=null;}
 public CompoundTag getTag(){return tag;} public CompoundTag getOrCreateTag(){if(tag==null)tag=new CompoundTag();return tag;}
 public int getCount(){return count;} public void shrink(int n){count-=n;} public void setCount(int n){count=n;}
 public CompoundTag save(CompoundTag dest){if(tag!=null)dest.merge(tag);return dest;}
 public ItemStack copy(){var c=new ItemStack(item);c.count=count;c.tag=tag==null?null:tag.copy();return c;}
}''',
'net.minecraft.server.level.ServerPlayer':'''import java.util.*;import net.minecraft.world.item.*;import net.minecraft.nbt.*;import net.minecraft.network.chat.*;
public class ServerPlayer extends net.minecraft.world.entity.player.Player implements com.tacz.guns.api.entity.IGunOperator {
 public boolean alive=true,spectator=false,mainBusy=false,offBusy=false;public int tickCount=20;
 public boolean creative;
 public final Menu inventoryMenu=new Menu();public Menu containerMenu=inventoryMenu;public final Inventory inventory=new Inventory();
 public final World world=new World();public final CompoundTag persistent=new CompoundTag();public ItemStack held=ItemStack.EMPTY;
 public com.tacz.guns.compat.jyvr.VivecraftAccess.Pose pose;public java.util.List<Object> messages=new ArrayList<>();
 public Inventory getInventory(){return inventory;} public CompoundTag getPersistentData(){return persistent;}
 public boolean isAlive(){return alive;}public boolean isSpectator(){return spectator;}public World level(){return world;}public World serverLevel(){return world;}
 public double getX(){return 0;}public double getEyeY(){return 1.7;}public double getZ(){return 0;}
 public void displayClientMessage(Component c,boolean bar){}
 public long getSynDrawCoolDown(){return mainBusy?100:0;}
 public boolean needCheckAmmo(){return !creative;}
 public static class Inventory {public int selected;public List<ItemStack> items=new ArrayList<>();public void setChanged(){}}
 public static class Menu {public void broadcastChanges(){}}
 public static class World {public long time=100;public long getGameTime(){return time;} public void playSound(Object... args){}}
}''',
'com.tacz.guns.api.entity.IGunOperator':'''import net.minecraft.world.entity.*;
public interface IGunOperator {static IGunOperator fromLivingEntity(LivingEntity p){return (IGunOperator)p;}
 boolean needCheckAmmo();
 default long getSynShootCoolDown(){return 0;}default long getSynDrawCoolDown(){return 0;}default boolean getSynIsBolting(){return false;}
 default State getSynReloadState(){return new State();}class State {public State getStateType(){return this;}public boolean isReloading(){return false;}}
}''',
'com.tacz.guns.api.item.IGun':'''import net.minecraft.world.item.*;import net.minecraft.resources.*;
public interface IGun {ResourceLocation getGunId(ItemStack s);default boolean useInventoryAmmo(ItemStack s){return false;}default boolean useDummyAmmo(ItemStack s){return false;}
 default int getCurrentAmmoCount(ItemStack s){return s.getOrCreateTag().getInt("Ammo");}default void setCurrentAmmoCount(ItemStack s,int n){s.getOrCreateTag().putInt("Ammo",n);}
 default boolean hasBulletInBarrel(ItemStack s){return s.getOrCreateTag().getBoolean("Loaded");}default void setBulletInBarrel(ItemStack s,boolean b){s.getOrCreateTag().putBoolean("Loaded",b);}
}''',
'com.tacz.guns.api.item.IAmmo':'''import net.minecraft.world.item.*;public interface IAmmo {default boolean isAmmoOfGun(ItemStack gun,ItemStack ammo){return true;}}''',
'com.tacz.guns.api.TimelessAPI':'''import java.util.*;import net.minecraft.resources.*;import com.tacz.guns.resource.pojo.data.gun.*;
public class TimelessAPI {
 public static Optional<Index> getCommonGunIndex(ResourceLocation id){return Optional.of(new Index(id));}
 public record Index(ResourceLocation id){public Data getGunData(){return new Data(id);}}
 public record Data(ResourceLocation id){public Reload getReloadData(){return new Reload(id);}public Bolt getBolt(){return id.getPath().equals("m700")?Bolt.MANUAL_ACTION:Bolt.CLOSED_BOLT;}public ResourceLocation getAmmoId(){return new ResourceLocation("tacz","test_ammo");}}
 public record Reload(ResourceLocation id){public FeedType getType(){return id.getPath().equals("m870")?FeedType.MANUAL:FeedType.MAGAZINE;}public boolean isInfinite(){return false;}}
}''',
'com.tacz.guns.init.ModItems':'public class ModItems {public static final Holder VR_MAGAZINE=new Holder();public static class Holder {private final Object value=new Object();public Object get(){return value;}}}',
'com.tacz.guns.init.ModSounds':'public class ModSounds {public static final com.tacz.guns.init.ModItems.Holder INSERT_ROUND=new com.tacz.guns.init.ModItems.Holder(),INSERT_SHELL=INSERT_ROUND;}',
'com.tacz.guns.util.AttachmentDataUtils':'public class AttachmentDataUtils {public static int getAmmoCountWithAttachment(net.minecraft.world.item.ItemStack s,com.tacz.guns.api.TimelessAPI.Data d){return 30;}}',
'com.tacz.guns.network.NetworkHandler':'public class NetworkHandler {public static void sendToClientPlayer(Object m,net.minecraft.server.level.ServerPlayer p){p.messages.add(m);}}',
'com.tacz.guns.compat.jyvr.VivecraftAccess':'''import net.minecraft.world.phys.*;import org.joml.*;import net.minecraft.world.entity.player.*;import net.minecraft.server.level.*;
public class VivecraftAccess {public record Hand(Vec3 position,Vec3 direction,Quaternionf rotation){}public record Pose(Hand head,Hand main,Hand off){}public static Pose serverPose(Player p){return ((ServerPlayer)p).pose;}}''',
'com.tacz.guns.compat.jyvr.VRDualWield':'public class VRDualWield {public static boolean actionBusy(net.minecraft.server.level.ServerPlayer p,net.minecraft.world.item.ItemStack g,boolean s){return p.offBusy;}public static void fired(net.minecraft.server.level.ServerPlayer p,net.minecraft.world.item.ItemStack g){}}',
'com.tacz.guns.compat.jyvr.VRHeldMagazine':'''import net.minecraft.server.level.*;import net.minecraft.world.item.*;
public class VRHeldMagazine {static final String CREATIVE_SUPPLY="CreativeSupply";public static ItemStack get(ServerPlayer p){return p.held;}public static void set(ServerPlayer p,ItemStack s){p.held=s;}
 public static void migrate(ServerPlayer p){}public static void sync(ServerPlayer p){}public static boolean store(ServerPlayer p){int n=p.held.getOrCreateTag().getInt("Rounds");p.persistent.putInt("Refunded",p.persistent.getInt("Refunded")+n);p.held=ItemStack.EMPTY;return true;}}
''',
'com.tacz.guns.compat.jyvr.VRActionResultMessage':'public record VRActionResultMessage(java.util.UUID gun,int sequence,int result,int ammo,boolean loaded){}',
'com.tacz.guns.compat.jyvr.VRCasingMessage':'public record VRCasingMessage(net.minecraft.world.item.ItemStack gun,int count){}',
'net.minecraftforge.event.TickEvent':'''public class TickEvent {public enum Phase{START,END}public static class PlayerTickEvent {public Phase phase=Phase.END;public net.minecraft.world.entity.player.Player player;public PlayerTickEvent(net.minecraft.world.entity.player.Player p){player=p;}}}''',
'net.minecraftforge.event.entity.player.PlayerInteractEvent':'''public class PlayerInteractEvent {public static class LeftClickBlock {public boolean canceled;private final net.minecraft.world.entity.player.Player p;public LeftClickBlock(net.minecraft.world.entity.player.Player p){this.p=p;}public net.minecraft.world.entity.player.Player getEntity(){return p;}public void setCanceled(boolean b){canceled=b;}}}''',
'net.minecraftforge.event.level.BlockEvent':'''public class BlockEvent {public static class BreakEvent {public boolean canceled;private final net.minecraft.world.entity.player.Player p;public BreakEvent(net.minecraft.world.entity.player.Player p){this.p=p;}public net.minecraft.world.entity.player.Player getPlayer(){return p;}public void setCanceled(boolean b){canceled=b;}}}''',
}
sources=[]
for name,code in stubs.items():
    p=out/(name.replace('.','/')+'.java');p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text('package '+name.rsplit('.',1)[0]+';\n'+code,encoding='utf-8');sources.append(str(p))
for name in ['VRServer','VRHands','VRActionMessage','VRWeapon','WeaponMechanics','MagazineMath']:
    sources.append(str(repo/f'src/main/java/com/tacz/guns/compat/jyvr/{name}.java'))
for name in ['Bolt','FeedType']:
    sources.append(str(repo/f'src/main/java/com/tacz/guns/resource/pojo/data/gun/{name}.java'))
sources.append(str(repo/'verification/MirroredServerRegression.java'))
subprocess.run(['javac','-proc:none','-encoding','UTF-8','-cp',cp,'-d',str(out),*sources],check=True)
subprocess.run(['java','-ea','-cp',str(out)+os.pathsep+cp,'MirroredServerRegression'],check=True)

# Exercise the production Vivecraft dynamic proxies against the documented interface signatures.
client_stubs={
'net.minecraftforge.fml.ModList':'public class ModList {public static ModList get(){return new ModList();}public boolean isLoaded(String id){return true;}}',
'net.minecraft.client.KeyMapping':'public class KeyMapping {public boolean down;public boolean isDown(){return down;}}',
'net.minecraft.client.Minecraft':'''public class Minecraft {private static final Minecraft INSTANCE=new Minecraft();public static Minecraft getInstance(){return INSTANCE;}
 public Object screen;public net.minecraft.server.level.ServerPlayer player;public final Options options=new Options();
 public static class Options {public final KeyMapping keyAttack=new KeyMapping(),keyUse=new KeyMapping();}}''',
'com.tacz.guns.compat.jyvr.VRClient':'''import net.minecraft.client.*;import net.minecraft.world.*;
public class VRClient {public static final KeyMapping GRAB=new KeyMapping();public static InteractionHand freeHand(){return VRHands.other(VRHands.gunHand(Minecraft.getInstance().player));}
 public static boolean canInteract(boolean spatial){var p=Minecraft.getInstance().player;return VRHands.armed(p)&&VRHands.free(p).isEmpty();}}''',
'com.tacz.guns.compat.jyvr.VRGunGeometry':'''import net.minecraft.world.*;import net.minecraft.client.*;
public class VRGunGeometry {public static InteractionHand held;public static boolean canGrip(InteractionHand h){return h==VRClient.freeHand()&&VRHands.free(Minecraft.getInstance().player).isEmpty();}
 public static boolean nativeGrip(InteractionHand h,boolean down){if(!down){if(held==h)held=null;return false;}if(!canGrip(h))return false;held=h;return true;}}''',
'org.vivecraft.api.client.InteractModule':'''import net.minecraft.client.*;import net.minecraft.world.*;import net.minecraft.world.phys.*;import net.minecraft.resources.*;
public interface InteractModule {ResourceLocation getId();int getPriority();boolean isActive(Object p,InteractionHand hand,Vec3 pos);boolean onPress(Object p,InteractionHand hand);void reset(Object p,InteractionHand hand);boolean swingsArm();}''',
'org.vivecraft.api.client.HeldInteractModule':'''import net.minecraft.world.*;public interface HeldInteractModule extends InteractModule {boolean onHoldTick(Object p,InteractionHand hand);void onRelease(Object p,InteractionHand hand);}''',
'org.vivecraft.api.client.event.VivecraftClientRegistrationEvent':'''public class VivecraftClientRegistrationEvent {public org.vivecraft.api.client.InteractModule[] modules;public void registerInteractModules(org.vivecraft.api.client.InteractModule... m){modules=m;}}''',
'org.vivecraft.api.client.VRClientAPI':'''import java.util.function.*;public class VRClientAPI {private static final VRClientAPI INSTANCE=new VRClientAPI();public static VRClientAPI instance(){return INSTANCE;}
 public Consumer<Object> handler;public void addClientRegistrationHandler(Consumer<Object> h){handler=h;}}''',
'com.tacz.guns.compat.jyvr.VivecraftAccess':stubs['com.tacz.guns.compat.jyvr.VivecraftAccess'].rsplit('}',1)[0]+'''
 public static Object call(String owner,String method,Object target,Class<?>[] types,Object... args)throws ReflectiveOperationException{return Class.forName(owner).getMethod(method,types).invoke(target,args);}
 public static Object call(String owner,String method,Object target)throws ReflectiveOperationException{return call(owner,method,target,new Class<?>[0]);}
 public static void warn(Throwable e){throw new AssertionError(e);}
}''',
}
client_sources=[]
for name,code in client_stubs.items():
    p=out/(name.replace('.','/')+'.java');p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text('package '+name.rsplit('.',1)[0]+';\n'+code,encoding='utf-8');client_sources.append(str(p))
client_sources += [str(repo/'src/main/java/com/tacz/guns/compat/jyvr/VRInput.java'),str(repo/'verification/MirroredInputRegression.java')]
runtime=str(out)+os.pathsep+cp
subprocess.run(['javac','-proc:none','-encoding','UTF-8','-cp',runtime,'-d',str(out),*client_sources],check=True)
subprocess.run(['java','-ea','-cp',runtime,'MirroredInputRegression'],check=True)
