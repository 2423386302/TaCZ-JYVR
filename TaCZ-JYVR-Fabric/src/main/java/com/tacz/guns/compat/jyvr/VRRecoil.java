package com.tacz.guns.compat.jyvr;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.item.IGun;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
public final class VRRecoil {
    private record Impulse(ItemStack gun,long start,RecoilProfile profile,float side,float kick,float shake,boolean flash,float rotation) {}
    private static final Impulse[] impulses=new Impulse[2];
    private static boolean unavailable;
    public static void clear(){impulses[0]=impulses[1]=null;VRCameraShake.clear();}
    public static void fire(ItemStack gun){fire(gun,InteractionHand.MAIN_HAND);}
    public static void fire(ItemStack gun,InteractionHand hand){
        if(!VRClient.active()||!(gun.getItem() instanceof IGun g)||Minecraft.getInstance().player==null)return;
        var profile=RecoilProfile.of(TimelessAPI.getClientGunIndex(g.getGunId(gun)).map(i->i.getType()).orElse("rifle"));
        var random=Minecraft.getInstance().player.getRandom();boolean unsupported=VRGunGeometry.unsupported(hand);
        impulses[hand.ordinal()]=new Impulse(gun.copy(),System.nanoTime(),profile,random.nextBoolean()?1:-1,
            unsupported?2.75f:1f,unsupported?3.25f:1f,random.nextFloat()<VRConfig.FLASH_CHANCE.get(),random.nextFloat()*360);
        var shot=impulses[hand.ordinal()];
        VRCameraShake.fire(shot.start(),profile,shot.side(),unsupported);
        if(VRConfig.HAPTICS.get()&&!unavailable)try{
            String api="org.vivecraft.api.client.VRClientAPI";
            Class<?> part=Class.forName("org.vivecraft.api.data.VRBodyPart");float strength=profile.blur();
            VivecraftAccess.call(api,"triggerHapticPulse",VivecraftAccess.call(api,"instance",null),
                new Class<?>[]{part,float.class,float.class,float.class,float.class},part.getField(hand.name()).get(null),
                .018f+.052f*strength,160f-65f*strength,strength,0f);
        }catch(ReflectiveOperationException|LinkageError e){unavailable=true;com.tacz.guns.GunMod.LOGGER.warn("VR controller recoil unavailable",e);}
    }
    public static Matrix4f offset(ItemStack gun){return offset(gun,InteractionHand.MAIN_HAND);}
    public static Matrix4f offset(ItemStack gun,InteractionHand hand){
        var m=new Matrix4f();var impulse=impulses[hand.ordinal()];
        if(!VRConfig.KICK.get())return m;
        if(impulse==null||!VRDualWield.sameGun(gun,impulse.gun()))return m;
        float t=(System.nanoTime()-impulse.start())/1e9f;
        float a=impulse.profile().envelope(t)*VRConfig.KICK_STRENGTH.get().floatValue();
        float shake=(float)Math.sin(t*95)*a*impulse.side()*impulse.shake();
        return m.translate(.003f*shake,.002f*a,impulse.profile().kick()*a*impulse.kick())
            .rotateX(impulse.profile().pitch()*a*impulse.kick()).rotateY(.018f*shake).rotateZ(.025f*shake);
    }
    public static boolean flash(ItemStack gun){
        for(var i:impulses)if(i!=null&&VRDualWield.sameGun(gun,i.gun()))return i.flash()&&(System.nanoTime()-i.start())<65_000_000L;
        return false;
    }
    public static float flashRotation(ItemStack gun){
        for(var i:impulses)if(i!=null&&VRDualWield.sameGun(gun,i.gun()))return i.rotation();
        return 0;
    }
    public static long shotAge(ItemStack gun){
        for(var impulse:impulses)if(impulse!=null&&VRDualWield.sameGun(gun,impulse.gun()))return (System.nanoTime()-impulse.start())/1_000_000;
        return Long.MAX_VALUE;
    }
    public static float blur(){
        if(!VRConfig.BLUR.get())return 0;float value=0;long now=System.nanoTime();
        for(var impulse:impulses)if(impulse!=null)value+=impulse.profile().blur()*impulse.profile().blurEnvelope((now-impulse.start())/1e9f);
        return Math.min(1.5f,value*VRConfig.BLUR_STRENGTH.get().floatValue());
    }
}
