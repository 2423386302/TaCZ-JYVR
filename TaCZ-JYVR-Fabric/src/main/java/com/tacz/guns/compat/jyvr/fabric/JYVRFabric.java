package com.tacz.guns.compat.jyvr.fabric;

import com.tacz.guns.compat.jyvr.*;
import com.tacz.guns.api.event.common.GunReloadEvent;
import cn.sh1rocu.tacz.api.event.PlayerEvent;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.config.ModConfig;
import fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry;

/** Common initialization has no reference to client classes or client packet handlers. */
public final class JYVRFabric implements ModInitializer {
    public static final Item VR_MAGAZINE=Registry.register(BuiltInRegistries.ITEM,id("vr_magazine"),new VRMagazineItem());
    public static final SoundEvent INSERT_SHELL=sound("vr_insert_shell"),INSERT_ROUND=sound("vr_insert_round");
    private static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath("tacz",path);}
    private static SoundEvent sound(String path){return Registry.register(BuiltInRegistries.SOUND_EVENT,id(path),SoundEvent.createVariableRangeEvent(id(path)));}

    @Override public void onInitialize() {
        var config=new ModConfigSpec.Builder();VRConfig.init(config);
        NeoForgeConfigRegistry.INSTANCE.register("tacz",ModConfig.Type.CLIENT,config.build(),"tacz-jyvr-client.toml");
        PayloadTypeRegistry.playC2S().register(VRActionMessage.TYPE,VRActionMessage.CODEC);
        PayloadTypeRegistry.playC2S().register(VRGunPoseMessage.TYPE,VRGunPoseMessage.CODEC);
        PayloadTypeRegistry.playC2S().register(VROffhandFireMessage.TYPE,VROffhandFireMessage.CODEC);
        PayloadTypeRegistry.playS2C().register(VRActionResultMessage.TYPE,VRActionResultMessage.CODEC);
        PayloadTypeRegistry.playS2C().register(VRCasingMessage.TYPE,VRCasingMessage.CODEC);
        PayloadTypeRegistry.playS2C().register(VRMagazineStateMessage.TYPE,VRMagazineStateMessage.CODEC);
        PayloadTypeRegistry.playS2C().register(VROffhandShotMessage.TYPE,VROffhandShotMessage.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(VRActionMessage.TYPE,(m,c)->{if(m.valid())VRServer.handle(c.player(),m);});
        ServerPlayNetworking.registerGlobalReceiver(VRGunPoseMessage.TYPE,(m,c)->{if(m.valid())VRGunPoseServer.receive(c.player(),m);});
        ServerPlayNetworking.registerGlobalReceiver(VROffhandFireMessage.TYPE,(m,c)->VRDualWield.shoot(c.player(),m.gun(),m.charge()));
        cn.sh1rocu.tacz.api.event.PlayerTickEvent.END.register(e->{
            var tick=new TickEvent.PlayerTickEvent(e.getEntity(),TickEvent.Phase.END);
            VRServer.tick(tick);VRDualWield.tick(tick);
        });
        GunReloadEvent.CALLBACK.register(VRServer::reload);
        PlayerEvent.LOGGED_OUT.register(e->{VRDualWield.logout(e);VRGunPoseServer.logout(e);});
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{VRDualWield.stop();VRGunPoseServer.stop();});
        ServerPlayerEvents.COPY_FROM.register(VRHeldMagazine::clonePlayer);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->VRHeldMagazine.drops(entity));
        AttackBlockCallback.EVENT.register((p,world,hand,pos,face)->
            VRHands.armed(p)&&VivecraftAccess.serverPose(p)!=null?InteractionResult.FAIL:InteractionResult.PASS);
        PlayerBlockBreakEvents.BEFORE.register((world,p,pos,state,entity)->
            !(VRHands.armed(p)&&VivecraftAccess.serverPose(p)!=null));
    }
}
