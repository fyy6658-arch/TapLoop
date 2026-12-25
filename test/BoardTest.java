package app.ying.taploop;
import java.util.Arrays;
public final class BoardTest {
    static void tile(int[] a,int i,int color){
        for(int y=-29;y<=29;y++)for(int x=-29;x<=29;x++)
            a[(534+96*(i/7)+y)*Board.W+Board.x(i)+x]=color==0?0xeacbab:
                (x*x+y*y<800?((x+y)%13==0?0xffffff:color):0xeacbab);
    }
    public static void main(String[] args){
        int[] a=new int[Board.W*1536];
        assert new Board(a).top<0;
        Arrays.fill(a,0xeacbab);
        assert new Board(a).top<0;
        Arrays.fill(a,479*713,480*713,0x5b4a3c);
        Arrays.fill(a,1369*713,1370*713,0x795e3d);
        assert new Board(a).from<0;
        int[] distant=a.clone();
        tile(distant,0,0x1d94ee);tile(distant,56,0x1d94ee);
        tile(distant,6,0xeb2145);tile(distant,62,0xeb2145);
        Board far=new Board(distant.clone());
        MergeTracker two=new MergeTracker();
        assert two.inspect(far)==MergeTracker.Result.WAIT;
        Board stable=new Board(distant.clone(),far);
        assert two.inspect(stable)==MergeTracker.Result.DRAG;
        assert stable.from==0 && stable.to==56 && stable.extraFrom==6 && stable.extraTo==62;
        MergeTracker reselect=new MergeTracker();
        assert reselect.inspect(far)==MergeTracker.Result.WAIT;
        tile(distant,0,0);
        Board changed=new Board(distant.clone(),far);
        assert !changed.unchanged[0] && changed.unchanged[56] && !changed.paired[0][56];
        assert reselect.inspect(changed)==MergeTracker.Result.DRAG && changed.from==6 && changed.to==62;
        tile(distant,62,0);
        Board removed=new Board(distant.clone(),changed);
        assert !removed.unchanged[62] && removed.from<0;
        tile(a,8,0x1d94ee);tile(a,37,0x1d94ee);tile(a,17,0xeb2145);
        Board b=new Board(a.clone());
        assert b.from==8 && b.to==37;
        assert b.samePair(new Board(a));
        assert !b.changedAfter(new Board(a));
        MergeTracker tracker=new MergeTracker();
        int[] other=a.clone();
        tile(other,8,0);tile(other,37,0);tile(other,21,0xeb2145);
        for(int n=0;n<20;n++){
            assert tracker.inspect(new Board(n%2==0?other:a))!=MergeTracker.Result.DRAG;
        }
        int[] bounce=a.clone();
        for(int i:new int[]{8,37})for(int x=-32;x<=32;x++)for(int y=-32;y<=32;y++){
            int k=(b.y(i)+y)*713+Board.x(i)+x;
            bounce[k]=a[k-6*713];
        }
        assert tracker.inspect(new Board(bounce))==MergeTracker.Result.DRAG;
        tracker.dragged(b);
        assert tracker.inspect(b)==MergeTracker.Result.RETRY;
        assert tracker.inspect(new Board(new int[a.length]))==MergeTracker.Result.RETRY;
        MergeTracker stuck=new MergeTracker();
        stuck.dragged(b);
        for(int n=0;n<5;n++)assert stuck.inspect(new Board(a.clone()))==MergeTracker.Result.RETRY;
        assert stuck.inspect(new Board(a.clone()))==MergeTracker.Result.WAIT;
        assert stuck.inspect(new Board(a.clone()))==MergeTracker.Result.DRAG;
        for(int w:new int[]{713,1080,1260,1440}){
            int h=Math.round(1536f*w/713);
            for(int i=0;i<Board.N;i++){
                assert Math.abs(b.screenX(i,w)*713f/w-Board.x(i))<1;
                assert Math.abs(b.screenY(i,h)*1536f/h-b.y(i))<1;
            }
        }
        tile(a,8,0);tile(a,37,0x27bd45);
        Board done=new Board(a);
        assert done.from<0 && done.changedAfter(b);
        for(int n=0;n<3;n++)assert tracker.inspect(done)==MergeTracker.Result.RETRY;
        assert tracker.inspect(done)==MergeTracker.Result.EMPTY && tracker.count==1;
        tile(a,58,0x27bd45);
        Board unlocked=new Board(a.clone());
        assert unlocked.from==37 && unlocked.to==58;
        assert unlocked.confirm(new Board(a.clone()));
        int[] locked=a.clone();
        for(int y=24;y<44;y++)for(int x=-40;x<=40;x++)
            locked[(unlocked.y(58)+y)*713+Board.x(58)+x]=0xb99574;
        Board sealed=new Board(locked);
        assert !sealed.open[58] && sealed.from<0;
        assert !sealed.confirm(unlocked);
        assert new Board(a.clone()).open[58];
        int[] jump=a.clone();
        for(int v=-39;v<40;v++)for(int u=-36;u<36;u++){
            int k=(unlocked.y(58)+v)*713+Board.x(58)+u;
            jump[k]=a[k-9*713];
            if(u*u+v*v<50)jump[k]=0xffffff;
        }
        Board detailed=new Board(jump);
        assert detailed.distance(37,58)>=17;
        assert detailed.paired[37][58];
        int[] missed=a.clone();
        tile(missed,37,0x1d94ee);tile(missed,9,0x1d94ee);
        assert !new Board(missed).changedAfter(b);
        int[] multi=a.clone();
        tile(multi,58,0);tile(multi,37,0);
        tile(multi,2,0x1d94ee);tile(multi,3,0x1d94ee);
        tile(multi,21,0xeb2145);
        tile(multi,32,0x27bd45);tile(multi,41,0x27bd45);
        MergeTracker chain=new MergeTracker();
        assert chain.inspect(new Board(multi.clone()))==MergeTracker.Result.WAIT;
        Board first=new Board(multi.clone());
        assert chain.inspect(first)==MergeTracker.Result.DRAG && first.from==2 && first.to==3;
        assert first.extraFrom==17 && first.extraTo==21;
        MergeTracker batch=new MergeTracker();
        batch.dragged(first);
        int[] both=multi.clone();
        tile(both,2,0);tile(both,3,0xeb2145);
        tile(both,17,0);tile(both,21,0x1d94ee);
        Board next=new Board(both);
        assert batch.inspect(next)==MergeTracker.Result.DRAG;
        assert batch.count==2 && next.from==32 && next.to==41;
        MergeTracker partial=new MergeTracker();
        partial.dragged(first);
        int[] one=multi.clone();
        tile(one,2,0);tile(one,3,0xbd30b0);
        assert partial.inspect(new Board(one))==MergeTracker.Result.RETRY;
        assert partial.inspect(new Board(one))==MergeTracker.Result.RETRY;
        assert partial.inspect(new Board(one))==MergeTracker.Result.WAIT;
        Board fallback=new Board(one);
        assert partial.inspect(fallback)==MergeTracker.Result.DRAG;
        assert fallback.from==32 && fallback.to==41 && partial.count==1;
        first.extraFrom=first.extraTo=-1;
        chain.dragged(first);
        tile(multi,2,0);tile(multi,3,0xeb2145);
        Board second=new Board(multi.clone());
        assert chain.inspect(second)==MergeTracker.Result.DRAG && second.from==17 && second.to==21;
        second.extraFrom=second.extraTo=-1;
        chain.dragged(second);
        tile(multi,17,0);tile(multi,21,0x1d94ee);
        Board third=new Board(multi.clone());
        assert chain.inspect(third)==MergeTracker.Result.DRAG && third.from==32 && third.to==41;
        chain.dragged(third);
        tile(multi,32,0);tile(multi,41,0x1d94ee);
        assert chain.inspect(new Board(multi.clone()))==MergeTracker.Result.WAIT;
        assert chain.inspect(new Board(multi.clone()))==MergeTracker.Result.DRAG;
        MergeTracker shaky=new MergeTracker();
        shaky.dragged(first);
        assert shaky.inspect(first)==MergeTracker.Result.RETRY;
        assert shaky.inspect(second)==MergeTracker.Result.WAIT;
        System.out.println("Board checks passed");
    }
}
