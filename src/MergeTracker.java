package app.ying.taploop;

// Keep at most two prior frames. Retries never dispatch a gesture on their own.
final class MergeTracker {
    enum Result { WAIT, RETRY, DRAG, EMPTY, LOST, UNCHANGED }
    Board candidate,previous;
    int lost,misses,settling,count;
    boolean interrupted;
    void clear(){candidate=previous=null;}
    void dragged(Board b){previous=b;candidate=null;settling=0;interrupted=false;}
    Result inspect(Board b){
        if(b.top<0){
            candidate=null;misses=0;interrupted=true;
            return ++lost>=6?Result.LOST:Result.RETRY;
        }
        lost=0;
        if(previous!=null){
            if(!b.changedAfter(previous)){
                return ++settling>=5?Result.UNCHANGED:Result.RETRY;
            }
            boolean ready=!interrupted && settling==0 && b.confirmIndependent(previous);
            previous=null;count++;
            if(ready){candidate=null;misses=0;return Result.DRAG;}
        }
        if(b.from<0){
            candidate=null;
            return ++misses>=4?Result.EMPTY:Result.RETRY;
        }
        misses=0;
        if(b.confirm(candidate)){
            candidate=null;
            return Result.DRAG;
        }
        boolean first=candidate==null;
        candidate=b;
        return first?Result.WAIT:Result.RETRY;
    }
}
