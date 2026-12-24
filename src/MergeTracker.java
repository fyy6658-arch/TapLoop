package app.ying.taploop;

final class MergeTracker {
    enum Result { WAIT, RETRY, DRAG, EMPTY, LOST, UNCHANGED }
    Board candidate,previous;
    int lost,misses,settling,count,flips;
    boolean interrupted;
    int blockedA=-1,blockedB=-1,blockedC=-1,blockedD=-1;
    int cooldown,failures;
    void clear(){candidate=previous=null;}
    void dragged(Board b){previous=b;candidate=null;settling=0;interrupted=false;flips=0;}
    void rescan(){candidate=null;interrupted=true;}
    Result inspect(Board b){
        if(b.top<0){
            rescan();misses=0;
            return ++lost>=6?Result.LOST:Result.RETRY;
        }
        lost=0;
        if(previous!=null){
            Board old=previous;
            boolean first=b.changedAfter(old);
            boolean second=old.extraFrom<0 || b.changedAt(old,old.extraFrom,old.extraTo);
            if(!first || !second){
                if(++settling<3)return Result.RETRY;
                // Do not blindly repeat a missed drop. Reacquire from fresh frames.
                if(first)count++;
                if(second && old.extraFrom>=0)count++;
                if(++failures>=3)return Result.UNCHANGED;
                blockedA=first?-1:old.from;blockedB=old.to;
                blockedC=second?-1:old.extraFrom;blockedD=old.extraTo;
                cooldown=3;previous=null;candidate=null;
            }else{
                count+=old.extraFrom>=0?2:1;previous=null;failures=0;
                if(!interrupted && settling==0 && cooldown==0 && b.confirmIndependent(old)){
                    b.planExtra(old);
                    candidate=null;misses=0;return Result.DRAG;
                }
            }
        }
        if(cooldown>0){
            cooldown--;
            b.exclude(blockedA,blockedB);b.exclude(blockedC,blockedD);
            if(b.from<0){candidate=null;return Result.RETRY;}
        }
        if(b.from<0){
            candidate=null;
            return ++misses>=4?Result.EMPTY:Result.RETRY;
        }
        misses=0;
        if(b.confirm(candidate)){
            if(cooldown==0 && failures==0)b.planExtra(candidate);
            candidate=null;flips=0;return Result.DRAG;
        }
        boolean first=candidate==null;
        if(!first && ++flips>=5){
            // A continually changing highest-ranked pair must not starve steady pairs.
            if(b.confirmIndependent(candidate)){candidate=null;flips=0;return Result.DRAG;}
            flips=0;
        }
        candidate=b;
        return first?Result.WAIT:Result.RETRY;
    }
}
