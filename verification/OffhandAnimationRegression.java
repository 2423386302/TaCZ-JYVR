import com.tacz.guns.resource.manager.IsolatedLuaScripts;
import com.tacz.guns.client.animation.statemachine.GunAnimationConstant;
import org.luaj.vm2.*;
import org.luaj.vm2.lib.jse.JsePlatform;
import java.nio.file.*;
import java.util.*;

/** Runs the shipped gun scripts, with a recording animation context instead of Minecraft/GL. */
public class OffhandAnimationRegression {
    static int checks;
    static void check(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
    static Globals environment()throws Exception{
        Globals g=JsePlatform.standardGlobals();
        for(var f:GunAnimationConstant.class.getFields())g.set(f.getName(),LuaValue.valueOf((String)f.get(null)));
        g.set("LOOP",0);g.set("PLAY_ONCE_STOP",1);g.set("PLAY_ONCE_HOLD",2);
        return g;
    }
    static LuaTable context(Globals g,LuaTable script){
        g.set("subject",script);
        return g.load("""
            local c={ammo=1,chamber=true,tracks={},subject=subject}
            function c:hasBulletInBarrel() return self.chamber end
            function c:getAmmoCount() return self.ammo end
            function c:ensureTrackLineSize(n) end
            function c:ensureTracksAmount(line,n) end
            function c:getTrack(line,n) return line*100+n end
            function c:findIdleTrack(line,holding) return line*100+99 end
            function c:runAnimation(name,track,blend,mode,transition) self.tracks[track]=name end
            function c:stopAnimation(track) self.tracks[track]=nil end
            function c:trigger(input)
                local next=self.state.transition(self.subject,self,input)
                if next then
                    if self.state.exit then self.state.exit(self.subject,self) end
                    self.state=next
                    if next.entry then next.entry(self.subject,self) end
                end
            end
            subject:initialize(c)
            c.state=subject.bolt_caught_states.normal
            function c:update() self.state.update(self.subject,self) end
            function c:caught()
                return self.tracks[self:getTrack(self.subject.STATIC_TRACK_LINE,self.subject.BOLT_CAUGHT_TRACK)]=='static_bolt_caught'
            end
            return c
            """).call().checktable();
    }
    static void update(LuaTable c){c.get("update").call(c);}
    static boolean caught(LuaTable c){return c.get("caught").call(c).toboolean();}
    public static void main(String[] args)throws Exception{
        Map<String,String> sources=new HashMap<>();
        try(var files=Files.walk(Path.of(args[0]))){
            for(var file:files.filter(p->p.toString().endsWith(".lua")).toList())
                sources.put("tacz_"+Path.of(args[0]).relativize(file).toString().replace('\\','/').replace(".lua",""),Files.readString(file));
        }
        for(String entry:List.of("tacz_default_state_machine","tacz_deagle_state_machine")){
            Globals left=environment(),right=environment();
            LuaTable a=IsolatedLuaScripts.load(left,sources,entry),b=IsolatedLuaScripts.load(right,sources,entry);
            check(a!=b,"separate exported module");
            check(a.get("main_track_states")!=b.get("main_track_states"),"separate inherited state tables");
            LuaTable ca=context(left,a),cb=context(right,b);
            update(ca);update(cb);check(!caught(ca)&&!caught(cb),"loaded guns remain closed");
            ca.set("ammo",0);update(ca);check(!caught(ca),"last chambered round is still loaded");
            ca.set("chamber",LuaValue.FALSE);update(ca);check(caught(ca),"empty offhand locks slide open");
            update(cb);check(!caught(cb),"main hand unaffected by empty offhand");
            ca.set("ammo",5);update(ca);check(!caught(ca),"refilled gun leaves bolt-caught state");
            ca.set("ammo",0);update(ca);check(caught(ca),"second empty cycle works");
            a.get("movement_track_states").get("run").set("mode",123);
            b.get("initialize").call(b,cb);
            check(a.get("movement_track_states").get("run").get("mode").toint()==123,"initializing other hand does not reset active movement");
            a.get("main_track_states").get("final").set("isfinal",66);
            check(b.get("main_track_states").get("final").get("isfinal").toint()!=66,"draw/putaway state isolated");
            a.get("gun_kick_state").get("transition").call(a,ca,LuaValue.valueOf("shoot"));
            check(ca.get("tracks").get(199).tojstring().equals("shoot"),"offhand receives authored shot animation");
            check(cb.get("tracks").get(199).isnil(),"main hand does not receive offhand shot");
        }
        // Table cloning alone misses local upvalues and required modules. Exercise both.
        var mutable=Map.of("dependency","local n=0; return {next=function() n=n+1; return n end}",
            "entry","local dep=require('dependency'); return {next=dep.next}");
        var a=IsolatedLuaScripts.load(environment(),mutable,"entry");
        var b=IsolatedLuaScripts.load(environment(),mutable,"entry");
        check(a.get("next").call().toint()==1&&a.get("next").call().toint()==2,"one runtime retains state");
        check(b.get("next").call().toint()==1,"closure upvalues isolated across hands");
        System.out.println("PASS OffhandAnimationRegression: "+checks+" assertions; real Deagle/default Lua, empty/refill cycles, shot tracks and closure isolation");
    }
}
