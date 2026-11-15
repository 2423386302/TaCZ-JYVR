"""Execute the actual EntityBulletRenderer with recording assets and a JOML pose stack.

The minimal Minecraft doubles only supply inputs/capture draw transforms. This
checks rendering math, not Fabric classloading or headset stereo presentation.
"""
from pathlib import Path
import os, subprocess, sys

repo=Path(__file__).resolve().parent.parent
out=repo/'build/verification/bullet'
out.mkdir(parents=True,exist_ok=True)
cache=Path(os.environ.get('GRADLE_USER_HOME',str(Path.home()/'.gradle')))
joml=next((cache/'caches/modules-2/files-2.1/org.joml/joml/1.10.5').glob('**/*.jar'))
assert joml.exists(), 'Run Gradle build first'
stubs={
'com.mojang.blaze3d.vertex.PoseStack': '''import java.util.*; import org.joml.*;
public class PoseStack { final Deque<Matrix4f> stack=new ArrayDeque<>(); public PoseStack(){stack.push(new Matrix4f());}
 public record Pose(Matrix4f pose){} public Pose last(){return new Pose(stack.peek());}
 public void pushPose(){stack.push(new Matrix4f(stack.peek()));} public void popPose(){stack.pop();}
 public void translate(double x,double y,double z){stack.peek().translate((float)x,(float)y,(float)z);}
 public void scale(float x,float y,float z){stack.peek().scale(x,y,z);}
 public void mulPose(Quaternionf q){stack.peek().rotate(q);} }''',
'com.mojang.math.Axis': '''public enum Axis {XP,YP,XN,YN; public org.joml.Quaternionf rotationDegrees(float angle){float a=(float)Math.toRadians(angle);return new org.joml.Quaternionf().rotationAxis(a,(this==XP?1:this==XN?-1:0),(this==YP?1:this==YN?-1:0),0);} }''',
'com.tacz.guns.api.TimelessAPI': '''import java.util.*; import net.minecraft.resources.*; import com.tacz.guns.client.resource.*; import com.tacz.guns.client.model.*;
 public class TimelessAPI { public static boolean withModel=true; public static Optional<GunDisplayInstance> getGunDisplay(ResourceLocation d,ResourceLocation g){return Optional.of(new GunDisplayInstance());} public static Optional<AmmoIndex> getClientAmmoIndex(ResourceLocation r){return Optional.of(new AmmoIndex());}
 public static class AmmoIndex { public BedrockAmmoModel getAmmoEntityModel(){return withModel?new BedrockAmmoModel():null;} public ResourceLocation getAmmoEntityTextureLocation(){return new ResourceLocation();} public float[] getTracerColor(){return new float[]{1,1,1};} } }''',
'com.tacz.guns.client.model.bedrock.BedrockModel': '''import java.util.*;import org.joml.*;import com.mojang.blaze3d.vertex.*;import net.minecraft.world.item.*;import net.minecraft.client.renderer.*;
public class BedrockModel {public static final List<Matrix4f> ammo=new ArrayList<>(),tracers=new ArrayList<>();
 public void render(PoseStack p,ItemDisplayContext c,RenderType t,int light,int overlay,float... color){(this instanceof com.tacz.guns.client.model.BedrockAmmoModel?ammo:tracers).add(new Matrix4f(p.last().pose()));} }''',
'com.tacz.guns.client.model.BedrockAmmoModel':'public class BedrockAmmoModel extends com.tacz.guns.client.model.bedrock.BedrockModel {}',
'com.tacz.guns.client.renderer.item.GunItemRendererWrapper':'public class GunItemRendererWrapper {public static org.joml.Vector3f muzzleRenderOffset=new org.joml.Vector3f(1,2,3);}',
'com.tacz.guns.client.resource.GunDisplayInstance':'public class GunDisplayInstance {public float[] getTracerColor(){return new float[]{1,1,1};}}',
'com.tacz.guns.client.resource.InternalAssetLoader':'''import java.util.*;import net.minecraft.resources.*;import com.tacz.guns.client.model.bedrock.*;
public class InternalAssetLoader {public static final ResourceLocation DEFAULT_BULLET_MODEL=new ResourceLocation(),DEFAULT_BULLET_TEXTURE=new ResourceLocation();public static Optional<BedrockModel> getBedrockModel(ResourceLocation r){return Optional.of(new BedrockModel());}}''',
'com.tacz.guns.config.client.RenderConfig':'''public class RenderConfig {public static final Value FIRST_PERSON_BULLET_TRACER_ENABLE=new Value();public static class Value {public boolean get(){return true;}}}''',
'com.tacz.guns.compat.jyvr.VRClient':'public class VRClient {public static boolean vr=true;public static boolean active(){return vr;}}',
'com.tacz.guns.client.util.FirstPersonRenderMath':'public class FirstPersonRenderMath { public static org.joml.Vector3f worldOffset(org.joml.Quaternionf q,org.joml.Vector3f v){return q.transform(new org.joml.Vector3f(v));}}',
'net.minecraft.resources.ResourceLocation':'public class ResourceLocation {}',
'net.minecraft.core.BlockPos':'public class BlockPos {}',
'net.minecraft.client.renderer.texture.OverlayTexture':'public class OverlayTexture {public static final int NO_OVERLAY=0;}',
'net.minecraft.client.renderer.MultiBufferSource':'public interface MultiBufferSource {}',
'net.minecraft.client.renderer.RenderType':'''import net.minecraft.resources.*;public class RenderType {public static RenderType entityTranslucentCull(ResourceLocation r){return new RenderType();}public static RenderType energySwirl(ResourceLocation r,int a,int b){return new RenderType();}}''',
'net.minecraft.client.renderer.culling.Frustum':'public class Frustum {public boolean isVisible(net.minecraft.world.phys.AABB a){return true;}}',
'net.minecraft.world.item.ItemDisplayContext':'public enum ItemDisplayContext {GROUND,NONE}',
'net.minecraft.util.Mth':'public class Mth {public static float lerp(float p,float a,float b){return a+(b-a)*p;}}',
'net.minecraft.world.phys.Vec3':'''public class Vec3 {public final double x,y,z;public Vec3(double x,double y,double z){this.x=x;this.y=y;this.z=z;}public double length(){return Math.sqrt(x*x+y*y+z*z);}public double distanceTo(Vec3 v){return new Vec3(x-v.x,y-v.y,z-v.z).length();}}''',
'net.minecraft.world.phys.AABB':'public class AABB {public AABB(double... a){}public AABB inflate(double x){return this;}public boolean hasNaN(){return false;}public double getSize(){return 1;}}',
'net.minecraft.world.entity.Entity':'public class Entity {public net.minecraft.world.phys.Vec3 getEyePosition(float... p){return new net.minecraft.world.phys.Vec3(0,0,0);}}',
'net.minecraft.client.player.LocalPlayer':'public class LocalPlayer extends net.minecraft.world.entity.Entity {}',
'net.minecraft.client.Camera':'public class Camera {public org.joml.Quaternionf rotation(){return new org.joml.Quaternionf();}public float getXRot(){return 23;}public float getYRot(){return -32;}}',
'net.minecraft.client.Minecraft':'''public class Minecraft {public static Minecraft getInstance(){return new Minecraft();}public final Renderer gameRenderer=new Renderer();public static class Renderer {public Camera getMainCamera(){return new Camera();}}}''',
'net.minecraft.client.renderer.entity.EntityRendererProvider':'public class EntityRendererProvider {public static class Context {}}',
'net.minecraft.client.renderer.entity.EntityRenderer':'''import com.mojang.blaze3d.vertex.*;import net.minecraft.client.renderer.*;import net.minecraft.client.renderer.culling.*;import net.minecraft.resources.*;import net.minecraft.core.*;
public abstract class EntityRenderer<T> {public EntityRenderer(EntityRendererProvider.Context c){}public final Dispatcher entityRenderDispatcher=new Dispatcher();public static class Dispatcher {public final Options options=new Options();}public static class Options {public CameraType getCameraType(){return new CameraType();}}public static class CameraType {public boolean isFirstPerson(){return true;}}
public abstract void render(T t,float y,float p,PoseStack s,MultiBufferSource b,int l);protected abstract int getBlockLightLevel(T t,BlockPos b);public abstract boolean shouldRender(T t,Frustum f,double x,double y,double z);public abstract ResourceLocation getTextureLocation(T t);}''',
'com.tacz.guns.entity.EntityKineticBullet':'''import java.util.*;import org.joml.*;import net.minecraft.resources.*;import net.minecraft.world.entity.*;import net.minecraft.world.phys.*;
public class EntityKineticBullet {public float yRotO,xRotO;public int tickCount=6,offsetReads;private Vector3f offset;private float cameraX,cameraY; private Quaternionf cameraRotation; public Quaternionf getFirstPersonCameraRotation(){return cameraRotation;} public void setFirstPersonCameraRotation(Quaternionf q){cameraRotation=q;}
public ResourceLocation getGunId(){return new ResourceLocation();}public ResourceLocation getGunDisplayId(){return getGunId();}public ResourceLocation getAmmoId(){return getGunId();}
public Optional<float[]> getTracerColorOverride(){return Optional.empty();}public boolean isTracerAmmo(){return true;}public Entity getOwner(){return new net.minecraft.client.player.LocalPlayer();}
public Vec3 getPosition(float f){return new Vec3(0,0,10);}public Vec3 getDeltaMovement(){return new Vec3(0,0,2);}public float getYRot(){return yRotO;}public float getXRot(){return xRotO;}
public Vector3f getFirstPersonRenderOffset(){offsetReads++;return offset;}public void setFirstPersonRenderOffset(Vector3f v){offset=v;}
public float getCameraXRot(){return cameraX;}public float getCameraYRot(){return cameraY;}public void setCameraXRot(float x){cameraX=x;}public void setCameraYRot(float y){cameraY=y;}
public float getTracerSizeOverride(){return 1;}public AABB getBoundingBoxForCulling(){return new AABB();}public double getX(){return 0;}public double getY(){return 0;}public double getZ(){return 10;}}''',
}
for annotation in ['Nullable','NotNull']:
    stubs['org.jetbrains.annotations.'+annotation]='import java.lang.annotation.*;@Target({ElementType.TYPE_USE,ElementType.PARAMETER})public @interface '+annotation+' {}'
sources=[]
for name,code in stubs.items():
    p=out/(name.replace('.','/')+'.java');p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text('package '+name.rsplit('.',1)[0]+';\n'+code,encoding='utf-8');sources.append(str(p))
test=out/'BulletRenderRegression.java'
test.write_text('''
import com.mojang.blaze3d.vertex.*;import org.joml.Matrix4f;import com.tacz.guns.client.renderer.entity.*;import com.tacz.guns.entity.*;import com.tacz.guns.client.model.bedrock.*;import com.tacz.guns.api.*;import com.tacz.guns.compat.jyvr.*;
public class BulletRenderRegression {
 static int checks;static void check(boolean ok,String m){checks++;if(!ok)throw new AssertionError(m);}
 static void equal(Matrix4f a,Matrix4f b,String m){check(a.equals(b,0.00002f),m);}
 public static void main(String[] args){
  var renderer=new EntityBulletRenderer(new net.minecraft.client.renderer.entity.EntityRendererProvider.Context());
  for(int eye=0;eye<2;eye++)for(boolean model:new boolean[]{false,true})for(int yaw=-180;yaw<=180;yaw+=15)for(int pitch=-90;pitch<=90;pitch+=15){
   var p=new PoseStack();p.translate(eye==0?-.032:.032,1,-3);var before=new Matrix4f(p.last().pose());
   var bullet=new EntityKineticBullet();bullet.yRotO=yaw;bullet.xRotO=pitch;TimelessAPI.withModel=model;VRClient.vr=true;
   BedrockModel.ammo.clear();BedrockModel.tracers.clear();renderer.render(bullet,0,.5f,p,null,15);
   equal(p.last().pose(),before,"renderer restores entity transform before the next projectile/eye");
   check(BedrockModel.ammo.size()==(model?1:0)&&BedrockModel.tracers.size()==1,"one model and one tracer submission per eye");
   check(bullet.offsetReads==0,"VR never imports the shared desktop muzzle offset");
   float width=.005f*(float)(10/3.5);var expected=new Matrix4f(before).rotateY((float)Math.toRadians(yaw-180)).rotateX((float)Math.toRadians(pitch)).translate(0,0,.85f).scale(width,width,1.7f);
   equal(BedrockModel.tracers.get(0),expected,"model presence must not rotate/offset the tracer a second time");
  }
  VRClient.vr=false;TimelessAPI.withModel=true;var desktop=new EntityKineticBullet();var p=new PoseStack();renderer.render(desktop,0,0,p,null,15);
  check(desktop.offsetReads==1,"desktop compensation remains available");
  System.out.println("PASS BulletRenderRegression: "+checks+" assertions; actual renderer with recording assets, model/tracer isolation, both eye transforms, desktop fallback");
 }
}
''',encoding='utf-8')
sources+=[str(test),str(Path(sys.argv[1]) if len(sys.argv)>1 else repo/'src/main/java/com/tacz/guns/client/renderer/entity/EntityBulletRenderer.java')]
subprocess.run(['javac','-encoding','UTF-8','-cp',str(joml),'-d',str(out),*sources],check=True)
subprocess.run(['java','-ea','-cp',str(joml)+os.pathsep+str(out),'BulletRenderRegression'],check=True)
