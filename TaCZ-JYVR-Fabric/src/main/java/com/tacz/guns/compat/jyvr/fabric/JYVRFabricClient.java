package com.tacz.guns.compat.jyvr.fabric;

import com.tacz.guns.compat.jyvr.*;
import cn.sh1rocu.tacz.api.event.InputEvent;
import cn.sh1rocu.tacz.api.event.RenderPlayerEvent;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.resources.ResourceLocation;

public final class JYVRFabricClient implements ClientModInitializer {
    private static final ResourceLocation EARLY=ResourceLocation.fromNamespaceAndPath("tacz","jyvr_early");
    @Override public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(VRClient.GRAB);
        KeyBindingHelper.registerKeyBinding(VRClient.DEBUG_BOXES);
        KeyBindingHelper.registerKeyBinding(VRDualWieldClient.FIRE);
        KeyBindingHelper.registerKeyBinding(VRDualWieldClient.SWAP);
        VRInput.install();
        CoreShaderRegistrationCallback.EVENT.register(VRScopeShader::register);
        var magazineRenderer=new VRMagazineRenderer();
        BuiltinItemRendererRegistry.INSTANCE.register(JYVRFabric.VR_MAGAZINE,magazineRenderer::renderByItem);
        ClientPlayNetworking.registerGlobalReceiver(VRActionResultMessage.TYPE,(m,c)->VRClient.rackResult(m));
        ClientPlayNetworking.registerGlobalReceiver(VRCasingMessage.TYPE,(m,c)->VRCasings.spawn(m.gun(),m.count()));
        ClientPlayNetworking.registerGlobalReceiver(VRMagazineStateMessage.TYPE,(m,c)->VRClient.receiveMagazine(m.player(),m.magazine()));
        ClientPlayNetworking.registerGlobalReceiver(VROffhandShotMessage.TYPE,(m,c)->VRDualWieldClient.fired(m.gun()));
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->VRClient.logout());
        ClientLifecycleEvents.CLIENT_STOPPING.register(c->VRShotBlur.close());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,registries)->VRClient.registerCommands(dispatcher));
        // Main trigger handling must observe current scope/manual-action state in the same tick.
        ClientTickEvents.END_CLIENT_TICK.addPhaseOrdering(EARLY,net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        ClientTickEvents.START_CLIENT_TICK.register(c->VRGunGeometry.tick(new TickEvent.ClientTickEvent(TickEvent.Phase.START)));
        ClientTickEvents.END_CLIENT_TICK.register(EARLY,c->{
            var tick=new TickEvent.ClientTickEvent(TickEvent.Phase.END);
            VRScopes.tick(tick);VRClient.tick(tick);VRDualWieldClient.tick(tick);
            VROffhandAnimation.tick(tick);VRCasings.tick(tick);
        });
        InputEvent.InteractionKeyMappingTriggered.EVENT.register(e->{VRClient.preventBlockAttack(e);VRDualWieldClient.preventUse(e);});
        RenderPlayerEvent.PRE.register(VRClient::scopePlayer);
        WorldRenderEvents.AFTER_ENTITIES.register(VRCasings::render);
    }
}
