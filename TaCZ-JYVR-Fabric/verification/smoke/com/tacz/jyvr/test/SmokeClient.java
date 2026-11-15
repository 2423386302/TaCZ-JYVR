package com.tacz.jyvr.test;

import com.tacz.guns.compat.jyvr.*;
import com.tacz.guns.compat.jyvr.fabric.VRNbt;
import com.tacz.guns.compat.jyvr.fabric.JYVRFabric;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import java.nio.file.*;
import java.util.UUID;

/** Test-only mod, never included in the delivered game JAR. */
public final class SmokeClient implements ClientModInitializer {
    private int ticks;
    private boolean created;
    @Override public void onInitializeClient(){
        RenderRuntimeChecks.install();
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            if(created){
                if(Boolean.getBoolean("jyvr.test.render")){
                    RenderRuntimeChecks.tick(client);return;
                }
                if(Files.exists(Path.of("server-success.txt"))||Files.exists(Path.of("server-failure.txt")))client.stop();
                return;
            }
            if(!(client.screen instanceof TitleScreen)||++ticks<10)return;
            try{
                for(String name:new String[]{"org.vivecraft.client_vr.render.helpers.VRPassHelper",
                    "org.vivecraft.client_vr.render.helpers.ShaderHelper","org.vivecraft.client_vr.provider.VRRenderer",
                    "org.vivecraft.client_vr.VRData","org.vivecraft.client_vr.render.helpers.VREffectsHelper",
                    "com.tacz.guns.client.event.CameraSetupEvent","com.tacz.guns.client.renderer.entity.EntityBulletRenderer"})
                    Class.forName(name);
                if(VRScopeShader.shotBlur()==null||VRScopeShader.worldColor()==null)throw new AssertionError("VR shaders were not registered/loaded");
                var mag=new ItemStack(JYVRFabric.VR_MAGAZINE);
                var id=UUID.randomUUID();VRNbt.get(mag).putUUID("HeldId",id);
                VRNbt.get(mag).putInt("Rounds",7);VRNbt.get(mag).putBoolean("Loaded",true);
                if(!VRNbt.get(mag).getUUID("HeldId").equals(id)||VRNbt.get(mag).getInt("Rounds")!=7)throw new AssertionError("CustomData write-through");
                var copy=mag.copy();VRNbt.get(mag).putInt("Rounds",3);VRNbt.get(mag).remove("Loaded");
                if(VRNbt.get(copy).getInt("Rounds")!=7||!VRNbt.get(copy).getBoolean("Loaded")||VRNbt.get(mag).contains("Loaded"))throw new AssertionError("component copy isolation");
                var parsed=VRNbt.load((CompoundTag)VRNbt.save(mag));
                if(!ItemStack.isSameItemSameComponents(mag,parsed))throw new AssertionError("registry-aware item save/load");
                Files.writeString(Path.of("smoke-success.txt"),"PASS Fabric 0.19.3 / MC 1.21.1 client reached title screen; all JYVR Vivecraft target classes transformed; VR shaders loaded; CustomData mutation/copy/save/load passed. No headset interaction tested.\n");
                if(Boolean.getBoolean("jyvr.test.server")) {
                    if(Boolean.getBoolean("jyvr.test.render")){
                        org.lwjgl.glfw.GLFW.glfwHideWindow(client.getWindow().getWindow());
                        client.options.pauseOnLostFocus=false;
                    }
                    created=true;
                    var settings=new net.minecraft.world.level.LevelSettings("JYVR Smoke",net.minecraft.world.level.GameType.CREATIVE,false,
                        net.minecraft.world.Difficulty.PEACEFUL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
                    client.createWorldOpenFlows().createFreshLevel("JYVR-Smoke",settings,new net.minecraft.world.level.levelgen.WorldOptions(0,false,false),
                        access->access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value().createWorldDimensions(),new TitleScreen());
                } else client.stop();
            }catch(Throwable e){
                e.printStackTrace();
                try{Files.writeString(Path.of("smoke-failure.txt"),e.toString());}catch(Exception ignored){}
                client.stop();
            }
            ticks=Integer.MIN_VALUE;
        });
    }
}
