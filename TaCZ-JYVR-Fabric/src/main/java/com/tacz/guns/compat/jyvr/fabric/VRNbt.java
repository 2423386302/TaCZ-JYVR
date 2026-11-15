package com.tacz.guns.compat.jyvr.fabric;
import net.minecraft.nbt.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import java.util.UUID;
/** Compatibility view whose top-level mutations write a fresh CUSTOM_DATA component. */
public final class VRNbt {
    public static boolean has(ItemStack stack) {return stack.has(DataComponents.CUSTOM_DATA);}
    public static CompoundTag get(ItemStack stack) {return new Writable(stack);}
    public static ItemStack load(CompoundTag tag) {return ItemStack.parseOptional(cn.sh1rocu.tacz.TaCZFabric.VANILLA_ACCESS,tag);}
    public static Tag save(ItemStack stack) {return stack.save(cn.sh1rocu.tacz.TaCZFabric.VANILLA_ACCESS);}
    private static final class Writable extends CompoundTag {
        private final ItemStack stack;
        Writable(ItemStack stack) {
            super(new java.util.HashMap<>(stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getAllKeys().stream().collect(java.util.stream.Collectors.toMap(k->k,k->stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().get(k)))));
            this.stack=stack;
        }
        private void commit() {if(stack!=null&&!stack.isEmpty())stack.set(DataComponents.CUSTOM_DATA,CustomData.of(this));}
        @Override public Tag put(String key,Tag value) {var old=super.put(key,value);commit();return old;}
        @Override public void remove(String key) {super.remove(key);commit();}
        @Override public void putByte(String k,byte v) {super.putByte(k,v);commit();}
        @Override public void putShort(String k,short v) {super.putShort(k,v);commit();}
        @Override public void putInt(String k,int v) {super.putInt(k,v);commit();}
        @Override public void putLong(String k,long v) {super.putLong(k,v);commit();}
        @Override public void putFloat(String k,float v) {super.putFloat(k,v);commit();}
        @Override public void putDouble(String k,double v) {super.putDouble(k,v);commit();}
        @Override public void putString(String k,String v) {super.putString(k,v);commit();}
        @Override public void putBoolean(String k,boolean v) {super.putBoolean(k,v);commit();}
        @Override public void putUUID(String k,UUID v) {super.putUUID(k,v);commit();}
        @Override public void putIntArray(String k,int[] v) {super.putIntArray(k,v);commit();}
        @Override public void putLongArray(String k,long[] v) {super.putLongArray(k,v);commit();}
        @Override public void putByteArray(String k,byte[] v) {super.putByteArray(k,v);commit();}
    }
}
