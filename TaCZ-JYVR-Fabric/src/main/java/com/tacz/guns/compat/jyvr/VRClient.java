package com.tacz.guns.compat.jyvr;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tacz.guns.GunMod;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.resource.GunDisplayInstance;
import com.tacz.guns.client.input.ReloadKey;
import com.tacz.guns.init.ModItems;
import com.tacz.guns.network.NetworkHandler;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import com.tacz.guns.compat.jyvr.fabric.TickEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.List;
import java.util.UUID;

public final class VRClient {
    public static final KeyMapping GRAB = new KeyMapping("key.tacz.vr_grab", org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN, "key.category.tacz");
    public static final KeyMapping DEBUG_BOXES=new KeyMapping("key.tacz.vr_debug_boxes",org.lwjgl.glfw.GLFW.GLFW_KEY_F8,"key.category.tacz");
    private static ItemStack heldMagazine=ItemStack.EMPTY,heldVisualGun=ItemStack.EMPTY;
    private static UUID magazineOwner,heldId;
    private static MagazineCollision.Pose heldPose,previousHeldPose,extractionPose;
    private static final VRRigCache mainRig=new VRRigCache(),heldRig=new VRRigCache();
    private static net.minecraft.client.renderer.MultiBufferSource.BufferSource handBuffers;
    private static Vector3f carryOffset=new Vector3f(),pendingDetachOffset;
    private static org.joml.Quaternionf carryRotation=new org.joml.Quaternionf(),pendingDetachRotation;
    private static VRRig.Geometry geometry;
    private static java.util.List<MagazineCollision.Box> heldBoxes=java.util.List.of();
    public static void receiveMagazine(UUID player,ItemStack mag){
        UUID next=com.tacz.guns.compat.jyvr.fabric.VRNbt.has(mag)&&com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).hasUUID("HeldId")?com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).getUUID("HeldId"):null;
        if(!java.util.Objects.equals(next,heldId)||!java.util.Objects.equals(player,magazineOwner)){
            heldPose=previousHeldPose=null;insertion.reset();magazineGuide.reset();
            carryOffset=next!=null && pendingDetachOffset!=null?pendingDetachOffset:new Vector3f();pendingDetachOffset=null;
            carryRotation=next!=null && pendingDetachRotation!=null?pendingDetachRotation:new org.joml.Quaternionf();pendingDetachRotation=null;
        }
        heldId=next;magazineOwner=player;heldMagazine=mag.copy();
        heldVisualGun=com.tacz.guns.compat.jyvr.fabric.VRNbt.has(mag)?com.tacz.guns.compat.jyvr.fabric.VRNbt.load(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).getCompound("VisualGun")):ItemStack.EMPTY;
        if(!heldVisualGun.isEmpty()){
            com.tacz.guns.compat.jyvr.fabric.VRNbt.get(heldVisualGun).remove(VRServer.OUT);
            if(heldVisualGun.getItem() instanceof IGun g)g.setCurrentAmmoCount(heldVisualGun,com.tacz.guns.compat.jyvr.fabric.VRNbt.get(mag).getInt("Rounds"));
        }
    }
    private static ItemStack heldMagazine(){
        var p=Minecraft.getInstance().player;
        return p!=null && p.getUUID().equals(magazineOwner)?heldMagazine:ItemStack.EMPTY;
    }
    public static void logout(){
        // Fabric may fire DISCONNECT from Netty. All VR state and GL targets belong to the client thread.
        if(!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()){
            Minecraft.getInstance().execute(VRClient::logout);return;
        }
        VRGunGeometry.clear();VRDualWieldClient.reset();VROffhandAnimation.clear();VRScopes.clear();VRRecoil.clear();VRShotBlur.close();ScopeSceneFrame.begin();heldMagazine=heldVisualGun=ItemStack.EMPTY;magazineOwner=heldId=null;heldPose=previousHeldPose=null;geometry=null;mainRig.clear();heldRig.clear();lastRenderTick=Integer.MIN_VALUE;renderHookLogged=false;renderRoute="none";reset();
    }
    private static final InteractionGate pull = new InteractionGate();
    private static UUID gunIdentity;
    private static InteractionHand actionHand=InteractionHand.MAIN_HAND;
    public static InteractionHand gunHand(){return VRHands.gunHand(Minecraft.getInstance().player);}
    public static InteractionHand freeHand(){return VRHands.other(gunHand());}
    public static ItemStack interactionGun(){return VRHands.gun(Minecraft.getInstance().player);}
    public static VivecraftAccess.Pose interactionPose(boolean render){return VRHands.interactionPose(pose(render),gunHand());}
    private static net.minecraft.client.player.LocalPlayer owner;
    private static boolean held, aiming, racking;
    private static Vec3 pullStart = Vec3.ZERO;
    private static int cooldown;
    private static final InsertionGate insertion = new InsertionGate();
    private static final MagazineGuide magazineGuide=new MagazineGuide();
    private static boolean renderingGun, renderingOffhand;
    private static Vec3 magazinePull=Vec3.ZERO,lastMagazinePull=Vec3.ZERO;
    private static float boltPull,lastBoltPull;
    private static final RackGesture rackGesture=new RackGesture();
    private static boolean rackReturning;
    private static VRWeaponRig.Stroke rackStroke=new VRWeaponRig.Stroke(new Vec3(0,0,1),.055f);
    private static int rackSequence,pendingRack,pendingRackTicks;
    public static boolean canSwapHands(){
        return heldMagazine().isEmpty()&&!racking&&pendingRack==0&&detachPending==0&&pull.stage()!=InteractionGate.Stage.PULLING;
    }
    public static boolean actionBusy(){return manual()&&(racking||pendingRack!=0||boltPull>.001f);}
    public static void rackResult(VRActionResultMessage result){
        var p=Minecraft.getInstance().player;
        if(p==null||pendingRack==0||result.sequence()!=pendingRack||!result.gun().equals(gunIdentity))return;
        ItemStack current=interactionGun();
        if(!com.tacz.guns.compat.jyvr.fabric.VRNbt.has(current)||!com.tacz.guns.compat.jyvr.fabric.VRNbt.get(current).hasUUID(VRServer.ID)||!result.gun().equals(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(current).getUUID(VRServer.ID)))return;
        if(result.result()==2)return; // transient draw/reload cooldown: bounded retry, same operation
        pendingRack=0;pendingRackTicks=0;
        if(result.result()==1&&interactionGun().getItem() instanceof IGun g){
            g.setCurrentAmmoCount(interactionGun(),result.ammo());g.setBulletInBarrel(interactionGun(),result.loaded());
            boltPull=lastBoltPull=0;rackGesture.reset();rackReturning=false;
            p.playSound(net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE,.25f,1.5f);
        }else { rackFailed(); p.displayClientMessage(net.minecraft.network.chat.Component.literal("上膛未被确认，请靠近枪栓重新操作"),true); }
    }
    private static void rackFailed(){
        rackGesture.reset();racking=false;
        var p=Minecraft.getInstance().player;
        if(p!=null&&VRWeapon.get(interactionGun()).returnStroke()){
            boltPull=lastBoltPull=rackStroke.travel();
            rackGesture.update(boltPull,0,rackStroke.travel(),true,false);rackGesture.consumeOpened();rackReturning=true;
        }else{boltPull=lastBoltPull=0;rackReturning=false;}
    }
    private static boolean rackReady,lastDetached;
    private static int rackTicks,settleTicks,detachPending;
    private static float openAmount,lastOpenAmount;
    private static boolean loadLatched;
    public static VRRig.Shape loadingContact=new VRRig.Shape(java.util.List.of(),new Vector3f());
    public static VRRig.Shape gateContact=loadingContact;
    public static boolean manual() {
        var p=Minecraft.getInstance().player;
        if (!active() || p==null || !(interactionGun().getItem() instanceof IGun g)) return false;
        ItemStack s=interactionGun();
        return !g.useInventoryAmmo(s) && !g.useDummyAmmo(s) &&
            TimelessAPI.getClientGunIndex(g.getGunId(s)).map(i -> i.getGunData()!=null && (i.getGunData().getReloadData().getType()==com.tacz.guns.resource.pojo.data.gun.FeedType.MAGAZINE || i.getGunData().getReloadData().getType()==com.tacz.guns.resource.pojo.data.gun.FeedType.MANUAL) && !i.getGunData().getReloadData().isInfinite()).orElse(false);
    }
    private static boolean available = true;
    private static boolean warnedConflict;
    public static boolean active() {
        if (!available || VRConfig.ENABLED == null || !VRConfig.ENABLED.get() || !net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("vivecraft")) return false;
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("taczvr")) {
            if (!warnedConflict) { warnedConflict = true; GunMod.LOGGER.error("JYVR disabled: remove the other taczvr addon before using this fork"); }
            return false;
        }
        try {
            String api = "org.vivecraft.api.client.VRClientAPI";
            return (Boolean) VivecraftAccess.call(api, "isVRActive", VivecraftAccess.call(api, "instance", null));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            available = false; VivecraftAccess.warn(e); return false;
        }
    }
    public static VivecraftAccess.Pose pose(boolean render) {
        try {
            String api = "org.vivecraft.api.client.VRClientAPI";
            Object p = VivecraftAccess.call(api, render ? "getWorldRenderPose" : "getPreTickWorldPose", VivecraftAccess.call(api,"instance",null));
            return VivecraftAccess.readPose(p);
        } catch (ReflectiveOperationException | RuntimeException e) { VivecraftAccess.warn(e); return null; }
    }
    public static String pass() {
        if (!active()) return "VANILLA";
        try {
            String api = "org.vivecraft.api.client.VRRenderingAPI";
            return String.valueOf(VivecraftAccess.call(api, "getCurrentRenderPass", VivecraftAccess.call(api,"instance",null)));
        } catch (ReflectiveOperationException e) { return "VANILLA"; }
    }
    private static int lastRenderTick = Integer.MIN_VALUE;
    private static boolean renderHookLogged;
    private static String renderRoute = "none";

    /** Called only by ItemInHandRenderer, never world entity / inventory rendering. */
    public static boolean renderHandItem(net.minecraft.world.entity.LivingEntity entity,ItemStack stack,
        ItemDisplayContext context,PoseStack poseStack,net.minecraft.client.renderer.MultiBufferSource buffers,int light){
        var mc=Minecraft.getInstance();var player=mc.player;
        if(scopeScene()&&entity==player)return true;
        if(player==null || !(stack.getItem() instanceof IGun))return false;
        if(VRDualWield.sameGun(stack,player.getOffhandItem())&&active()&&!renderingGun){
            if(scopeScene())return true;
            if(!VRHandRenderGate.accepts(true,entity==player,true,false,context.name(),pass()))return false;
            var display=VROffhandAnimation.prepare(stack,mc.getTimer().getGameTimeDeltaPartialTick(false));
            if(display==null||display.getGunModel()==null||pose(true)==null)return false;
            render(display,stack,light,InteractionHand.OFF_HAND);return true;
        }
        ItemStack main=player.getMainHandItem();
        boolean mainItem=stack==main || (com.tacz.guns.compat.jyvr.fabric.VRNbt.has(stack) && com.tacz.guns.compat.jyvr.fabric.VRNbt.has(main) && com.tacz.guns.compat.jyvr.fabric.VRNbt.get(stack).hasUUID(VRServer.ID)
            && com.tacz.guns.compat.jyvr.fabric.VRNbt.get(main).hasUUID(VRServer.ID) && com.tacz.guns.compat.jyvr.fabric.VRNbt.get(stack).getUUID(VRServer.ID).equals(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(main).getUUID(VRServer.ID)));
        boolean vr=active();
        if(!VRHandRenderGate.accepts(vr,entity==player,mainItem,renderingGun,context.name(),vr?pass():"VANILLA"))return false;
        if(scopePass())return true;
        // If tracking/resources are unavailable, let the normal renderer retain a visible gun.
        if(pose(true)==null || TimelessAPI.getGunDisplay(stack).map(d->d.getGunModel()==null).orElse(true))return false;
        var renderer=((cn.sh1rocu.tacz.api.extension.IItem)stack.getItem()).getCustomRenderer();
        if(!(renderer instanceof com.tacz.guns.client.renderer.item.GunItemRendererWrapper gunRenderer))return false;
        if(gunRenderer.needReInit(stack))gunRenderer.tryInit(stack,player,mc.getTimer().getGameTimeDeltaPartialTick(false));
        renderRoute=context.name();
        gunRenderer.renderFirstPerson(player,stack,context,poseStack,buffers,light,mc.getTimer().getGameTimeDeltaPartialTick(false));
        if(!renderHookLogged){renderHookLogged=true;GunMod.LOGGER.info("JYVR 0.2.0 Fabric: hand-item render hook active; display context={}",context);}
        return true;
    }
    private static net.minecraft.network.chat.Component debugStatus(){
        var p=Minecraft.getInstance().player;
        boolean recent=p!=null && (long)p.tickCount-lastRenderTick<40;
        return net.minecraft.network.chat.Component.translatable("jyvr.debug_status",
            net.minecraft.network.chat.Component.translatable(recent?"jyvr.debug_render_ok":"jyvr.debug_render_missing"),
            net.minecraft.network.chat.Component.translatable(!heldMagazine().isEmpty()?"jyvr.debug_data_ready":"jyvr.debug_data_empty"),
            net.minecraft.network.chat.Component.translatable(heldRig.magazine.present()?"jyvr.debug_model_ready":"jyvr.debug_model_missing"));
    }
    public static void setDebugBoxes(boolean value) {
        VRConfig.DEBUG_BOXES.set(value);
        VRConfig.DEBUG_BOXES.save();
        var p=Minecraft.getInstance().player;
        if(p!=null){
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable(value?"jyvr.debug_on":"jyvr.debug_off"),true);
            if(value){
                p.displayClientMessage(debugStatus(),false);
                p.displayClientMessage(net.minecraft.network.chat.Component.literal("交互箱：青=支撑握持（握住变绿），橙=枪栓/护木，绿=装填口，紫=开合部位，黄=弹匣；接触变白"),false);
                GunMod.LOGGER.info("JYVR 0.2.0 Fabric debug: route={}, heldMagazine={}, heldPose={}, magazineMesh={}, geometry={}",renderRoute,!heldMagazine().isEmpty(),heldPose!=null,heldRig.magazine.present(),geometry!=null);
            }
        }
    }
    public static void registerCommands(com.mojang.brigadier.CommandDispatcher<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> dispatcher) {
        dispatcher.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("jyvr")
            .executes(context->showDebugStatus())
            .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("hand")
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("left").executes(c->VRDualWieldClient.setMainHand(true)))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("right").executes(c->VRDualWieldClient.setMainHand(false))))
            .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("swap").executes(c->VRDualWieldClient.swapHands()))
            .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("blur")
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("test").executes(c->VRShotBlur.preview()))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("status").executes(c->VRShotBlur.status()))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("on").executes(c->{VRConfig.BLUR.set(true);VRConfig.BLUR.save();return 1;}))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("off").executes(c->{VRConfig.BLUR.set(false);VRConfig.BLUR.save();return 1;}))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument("strength",com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0,2)).executes(c->{VRConfig.BLUR_STRENGTH.set(com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c,"strength"));VRConfig.BLUR_STRENGTH.save();return 1;})))
            .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("shake")
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("on").executes(c->setCameraShake(true)))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("off").executes(c->setCameraShake(false)))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument("strength",com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0,3)).executes(c->{
                    VRConfig.CAMERA_SHAKE_STRENGTH.set(com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c,"strength"));
                    VRConfig.CAMERA_SHAKE_STRENGTH.save();return setCameraShake(VRConfig.CAMERA_SHAKE_STRENGTH.get()>0);
                })))
            .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("recoil").then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument("strength",com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0,3)).executes(c->{VRConfig.KICK_STRENGTH.set(com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c,"strength"));VRConfig.KICK_STRENGTH.save();return 1;})))
            .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("status").executes(context->showDebugStatus()))
            .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("scope").then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("clean").executes(c->{VRConfig.SCOPES.set(true);VRConfig.SCOPES.save();Minecraft.getInstance().player.displayClientMessage(net.minecraft.network.chat.Component.literal("TaCZ-JYVR 0.2.0 Fabric：倍镜使用完整世界画面（含实体）"),false);return 1;})).then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("capture").executes(c->VRScopeDebug.request())))
            .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("casings")
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("lifetime").then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("off").executes(c->{VRConfig.TIMED.set(false);VRConfig.TIMED.save();return 1;})).then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument("seconds",com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(.1,3600)).executes(c->{VRConfig.SECONDS.set(com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c,"seconds"));VRConfig.TIMED.set(true);VRConfig.SECONDS.save();VRConfig.TIMED.save();return 1;})))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("on").executes(c->setCasings(true)))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("off").executes(c->setCasings(false))))
            .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("debug")
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("on").executes(context->{setDebugBoxes(true);return 1;}))
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("off").executes(context->{setDebugBoxes(false);return 1;}))));
    }
    private static int setCameraShake(boolean enabled){
        if(enabled&&VRConfig.CAMERA_SHAKE_STRENGTH.get()<=0){VRConfig.CAMERA_SHAKE_STRENGTH.set(1.0);VRConfig.CAMERA_SHAKE_STRENGTH.save();}
        VRCameraShake.clear();VRConfig.CAMERA_SHAKE.set(enabled);VRConfig.CAMERA_SHAKE.save();
        var p=Minecraft.getInstance().player;
        if(p!=null)p.displayClientMessage(net.minecraft.network.chat.Component.literal("开火镜头震动："+(enabled?"开，强度 "+VRConfig.CAMERA_SHAKE_STRENGTH.get():"关")),false);
        return 1;
    }
    private static int setCasings(boolean enabled){VRConfig.CASINGS.set(enabled);VRConfig.CASINGS.save();if(!enabled)VRCasings.clear();
        var p=Minecraft.getInstance().player;if(p!=null)p.displayClientMessage(net.minecraft.network.chat.Component.translatable(enabled?"jyvr.casings_on":"jyvr.casings_off"),true);return 1;}
    private static int showDebugStatus() {
        var p=Minecraft.getInstance().player;
        if(p!=null){p.displayClientMessage(debugStatus(),false);
            if(interactionGun().getItem() instanceof IGun){var m=VRWeapon.get(interactionGun());
                String key=m.gated()?"reload_gate":m.loose()?"reload_loose":m.returnStroke()?"reload_cycle":m.motion()==WeaponMechanics.Motion.SLIDE?"reload_slide":"reload_magazine";
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("jyvr."+key),false);}}
        return 1;
    }
    public static boolean renderingGun() { return renderingGun; }
    public static boolean scopePass() { return ScopeSceneFrame.hand(pass()) >= 0; }
    public static boolean capturingScope;
    public static boolean scopeScene(){return capturingScope||wantsScope(pass());}
    public static boolean scopeLocalGun(ItemStack stack){
        if(!scopeScene())return false;
        var player=Minecraft.getInstance().player;if(player==null)return false;
        return VRDualWield.sameGun(stack,player.getMainHandItem())||VRDualWield.sameGun(stack,player.getOffhandItem());
    }
    public static void scopePlayer(cn.sh1rocu.tacz.api.event.RenderPlayerEvent.Pre event){
        if(event.getEntity()==Minecraft.getInstance().player&&scopeScene())event.setCanceled(true);
    }
    
    public static boolean wantsScope() {
        return wantsScope(InteractionHand.MAIN_HAND)||wantsScope(InteractionHand.OFF_HAND);
    }
    public static boolean wantsScope(String pass) {
        int hand=ScopeSceneFrame.hand(pass);
        return hand>=0 && wantsScope(InteractionHand.values()[hand]);
    }
    public static boolean wantsScope(InteractionHand hand) {
        var p = Minecraft.getInstance().player;
        if (!active() || !VRConfig.SCOPES.get() || !VRScopes.aiming(hand) || p == null) return false;
        ItemStack s = p.getItemInHand(hand);
        if (!(s.getItem() instanceof IGun g)) return false;
        var id = g.getAttachmentId(s, AttachmentType.SCOPE);
        if (com.tacz.guns.api.DefaultAssets.isEmptyAttachmentId(id)) id = g.getBuiltInAttachmentId(s, AttachmentType.SCOPE);
        return TimelessAPI.getClientAttachmentIndex(id).map(index -> index.isScope() && index.getAttachmentModel()!=null && index.getAttachmentModel().isMagnifiedView(scopeViewIndex(s,index))).orElse(false);
    }
    public static ItemStack scopeGun() {
        var p=Minecraft.getInstance().player; int hand=ScopeSceneFrame.hand(pass());
        return p==null||hand<0?ItemStack.EMPTY:p.getItemInHand(InteractionHand.values()[hand]);
    }
    public static void addScopePass(List<Object> passes) {
        try {
            for (InteractionHand hand:InteractionHand.values()) {
                if (!wantsScope(hand)) continue;
                Object pass = Class.forName("org.vivecraft.api.client.data.RenderPass").getField(ScopeSceneFrame.pass(hand.ordinal())).get(null);
                passes.remove(pass); passes.add(0, pass);
            }
        } catch (ReflectiveOperationException e) { VivecraftAccess.warn(e); }
    }
    public static int scopeTexture() {
        InteractionHand hand=renderingOffhand?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
        return wantsScope(hand)&&!scopeScene() ? ScopeSceneFrame.texture(hand.ordinal()) : -1;
    }
    public static Matrix4f pathMatrix(List<BedrockPart> path) {
        PoseStack p = new PoseStack();
        if (path != null) for (BedrockPart part : path) part.translateAndRotateAndScale(p);
        return new Matrix4f(p.last().pose());
    }
    public static Matrix4f restPathMatrix(List<BedrockPart> path) {
        Matrix4f result=new Matrix4f();
        if(path!=null)for(BedrockPart part:path)result.mul(VRRig.restPartMatrix(part));
        return result;
    }
    public static Vector3f packScale(ItemStack gun) {
        Vector3f scale=TimelessAPI.getGunDisplay(gun).map(d->d.getTransform().getScale().getThirdPerson()).orElse(null);
        if(scale==null || !scale.isFinite() || scale.x<=0 || scale.y<=0 || scale.z<=0)return new Vector3f(.6f);
        return new Vector3f(scale);
    }
    public static Matrix4f modelToHand(BedrockGunModel model, ItemStack gun) {
        var p=VRProfiles.get(gun);
        Matrix4f grip=restPathMatrix(model.getThirdPersonHandOriginPath());
        if(Math.abs(grip.determinant())<1e-8)grip.identity();
        var rotation=new org.joml.Quaternionf().rotateY((float)Math.toRadians(p.yaw))
            .rotateX((float)Math.toRadians(p.pitch)).rotateZ((float)Math.toRadians(p.roll));
        return VRSpatialMath.modelToHand(grip,packScale(gun).mul((float)p.scale),
            new Vector3f((float)p.x,(float)p.y,(float)p.z),rotation);
    }
    /** MC 1.21.1 already applies the eye rotation in the global model-view matrix. */
    public static PoseStack handRenderSpace(InteractionHand hand) throws ReflectiveOperationException {
        String api="org.vivecraft.api.client.VRRenderingAPI";
        Object instance=VivecraftAccess.call(api,"instance",null);
        PoseStack result=new PoseStack();
        // Match Vivecraft's VRArmHelper: controller relative to the current eye, no second view rotation.
        VivecraftAccess.call(api,"setupRenderingAtHand",instance,
            new Class<?>[]{InteractionHand.class,PoseStack.class},hand,result);
        result.last().normal().set(new org.joml.Matrix3f(result.last().pose()).invert().transpose());
        return result;
    }
    public static Vec3 relative(VivecraftAccess.Pose pose) {
        return new Vec3(VRSpatialMath.relative(pose.off().position().subtract(pose.main().position()).toVector3f(),
            pose.main().rotation(),worldScale()));
    }
    public static VRRig.Shape magazineShape(ItemStack s) {
        mainRig.ensure(s);return mainRig.magazine;
    }
    public static VRRig.Shape boltShape(ItemStack s) {
        var stroke=VRWeaponRig.stroke(s);
        return VRWeaponRig.actionContact(s,boltPull/stroke.travel(),rackReturning);
    }
    public static int scopeViewIndex(ItemStack gun,com.tacz.guns.client.resource.index.ClientAttachmentIndex index){
        if(!(gun.getItem() instanceof IGun g))return 0;int[] views=index.getViews();if(views==null||views.length==0)return 0;
        int zoom=com.tacz.guns.api.item.nbt.AttachmentItemDataAccessor.getZoomNumberFromTag(g.getAttachmentTag(gun,AttachmentType.SCOPE));
        return Math.max(0,views[Math.floorMod(zoom,views.length)]-1);
    }
    /** Shared physical optic transform for aim detection and the independent scope camera. */
    public static Matrix4f aimingViewInHand(ItemStack gun){
        var display=TimelessAPI.getGunDisplay(gun);if(display.isEmpty()||display.get().getGunModel()==null)return new Matrix4f();
        var model=display.get().getGunModel();Matrix4f target=restPathMatrix(model.getIronSightPath());
        if(gun.getItem() instanceof IGun g&&model.getScopePosPath()!=null){
            var id=g.getAttachmentId(gun,AttachmentType.SCOPE);if(com.tacz.guns.api.DefaultAssets.isEmptyAttachmentId(id))id=g.getBuiltInAttachmentId(gun,AttachmentType.SCOPE);
            var index=TimelessAPI.getClientAttachmentIndex(id);
            if(index.isPresent()&&index.get().getAttachmentModel()!=null){
                var view=index.get().getAttachmentModel().getScopeViewPath(scopeViewIndex(gun,index.get()));
                if(view!=null)target=OpticMath.attachmentView(restPathMatrix(model.getScopePosPath()),restPathMatrix(view));
            }
        }
        return modelToHand(model,gun).mul(target);
    }
    public static boolean hideAimingHud(){
        var mc=Minecraft.getInstance();return OpticMath.hideHud(active(),mc.player!=null&&(mc.player.getMainHandItem().getItem() instanceof IGun||mc.player.getOffhandItem().getItem() instanceof IGun),VRScopes.anyAiming(),mc.screen!=null,VRConfig.HIDE_AIMING_HUD.get());
    }
    public static float scopeFocal(float zoom){
        var gun=scopeGun();
        if(gun.getItem() instanceof IGun g){
            var id=g.getAttachmentId(gun,AttachmentType.SCOPE);
            if(com.tacz.guns.api.DefaultAssets.isEmptyAttachmentId(id))id=g.getBuiltInAttachmentId(gun,AttachmentType.SCOPE);
            var index=TimelessAPI.getClientAttachmentIndex(id);
            if(index.isPresent()&&index.get().getAttachmentModel()!=null){
                var mesh=index.get().getAttachmentModel().vrOptic(scopeViewIndex(gun,index.get()));
                if(mesh!=null)return OpticMath.focal(zoom,mesh.relief(),mesh.lens().radius());
            }
        }
        return (float)(zoom/Math.tan(Math.toRadians(70)/2));
    }
    public static float worldScale() {
        try {
            String api = "org.vivecraft.api.client.VRClientAPI";
            return Math.max(.1f, Math.min(10f, (Float) VivecraftAccess.call(api,"getWorldScale",VivecraftAccess.call(api,"instance",null))));
        } catch (ReflectiveOperationException e) { return 1; }
    }
    public static boolean canInteract(boolean spatial) {
        var mc = Minecraft.getInstance(); var player = mc.player;
        if (!manual() || player == null || !player.isAlive() || player.isSpectator() || mc.screen != null ||
            !(interactionGun().getItem() instanceof IGun)) return false;
        ItemStack off = VRHands.free(player);
        if (!off.isEmpty()) return false;
        if (!heldMagazine().isEmpty()) return true;
        if (!spatial) return true;
        var p = interactionPose(false);
        if (p == null) return false;
        Vec3 relative = relative(p);
        boolean gun=magazineShape(interactionGun()).touches(relative) || boltShape(interactionGun()).touches(relative) || VRWeaponRig.contact(interactionGun(),true).touches(relative) || VRWeaponRig.contact(interactionGun(),false).touches(relative);
        if (pull.stage()==InteractionGate.Stage.PULLING || racking) return true;
        double y = (p.head().position().y-p.off().position().y)/worldScale();
        boolean belt = y > .45 && y < 1.15 && Math.hypot(p.head().position().x-p.off().position().x,p.head().position().z-p.off().position().z)/worldScale() < .65;
        return gun || belt;
    }
    public static void preventBlockAttack(cn.sh1rocu.tacz.api.event.InputEvent.InteractionKeyMappingTriggered e) {
        var player = Minecraft.getInstance().player;
        if (active() && VRHands.armed(player) && e.isAttack()) {
            e.setCanceled(true); e.setSwingHand(false);
        }
    }

    private static void reset() {
        if (aiming && owner != null) IClientPlayerGunOperator.fromLocalPlayer(owner).aim(false);
        if (owner != null) com.tacz.guns.client.input.ShootKey.shootControllerTick(false);
        VRInput.gripping = false;
        aiming = false; held = false; racking = false;
        gunIdentity = null; owner = null; cooldown = 0; insertion.reset();magazineGuide.reset(); pull.reset();
        heldPose=previousHeldPose=null;extractionPose=null;pendingDetachOffset=null;pendingDetachRotation=null;geometry=null;
        magazinePull=lastMagazinePull=Vec3.ZERO;boltPull=lastBoltPull=0;lastDetached=false;
        rackReady=false;rackTicks=settleTicks=detachPending=0;rackGesture.reset();rackReturning=false;pendingRack=pendingRackTicks=0;openAmount=lastOpenAmount=0;loadLatched=false;
    }
    private static void send(int action) {
        var p = Minecraft.getInstance().player;
        if (p == null || gunIdentity == null || cooldown > 0) return;
        if(action==VRActionMessage.RACK){pendingRack=++rackSequence;if(pendingRack==0)pendingRack=++rackSequence;pendingRackTicks=40;}
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new VRActionMessage(p.getInventory().selected, actionHand.ordinal(), gunIdentity, action,action==VRActionMessage.RACK?pendingRack:0));
        cooldown = 8;
    }
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance(); var p = mc.player;
        while(DEBUG_BOXES.consumeClick())setDebugBoxes(!VRConfig.DEBUG_BOXES.get());
        if (!active() || p == null || !p.isAlive() || p.isSpectator() || mc.screen != null || mc.isPaused() ||
            !(interactionGun().getItem() instanceof IGun g)) { reset(); return; }
        if(VRConfig.DEBUG_BOXES.get() && p.tickCount%40==0)p.displayClientMessage(debugStatus(),true);
        ItemStack s = interactionGun();
        if (!com.tacz.guns.compat.jyvr.fabric.VRNbt.has(s) || !com.tacz.guns.compat.jyvr.fabric.VRNbt.get(s).hasUUID(VRServer.ID)) { reset(); return; }
        UUID id = com.tacz.guns.compat.jyvr.fabric.VRNbt.get(s).getUUID(VRServer.ID);
        if (owner != p || !id.equals(gunIdentity) || actionHand!=gunHand()) { reset(); owner = p; gunIdentity = id; actionHand=gunHand(); held = VRInput.grabDown();
            if(com.tacz.guns.compat.jyvr.fabric.VRNbt.get(s).getBoolean(VRServer.RACK_OPEN)&&VRWeapon.get(s).returnStroke()){
                rackStroke=VRWeaponRig.stroke(s);boltPull=lastBoltPull=rackStroke.travel();
                rackGesture.update(boltPull,0,rackStroke.travel(),true,false);rackGesture.consumeOpened();rackReturning=true;
            }
        }
        var pose = interactionPose(false);
        if (pose == null) { reset(); return; }
        com.tacz.guns.client.input.ShootKey.shootControllerTick(gunHand()==InteractionHand.MAIN_HAND&&mc.options.keyAttack.isDown());
        if (cooldown > 0) cooldown--;
        if(pendingRack!=0){
            if(--pendingRackTicks<=0){pendingRack=0;rackFailed();p.displayClientMessage(net.minecraft.network.chat.Component.literal("上膛确认超时，请重新操作"),true);}
            else if(pendingRackTicks%6==0)net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new VRActionMessage(p.getInventory().selected,actionHand.ordinal(),gunIdentity,VRActionMessage.RACK,pendingRack));
        }
        boolean nextAim = gunHand()==InteractionHand.MAIN_HAND&&VRScopes.aiming(InteractionHand.MAIN_HAND);
        var op = IClientPlayerGunOperator.fromLocalPlayer(p);
        if (op.isAim() != nextAim) op.aim(nextAim);
        aiming = nextAim;
        if(VRGunGeometry.supported(gunHand())){held=VRInput.grabDown();return;}
        if (!manual() || !VRHands.free(p).isEmpty()) {heldPose=previousHeldPose=null;geometry=null;return;}
        while (ReloadKey.RELOAD_KEY.consumeClick()) {}
        lastMagazinePull=magazinePull;lastBoltPull=boltPull;
        if (settleTicks>0) settleTicks--;
        if (detachPending>0) detachPending--;
        var mechanics=VRWeapon.get(s);
        loadingContact=mechanics.loose()?VRWeaponRig.contact(s,false):new VRRig.Shape(java.util.List.of(),new Vector3f());
        gateContact=mechanics.gated()?VRWeaponRig.contact(s,true):new VRRig.Shape(java.util.List.of(),new Vector3f());
        lastOpenAmount=openAmount;openAmount+=(VRServer.open(s)?1-openAmount:-openAmount)*.45f;
        boolean detached=VRServer.detached(s);
        if (lastDetached && !detached) {
            settleTicks=4;p.playSound(net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE,.25f,1.8f);
        } else if (!lastDetached && detached) p.playSound(net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_OPEN,.2f,1.7f);
        lastDetached=detached;
        boolean pressed=VRInput.grabDown(), rising=pressed&&!held, released=!pressed&&held;held=pressed;
        Vec3 off=relative(pose);
        VRRig.Shape magazine=magazineShape(s),bolt=boltShape(s);
        boolean near=!mechanics.loose()&&magazine.touches(off);
        boolean nearGate=mechanics.gated()&&gateContact.touches(off);
        double hipY=(pose.head().position().y-pose.off().position().y)/worldScale();
        boolean belt=hipY>.45 && hipY<1.15 && Math.hypot(pose.head().position().x-pose.off().position().x,pose.head().position().z-pose.off().position().z)/worldScale()<.65;
        ItemStack mag=heldMagazine();
        boolean nearSocket=false;
        var targetDisplay=TimelessAPI.getGunDisplay(s);
        geometry=mainRig.geometry(detached);
        if (!mechanics.loose() && !mag.isEmpty() && geometry!=null) {
            var heldDisplay=TimelessAPI.getGunDisplay(heldVisualGun);
            if(heldDisplay.isPresent() && heldRig.ensure(heldVisualGun)){
                var heldShape=heldRig.magazine;
                var mouth=heldRig.mouth;
                heldBoxes=heldRig.carried;
                var rotation=new org.joml.Quaternionf(pose.main().rotation()).conjugate().mul(pose.off().rotation()).normalize();
                previousHeldPose=heldPose;
                var socket=geometry.socket();
                Vector3f desired=rotation.transform(new Vector3f(carryOffset)).add(off.toVector3f());
                rotation.mul(carryRotation).normalize();
                boolean compatible=heldVisualGun.getItem() instanceof IGun hg && hg.getGunId(heldVisualGun).equals(g.getGunId(s))
                    && VRRig.magazineLevel(heldVisualGun)==VRRig.magazineLevel(s);
                if(socket!=null && mouth!=null){
                    var target=magazineGuide.target(detached && compatible,socket.frame(),socket.depth(),
                        new Vector3f(mouth.point()).sub(heldShape.center()),desired,rotation);
                    desired=target.position();rotation=target.rotation();
                }else magazineGuide.reset();
                heldPose=MagazineCollision.move(heldBoxes,geometry.world(),heldPose,desired,rotation);
                if(heldPose!=null && mouth!=null && socket!=null){
                    Vector3f tip=heldPose.rotation().transform(new Vector3f(mouth.point()).sub(heldShape.center())).add(heldPose.position());
                    Vector3f error=socket.error(tip);
                    Vector3f axis=heldPose.rotation().transform(new Vector3f(mouth.axis()));
                    float dot=axis.dot(socket.axis());double lateral=Math.hypot(error.x,error.z);
                    nearSocket=error.lengthSquared()<.18*.18;
                    if(insertion.update(detached,error.y,lateral,dot,socket.depth()) && cooldown==0){send(VRActionMessage.INSERT);insertion.reset();magazineGuide.reset();}
                    if(p.tickCount%10==0 && nearSocket && detached && cooldown==0){
                        String key=dot<.94?"align_magazine":heldPose.blocked()?"collision_blocked":"push_magazine";
                        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("jyvr."+key),true);
                    }
                }else {insertion.reset();magazineGuide.reset();}
            }else {heldPose=previousHeldPose=null;insertion.reset();magazineGuide.reset();}
        }else {heldPose=previousHeldPose=null;insertion.reset();magazineGuide.reset();}
        if(mechanics.loose()&&!mag.isEmpty()){
            boolean contact=VRLooseRound.touches(loadingContact,off,new org.joml.Quaternionf(pose.main().rotation()).conjugate().mul(pose.off().rotation()).normalize(),mag);
            if(!contact)loadLatched=false;
            if(contact&&cooldown==0&&WeaponMechanics.mayLoad(mechanics,VRServer.open(s),g.getCurrentAmmoCount(s)+((mechanics.feed()==WeaponMechanics.Feed.CHAMBERS||mechanics.feed()==WeaponMechanics.Feed.SINGLE)&&g.hasBulletInBarrel(s)?1:0),com.tacz.guns.util.AttachmentDataUtils.getAmmoCountWithAttachment(s,TimelessAPI.getClientGunIndex(g.getGunId(s)).orElseThrow().getGunData()))){send(VRActionMessage.LOAD);loadLatched=true;}
        }else loadLatched=false;
        if(rising&&nearGate&&mag.isEmpty()&&cooldown==0){send(VRActionMessage.TOGGLE);racking=false;pull.reset();return;}
        if (rising && belt && !near && !nearGate && !nearSocket && !bolt.touches(off) && cooldown==0) {
            if (mag.isEmpty()) {pendingDetachOffset=null;pendingDetachRotation=null;carryOffset.zero();carryRotation.identity();send(VRActionMessage.TAKE);}
            else if (mag.is(com.tacz.guns.compat.jyvr.fabric.JYVRFabric.VR_MAGAZINE)) send(VRActionMessage.STORE);
            pull.reset();racking=false;return;
        }
        boolean emptyHand=mag.isEmpty() && cooldown==0;
        boolean canPull=!mechanics.loose()&&(!mechanics.gated()||VRServer.open(s))&&magazine.present() && emptyHand && !detached && !racking && detachPending==0;
        if (rising && near && canPull) {
            pullStart=off;racking=false;extractionPose=new MagazineCollision.Pose(new Vector3f(magazine.center()),new org.joml.Quaternionf(),false);
        }
        Vec3 resolvedPull=Vec3.ZERO;double withdrawal=0;
        if(extractionPose!=null && (pull.stage()==InteractionGate.Stage.PULLING || (rising && near && canPull) || detachPending>0) && targetDisplay.isPresent()){
            var openGeometry=mainRig.geometry(true);
            extractionPose=MagazineCollision.move(mainRig.carried,openGeometry.world(),extractionPose,
                new Vector3f(magazine.center()).add(off.subtract(pullStart).toVector3f()),new org.joml.Quaternionf());
            resolvedPull=new Vec3(new Vector3f(extractionPose.position()).sub(magazine.center()));
            if(openGeometry.socket()!=null)withdrawal=Math.max(0,-resolvedPull.toVector3f().dot(openGeometry.socket().axis()));
            geometry=openGeometry;
        }
        if (pull.update(canPull,pressed,rising,near,withdrawal)) {
            var q=new org.joml.Quaternionf(pose.main().rotation()).conjugate().mul(pose.off().rotation()).normalize();
            pendingDetachRotation=new org.joml.Quaternionf(q).conjugate();
            pendingDetachOffset=q.conjugate().transform(new Vector3f(extractionPose.position()).sub(off.toVector3f()));
            send(VRActionMessage.DETACH);detachPending=12;
        }
        if (detached) {magazinePull=Vec3.ZERO;extractionPose=null;}
        else if (pull.stage()==InteractionGate.Stage.PULLING || detachPending>0) magazinePull=resolvedPull;
        else {magazinePull=magazinePull.scale(.45);extractionPose=null;}
        if (rising && pendingRack==0 && emptyHand && !near && !nearGate && !VRServer.open(s) && mechanics.motion()!=WeaponMechanics.Motion.NONE && bolt.touches(off) && pull.stage()!=InteractionGate.Stage.PULLING) {
            racking=true;rackStroke=VRWeaponRig.stroke(s);pullStart=off.subtract(rackStroke.axis().scale(boltPull));rackTicks=0;
            if(boltPull<.001f){rackGesture.reset();rackReturning=false;}
        }
        if (racking) {
            Vec3 delta=off.subtract(pullStart);
            if (++rackTicks>120 || !mag.isEmpty() || delta.length()>.35) {racking=false;}
            else {
                float along=(float)delta.dot(rackStroke.axis());
                float side=(float)delta.subtract(rackStroke.axis().scale(along)).length();
                boolean complete=rackGesture.update(along,side,rackStroke.travel(),mechanics.returnStroke(),released);
                if(rackGesture.consumeOpened()&&mechanics.returnStroke()){
                    net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new VRActionMessage(p.getInventory().selected,actionHand.ordinal(),gunIdentity,VRActionMessage.RACK_OPEN));
                }
                rackReturning=rackGesture.returning();boltPull=rackGesture.position();
                if(complete){
                    // Queue completion even if a preceding magazine operation still has its local cooldown.
                    cooldown=0;send(VRActionMessage.RACK);racking=false;
                }else if(released)racking=false;
            }
        } else if(!mechanics.returnStroke())boltPull*=.35f;
        // Manually operated bolts/pumps remain where released until re-gripped and closed.

    }
    public static void render(GunDisplayInstance display, ItemStack s, int light) {
        render(display,s,light,InteractionHand.MAIN_HAND);
    }
    public static void render(GunDisplayInstance display,ItemStack s,int light,InteractionHand hand) {
        if (scopePass() || pose(true) == null) return;

        var model = display.getGunModel();
        PoseStack pose;
        try { pose=handRenderSpace(hand); }
        catch(ReflectiveOperationException e){VivecraftAccess.warn(e);return;}
        PoseStack handSpace=new PoseStack();handSpace.mulPose(pose.last().pose());handSpace.last().normal().set(pose.last().normal());
        // Desktop draw/reload/root animations must never move the controller anchor or magazine socket.
        VRRig.stabilize(model);
        Matrix4f recoil=VRRecoil.offset(s,hand);
        pose.mulPose(recoil);pose.mulPose(modelToHand(model,s));
        pose.last().normal().set(new org.joml.Matrix3f(pose.last().pose()).invert().transpose());
        boolean hands = model.getRenderHand();
        float partial=Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 delta=lastMagazinePull.lerp(magazinePull,partial);
        if (settleTicks>0) delta=delta.add(0,-.008*(settleTicks/4.0),0);
        boolean interactive=hand==gunHand();
        Runnable restoreMag=!interactive||VRWeapon.get(s).loose()?()->{}:VRRig.move(model,s,model.getVRMagazinePath(),delta);
        float slide=net.minecraft.util.Mth.lerp(partial,lastBoltPull,boltPull);
        boolean passive=!interactive;
        boolean offOpen=passive&&com.tacz.guns.compat.jyvr.fabric.VRNbt.has(s)&&com.tacz.guns.compat.jyvr.fabric.VRNbt.get(s).getBoolean(VRServer.RACK_OPEN);
        Runnable restoreBolt=VRWeaponRig.animate(display,s,passive?(offOpen?VRWeaponRig.stroke(s).travel():0):slide,
            passive?(VRServer.open(s)?1:0):net.minecraft.util.Mth.lerp(partial,lastOpenAmount,openAmount),passive?offOpen:rackReturning);
        renderingGun = true;renderingOffhand=hand==InteractionHand.OFF_HAND;
        try {
            model.setRenderHand(false);
            RenderType type = display.enablesTransparency() ? RenderType.entityTranslucent(display.getModelTexture()) : RenderType.entityCutout(display.getModelTexture());
            boolean left=Minecraft.getInstance().player.getMainArm()==net.minecraft.world.entity.HumanoidArm.LEFT;
            if(hand==InteractionHand.OFF_HAND)left=!left;
            Matrix4f muzzle=VRGunGeometry.capture(display,s,hand,recoil);
            model.render(pose,s,left?ItemDisplayContext.FIRST_PERSON_LEFT_HAND:ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,type,light,OverlayTexture.NO_OVERLAY);
            VRMuzzleFlash.render(display,s,handSpace,muzzle);
        } finally {
            restoreBolt.run();restoreMag.run();renderingGun = false;renderingOffhand=false; model.setRenderHand(hands); model.cleanAnimationTransform();
        }
        if(VRConfig.DEBUG_BOXES.get())VRDebugRenderer.support(handSpace,hand);
        if(!interactive)return;
        if(VRConfig.DEBUG_BOXES.get() && mainRig.ensure(s))geometry=mainRig.geometry(VRServer.detached(s) || extractionPose!=null);
        renderHeld(handSpace,light);
        renderLooseRound(light);
        var localPlayer=Minecraft.getInstance().player;if(localPlayer!=null)lastRenderTick=localPlayer.tickCount;
    }
    private static void renderLooseRound(int light){
        ItemStack held=heldMagazine();if(held.isEmpty()||!com.tacz.guns.compat.jyvr.fabric.VRNbt.has(held)||!com.tacz.guns.compat.jyvr.fabric.VRNbt.get(held).getBoolean("LooseRound"))return;
        try{PoseStack pose=handRenderSpace(freeHand());
            VRLooseRound.render(pose,handBuffers,held);
        }catch(ReflectiveOperationException ex){VivecraftAccess.warn(ex);}
    }

    private static void renderHeld(PoseStack handSpace,int light){
        if(handBuffers==null)handBuffers=net.minecraft.client.renderer.MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(262144));
        var buffers=handBuffers;
        MagazineCollision.Pose visual=heldPose;
        // Physics runs only on client ticks, never once per eye or scope pass.
        if(visual!=null && previousHeldPose!=null){
            float t=net.minecraft.util.Mth.clamp(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false),0,1);
            visual=new MagazineCollision.Pose(new Vector3f(previousHeldPose.position()).lerp(visual.position(),t),
                new org.joml.Quaternionf(previousHeldPose.rotation()).slerp(visual.rotation(),t),visual.blocked());
        }
        try {
            if(visual!=null && geometry!=null && !heldMagazine().isEmpty()){
                var display=TimelessAPI.getGunDisplay(heldVisualGun);
                if(display.isPresent()){
                    handSpace.pushPose();
                    try {
                        handSpace.translate(visual.position().x,visual.position().y,visual.position().z);handSpace.mulPose(visual.rotation());
                        handSpace.mulPose(heldRig.carry);
                        handSpace.last().normal().mul(new org.joml.Matrix3f(heldRig.carry).invert().transpose());
                        var d=display.get();RenderType type=d.enablesTransparency()?RenderType.entityTranslucent(d.getModelTexture()):RenderType.entityCutout(d.getModelTexture());
                        d.getGunModel().renderVRMagazine(handSpace,heldVisualGun,ItemDisplayContext.FIRST_PERSON_LEFT_HAND,buffers,type,light,OverlayTexture.NO_OVERLAY);
                        // Submit while Vivecraft's current eye framebuffer and hand transform are active.
                        buffers.endBatch(type);
                    }finally{handSpace.popPose();}
                }
            }
            if(VRConfig.DEBUG_BOXES.get() && geometry!=null){
                VRDebugRenderer.render(handSpace,buffers,geometry,visual!=null?heldBoxes:mainRig.carried,visual!=null?visual:extractionPose);
            }
        }finally{buffers.endBatch();}
    }
}
