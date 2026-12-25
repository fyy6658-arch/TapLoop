package app.ying.taploop;

// Two pixel arrays reused between frames. An array is only handed out again
// while no retained Board still points at it, so older frames stay readable.
final class BufferPool {
    int[] first,second;
    Board ownerFirst,ownerSecond;

    static boolean held(Board owner,Board[] live){
        if(owner==null)return false;
        for(Board b:live)if(b==owner)return true;
        return false;
    }
    void swap(){
        int[] data=first;first=second;second=data;
        Board owner=ownerFirst;ownerFirst=ownerSecond;ownerSecond=owner;
    }
    // Called on the single worker thread. Every Board the main thread still
    // holds is listed in live.
    int[] acquire(int length,Board... live){
        if(first==null || first.length!=length){first=new int[length];ownerFirst=null;}
        if(second==null || second.length!=length){second=new int[length];ownerSecond=null;}
        if(held(ownerFirst,live))swap();
        if(held(ownerFirst,live)){first=new int[length];ownerFirst=null;}
        return first;
    }
    void owned(int[] data,Board board){
        if(data==first)ownerFirst=board;
        else if(data==second)ownerSecond=board;
    }
    void clear(){first=second=null;ownerFirst=ownerSecond=null;}
}
