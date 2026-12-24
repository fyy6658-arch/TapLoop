package app.ying.taploop;
import static app.ying.taploop.ToolbarRecovery.*;
import static app.ying.taploop.ToolbarRecovery.Action.*;
public class ToolbarRecoveryTest {
    public static void main(String[] args){
        assert decide(true,true,true,true,true,true,false)==READY;
        assert decide(true,true,false,true,true,true,false)==HIDE;
        for(int i=0;i<60;i++){
            assert decide(true,true,false,true,true,false,false)==HIDE;
            assert delay(i)>0 && delay(i)<=2500;
        }
        assert decide(true,true,true,true,true,false,false)==REVEAL;
        assert decide(true,true,true,true,false,false,false)==REBUILD;
        assert decide(true,true,true,true,false,false,true)==WAIT;
        assert decide(true,true,true,false,false,false,false)==CREATE;
        assert decide(true,true,false,false,false,false,false)==HIDE;
        assert decide(false,true,true,true,true,true,false)==REMOVE;
        for(boolean awake:new boolean[]{false,true})
            assert decide(true,false,awake,true,false,false,false)==REMOVE;
        System.out.println("Toolbar recovery checks passed");
    }
}
