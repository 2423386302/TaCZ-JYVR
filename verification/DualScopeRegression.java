import com.tacz.guns.compat.jyvr.ScopeSceneFrame;
public class DualScopeRegression {
    static int checks;
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        check(ScopeSceneFrame.hand("LEFT")==-1&&ScopeSceneFrame.hand("RIGHT")==-1,"headset eyes are not scopes");
        for(int main=0;main<2;main++)for(int off=0;off<2;off++)for(int first=0;first<2;first++){
            ScopeSceneFrame.begin();
            check(ScopeSceneFrame.texture(0)==-1&&ScopeSceneFrame.texture(1)==-1,"no stale frame after drop/swap");
            int[] enabled={main,off};
            for(int j=0;j<2;j++){
                int hand=(j+first)%2;
                check(ScopeSceneFrame.hand(ScopeSceneFrame.pass(hand))==hand,"camera/pass/texture use the same logical hand");
                if(enabled[hand]!=0)ScopeSceneFrame.complete(hand,900+hand);
            }
            check(ScopeSceneFrame.texture(0)==(main==1?900:-1),"main texture independent");
            check(ScopeSceneFrame.texture(1)==(off==1?901:-1),"off-only scope works without main");
        }
        ScopeSceneFrame.complete(1,0);check(ScopeSceneFrame.texture(1)==-1,"invalid texture is not published");
        System.out.println("PASS DualScopeRegression: "+checks+" assertions; both hands, off-only, either pass order and fresh-frame publication");
    }
}
