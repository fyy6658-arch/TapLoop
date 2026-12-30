package app.ying.taploop;
import java.util.Arrays;
public final class BoardTest {
    static void tile(int[] a,int i,int color){
        for(int y=-29;y<=29;y++)for(int x=-29;x<=29;x++)
            a[(534+96*(i/7)+y)*Board.W+Board.x(i)+x]=color==0?0xeacbab:
                (x*x+y*y<800?((x+y)%13==0?0xffffff:color):0xeacbab);
    }
    static void checkProtection(int[] empty){
        int[] cells=empty.clone();
        tile(cells,8,0x1d94ee);tile(cells,51,0x1d94ee);
        Board original=new Board(cells);
        assert original.paired[8][51];
        int[] order=cells.clone(),wrapped=cells.clone();
        for(int y=-47;y<=47;y++)for(int x=-47;x<=47;x++){
            int k=(original.y(8)+y)*Board.W+Board.x(8)+x;
            if(x>=0 && ((x<=18 && Math.abs(y-x-19)<=6) ||
                (x>=18 && Math.abs(y+x*3/4-51)<=6)))order[k]=0x73d7a5;
            if(x*x+y*y>38*38 && x*x+y*y<45*45)wrapped[k]=0x8dedff;
        }
        Board marked=new Board(order,original),bubble=new Board(wrapped,original);
        assert marked.reserved[8] && !marked.open[8] && !marked.paired[8][51];
        assert !marked.confirm(original) && new Board(order,marked).reserved[8];
        assert new Board(cells,marked).paired[8][51];
        assert bubble.bubble[8] && !bubble.open[8] && bubble.from<0;
        BubbleFlow flow=new BubbleFlow();
        assert flow.inspect(bubble)==BubbleFlow.Result.WAIT;
        assert flow.inspect(bubble)==BubbleFlow.Result.TAP && flow.id==8;
        for(int i=0;i<4;i++)assert flow.inspect(bubble)==BubbleFlow.Result.WAIT;
        assert flow.inspect(bubble)==BubbleFlow.Result.STOP;
        assert BubbleFlow.confirmRow(original)<0;
        BubbleFlow none=new BubbleFlow();
        assert none.inspect(marked)==BubbleFlow.Result.WAIT;
        assert none.inspect(marked)==BubbleFlow.Result.DONE;
    }
    public static void main(String[] args){
        int[] a=new int[Board.W*1536];
        assert new Board(a).top<0;
        Arrays.fill(a,0xeacbab);
        assert new Board(a).top<0;
        Arrays.fill(a,479*713,480*713,0x5b4a3c);
        Arrays.fill(a,1369*713,1370*713,0x795e3d);
        assert new Board(a).from<0;
        checkProtection(a);
        for(int end:new int[]{3,4,5,6,21,28,35,42,49,56,24,32,40,48,62}){
            int[] grid=a.clone();
            tile(grid,0,0x1d94ee);tile(grid,end,0x1d94ee);
            Board scan=new Board(grid);
            assert scan.from==0 && scan.to==end && new Board(grid,scan).confirm(scan):end;
        }
        // Detailed matching icons four rows and columns apart, shifted (-1,+1).
        int[] icons=a.clone();
        java.util.Random pattern=new java.util.Random(19);
        for(int y=-28;y<=28;y++)for(int x=-28;x<=28;x++){
            if(x*x+y*y>740)continue;
            int color=pattern.nextBoolean()?0x218bec:0xffbd18;
            icons[(726+y)*Board.W+Board.x(19)+x]=color;
            icons[(1110+y+1)*Board.W+Board.x(43)+x-1]=color;
        }
        Board offset=new Board(icons);
        assert offset.distance(19,43)>=17 && offset.aligned(19,43,false)>=18;
        assert offset.from==19 && offset.to==43;
        MergeTracker earrings=new MergeTracker();
        assert earrings.inspect(offset)==MergeTracker.Result.WAIT;
        assert earrings.inspect(new Board(icons,offset))==MergeTracker.Result.DRAG;
        offset.preview=new Board.Preview(offset,1);
        assert offset.nextDelay()==130;
        MergeTracker failed=new MergeTracker();
        failed.dragged(offset);
        assert failed.inspect(new Board(icons))==MergeTracker.Result.RETRY;
        assert failed.book.entries.length==0;
        earrings.dragged(offset);
        int[] upgraded=a.clone();
        tile(upgraded,43,0x27bd45);
        assert earrings.inspect(new Board(upgraded))==MergeTracker.Result.RETRY;
        assert earrings.book.entries.length==1;
        int[] animated=a.clone();
        for(int id:new int[]{19,43})for(int y=-32;y<=32;y++)for(int x=-32;x<=32;x++){
            int k=(534+96*(id/7)+y)*Board.W+Board.x(id)+x;
            animated[k]=icons[k+(id==19?3:-3)*Board.W];
        }
        Board retry=new Board(animated);
        assert !retry.paired[19][43];
        retry.assist(earrings.book);
        assert retry.paired[19][43];
        MergeTracker again=new MergeTracker(earrings.book);
        assert again.inspect(retry)==MergeTracker.Result.WAIT;
        Board verified=new Board(animated,retry);
        verified.assist(again.book);
        assert again.inspect(verified)==MergeTracker.Result.DRAG;
        Board lockedIcon=new Board(animated);
        lockedIcon.open[43]=false;
        lockedIcon.assist(again.book);
        assert lockedIcon.from<0;
        int[] distant=a.clone();
        tile(distant,0,0x1d94ee);tile(distant,56,0x1d94ee);
        tile(distant,6,0xeb2145);tile(distant,62,0xeb2145);
        Board far=new Board(distant.clone());
        MergeTracker two=new MergeTracker();
        assert two.inspect(far)==MergeTracker.Result.WAIT;
        Board stable=new Board(distant.clone(),far);
        assert two.inspect(stable)==MergeTracker.Result.DRAG;
        assert stable.from==0 && stable.to==56 && stable.source(1)==6 && stable.target(1)==62;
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
        int[] mixed=jump.clone();
        tile(mixed,0,0x1d94ee);tile(mixed,1,0x1d94ee);
        Board mix=new Board(mixed);
        assert mix.paired[0][1] && mix.paired[37][58]:"easy pair hides bouncing pair";
        assert new Board(mixed,mix).confirmIndependent(mix);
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
        assert first.source(1)==17 && first.target(1)==21;
        assert first.batch==3 && first.source(2)==32 && first.target(2)==41;
        int[] four=multi.clone();
        tile(four,56,0xbd30b0);tile(four,62,0xbd30b0);
        Board all=new Board(four);
        all.planExtra(new Board(four),false);
        assert all.batch==4 && all.used(56) && all.used(62);
        MergeTracker full=new MergeTracker();
        full.dragged(all);
        int[] finished=four.clone();
        for(int k=0;k<4;k++){
            tile(finished,all.source(k),0);
            tile(finished,all.target(k),0x211830);
        }
        assert full.inspect(new Board(finished))==MergeTracker.Result.WAIT && full.count==4;
        assert MergeTracker.slowerInterval(350)==520 && MergeTracker.slowerInterval(990)==1000;
        assert MergeTracker.travel(1)==55 && MergeTracker.travel(8)==105;
        first.batch=2; // Simulate stopping before the third gesture.
        first.preview=new Board.Preview(first,2);
        assert first.nextDelay()==65 && first.preview.a==32 && first.preview.b==41;
        int[] vanished=multi.clone();
        tile(vanished,32,0);
        assert !new Board(vanished).confirmIndependent(first);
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
        Board fallback=new Board(one);
        assert partial.inspect(fallback)==MergeTracker.Result.DRAG;
        assert fallback.from==32 && fallback.to==41 && partial.count==1;
        first.batch=1;
        chain.dragged(first);
        tile(multi,2,0);tile(multi,3,0xeb2145);
        Board second=new Board(multi.clone());
        assert chain.inspect(second)==MergeTracker.Result.DRAG && second.from==17 && second.to==21;
        second.batch=1;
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
