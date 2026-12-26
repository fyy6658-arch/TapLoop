package app.ying.taploop;

final class MergeTracker {
    enum Result { WAIT, RETRY, DRAG, EMPTY, LOST, UNCHANGED }
    final Board.Book book;
    MergeTracker(){this(new Board.Book());}
    MergeTracker(Board.Book book){this.book=book;}
    Board candidate,previous;
    int lost,misses,settling,count;
    boolean interrupted;
    final int[] blockedFrom=new int[Board.LIMIT],blockedTo=new int[Board.LIMIT];
    int blocked;
    static int slowerInterval(int ms){return Math.min(1000,ms+170);}
    static int travel(int gap){return 55+(gap-1)*50/7;}
    int cooldown,failures;
    void clear(){candidate=previous=null;}
    void dragged(Board b){previous=b;candidate=null;settling=0;interrupted=false;}
    void rescan(){candidate=null;interrupted=true;}
    Result inspect(Board b){
        if(b.top<0){
            rescan();misses=0;
            return ++lost>=6?Result.LOST:Result.RETRY;
        }
        lost=0;
        if(previous!=null){
            Board old=previous;
            int changed=0;
            for(int k=0;k<old.batch;k++){
                if(b.changedAt(old,old.source(k),old.target(k)))changed++;
            }
            boolean ready=b!=old && !interrupted && settling==0 && cooldown==0 && b.confirmIndependent(old);
            if(changed<old.batch){
                // Give animations time only if no independent confirmed move is ready.
                if(!ready && ++settling<3)return Result.RETRY;
                blocked=0;
                for(int k=0;k<old.batch;k++){
                    int i=old.source(k),j=old.target(k);
                    if(!b.changedAt(old,i,j)){
                        blockedFrom[blocked]=i;blockedTo[blocked++]=j;
                    }
                }
                cooldown=3;
                if(changed>0)failures=0;
                if(++failures>=3 && !ready)return Result.UNCHANGED;
            }else failures=0;
            Board.Preview plan=old.preview;
            if(!interrupted && changed>0 && plan!=null){
                for(int k=0;k<old.batch;k++){
                    int i=old.source(k),j=old.target(k);
                    if(plan.icons[k]!=null && b.ink[i]<80 && b.open[j] && !b.timed[j] &&
                        b.changedAt(old,i,j))book.learn(plan.icons[k]);
                }
            }
            count+=changed;previous=null;candidate=null;
            if(ready){
                if(cooldown==0)b.planExtra(old,true);
                misses=0;return Result.DRAG;
            }
        }
        if(cooldown>0){
            cooldown--;
            for(int k=0;k<blocked;k++)b.exclude(blockedFrom[k],blockedTo[k]);
            if(b.from<0){candidate=null;return Result.RETRY;}
        }
        if(b.from<0){
            candidate=null;
            return ++misses>=4?Result.EMPTY:Result.RETRY;
        }
        misses=0;
        if(b.confirm(candidate) || b.confirmIndependent(candidate)){
            if(cooldown==0 && failures==0)b.planExtra(candidate,false);
            candidate=null;return Result.DRAG;
        }
        boolean first=candidate==null;
        candidate=b;
        return first?Result.WAIT:Result.RETRY;
    }
}
