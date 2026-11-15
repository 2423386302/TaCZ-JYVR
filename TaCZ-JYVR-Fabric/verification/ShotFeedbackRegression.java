import com.tacz.guns.compat.jyvr.*;
public class ShotFeedbackRegression {
    static int checks;
    static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    static float trigger(OffhandTrigger t,boolean down,boolean auto,boolean ready,String charge){
        return t.update(down,auto,ready,charge,.25f,.1f,1,.5f,.25f,true);
    }
    public static void main(String[] args){
        for(String type:new String[]{"pistol","smg","rifle","mg","sniper","shotgun","rpg","unknown"}){
            var p=RecoilProfile.of(type);
            check(p.envelope(-1)==0&&p.envelope(Float.NaN)==0,"invalid time");
            check(p.envelope(0)==0&&p.envelope(p.duration())==0&&p.envelope(10)==0,"settles completely");
            check(p.envelope(.008f)>.8f,"fast shot response");
            check(p.blurEnvelope(0)==1&&p.blurEnvelope(.03f)==1,"blur visible on the first frame");
            check(p.blurEnvelope(p.duration()+.1f)==0,"blur clears after shot");
            float previous=1;
            for(float t=.008f;t<p.duration();t+=.001f){float a=p.envelope(t);check(a>=0&&a<=previous,"smooth bounded decay");previous=a;}
            check(p.kick()>.022f&&p.pitch()>.058f,"stronger than old maximum");
        }
        check(RecoilProfile.of("sniper").blur()>RecoilProfile.of("rifle").blur(),"sniper blur");
        check(RecoilProfile.of("rifle").blur()>RecoilProfile.of("smg").blur(),"smg blur");
        for(float travel:new float[]{.035f,.055f,.075f}){
            var g=new RackGesture();
            check(!g.update(travel*.2f,0,travel,true,false)&&!g.consumeOpened(),"tiny touch cannot eject");
            check(!g.update(travel*.4f,0,travel,true,false)&&g.consumeOpened(),"opening ejects before rear/closing");
            check(!g.consumeOpened(),"opening consumed once");
            g.update(travel*.5f,0,travel,true,true);check(!g.consumeOpened(),"release cannot duplicate case");
            g.update(travel,0,travel,true,false);check(!g.consumeOpened(),"rear stop cannot duplicate case");
            check(g.update(0,0,travel,true,false)&&!g.consumeOpened(),"closing chambers without ejection");
            g.reset();g.update(travel,.2f,travel,true,false);check(!g.consumeOpened(),"sideways pull rejected");
        }
        var left=new OffhandTrigger();var right=new OffhandTrigger();
        check(trigger(left,true,false,true,null)==0,"left semi fires");
        check(trigger(left,true,false,true,null)<0,"held semi latches");
        check(trigger(right,true,false,true,null)==0,"other hand independent");
        trigger(left,false,false,true,null);check(trigger(left,true,false,false,null)<0,"cooldown enforced");
        check(trigger(left,true,false,true,null)==0,"waiting trigger fires after cooldown");
        left.reset();for(int i=0;i<5;i++)check(trigger(left,true,true,true,null)==0,"automatic repeats");
        left.reset();check(trigger(left,true,false,true,"HOLD")<0,"hold starts");
        check(left.charging()&&left.progress()==.25f,"offhand animation sees its own charging state");
        check(trigger(left,true,false,true,"HOLD")<0,"hold charges");
        check(trigger(left,false,false,true,"HOLD")==.5f,"hold fires on release");
        check(!left.charging()&&left.progress()==0,"released charge animation clears");
        check(trigger(left,false,false,true,"HOLD")<0,"release cannot repeat");
        left.reset();for(int i=0;i<3;i++)check(trigger(left,true,false,true,"AUTO")<0,"auto charge waits");
        check(trigger(left,true,false,true,"AUTO")==1,"auto fires at full charge");
        check(trigger(left,true,false,true,"AUTO")<0,"charged semi latches");
        left.reset();trigger(left,true,false,true,"DELAY");trigger(left,false,false,true,"DELAY");trigger(left,false,false,true,"DELAY");
        check(trigger(left,false,false,true,"DELAY")==1,"delay finishes after release");
        check(trigger(left,false,false,true,"DELAY")<0,"delay reset");
        left.reset();check(!left.charging()&&left.progress()==0,"swap/logout clears charge visuals");
        System.out.println("PASS ShotFeedbackRegression: "+checks+" assertions (recoil, early ejection, independent triggers and charge modes)");
    }
}
