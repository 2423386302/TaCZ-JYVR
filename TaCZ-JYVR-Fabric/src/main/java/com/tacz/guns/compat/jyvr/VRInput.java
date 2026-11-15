package com.tacz.guns.compat.jyvr;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.util.function.Consumer;

/** Uses Vivecraft's official held interaction API, so native grip works without global key stealing. */
public final class VRInput {
    public static boolean gripping;
    /** Default trigger roles follow the gun; native per-hand Interact and explicit Grab also work. */
    public static boolean grabDown(){
        var mc=net.minecraft.client.Minecraft.getInstance();
        if(mc.screen!=null||!VRHands.armed(mc.player))return false;
        boolean trigger=VRClient.freeHand()==InteractionHand.MAIN_HAND?mc.options.keyAttack.isDown():mc.options.keyUse.isDown();
        return VRClient.GRAB.isDown()||gripping||(VRHands.free(mc.player).isEmpty()&&trigger);
    }
    public static void install() {
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("vivecraft")) return;
        try {
            Class<?> held = Class.forName("org.vivecraft.api.client.HeldInteractModule");
            Object module = Proxy.newProxyInstance(held.getClassLoader(),new Class<?>[]{held},(proxy,method,args) -> {
                boolean off = args != null && args.length > 1 && args[1] == VRClient.freeHand();
                return switch (method.getName()) {
                    case "getId" -> ResourceLocation.fromNamespaceAndPath("tacz","jyvr_magazine");
                    case "getPriority" -> 100;
                    case "isActive" -> off && VRClient.canInteract(true);
                    case "onPress" -> { gripping = off && VRClient.canInteract(false); yield gripping; }
                    case "onHoldTick" -> { gripping = off && VRClient.canInteract(false); yield gripping; }
                    case "reset", "onRelease" -> { if (off) gripping = false; yield null; }
                    case "swingsArm" -> false;
                    case "toString" -> "JYVR magazine interaction";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.toString());
                };
            });
            Object support=Proxy.newProxyInstance(held.getClassLoader(),new Class<?>[]{held},(proxy,method,args)->{
                InteractionHand hand=args!=null&&args.length>1&&args[1] instanceof InteractionHand h?h:InteractionHand.OFF_HAND;
                return switch(method.getName()){
                    case "getId" -> ResourceLocation.fromNamespaceAndPath("tacz","jyvr_support");
                    case "getPriority" -> 90;
                    case "isActive" -> VRGunGeometry.canGrip(hand);
                    case "onPress", "onHoldTick" -> VRGunGeometry.nativeGrip(hand,true);
                    case "reset", "onRelease" -> {VRGunGeometry.nativeGrip(hand,false);yield null;}
                    case "swingsArm" -> false;
                    case "toString" -> "JYVR support grip";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy==args[0];
                    default -> throw new UnsupportedOperationException(method.toString());
                };
            });
            Consumer<Object> handler = event -> {
                try {
                    Class<?> moduleClass=Class.forName("org.vivecraft.api.client.InteractModule");
                    Object modules=Array.newInstance(moduleClass,2); Array.set(modules,0,module);Array.set(modules,1,support);
                    VivecraftAccess.call("org.vivecraft.api.client.event.VivecraftClientRegistrationEvent","registerInteractModules",event,
                        new Class<?>[]{modules.getClass()},modules);
                } catch (ReflectiveOperationException e) { VivecraftAccess.warn(e); }
            };
            String api="org.vivecraft.api.client.VRClientAPI";
            VivecraftAccess.call(api,"addClientRegistrationHandler",VivecraftAccess.call(api,"instance",null),
                new Class<?>[]{Consumer.class},handler);
        } catch (ReflectiveOperationException | LinkageError e) { VivecraftAccess.warn(e); }
    }
}
