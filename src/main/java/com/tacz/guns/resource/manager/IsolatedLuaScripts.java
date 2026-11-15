package com.tacz.guns.resource.manager;

import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.OneArgFunction;
import java.util.Map;

/** Private module graph, not a shallow table copy with shared closures/upvalues. */
public final class IsolatedLuaScripts {
    private IsolatedLuaScripts() {}
    public static LuaTable load(Globals globals, Map<String, String> sources, String entry) {
        LuaValue preload = globals.get("package").get("preload");
        sources.forEach((moduleName, sourceText) -> preload.set(moduleName, new OneArgFunction() {
            @Override public LuaValue call(LuaValue module) {
                return globals.load(sourceText, moduleName).call();
            }
        }));
        return globals.get("require").call(entry).checktable();
    }
}
