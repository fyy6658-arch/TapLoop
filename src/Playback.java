package app.ying.taploop;

// Only a completed gesture in the current run advances the next tap.
final class Playback {
    int generation, next;
    boolean paused;
    void restore(int position,int size){
        paused=position>=0 && position<size;
        next=paused?position:0;
    }
    void start(){ generation++; paused=false; }
    void pause(){ generation++; paused=true; }
    void reset(){ generation++; paused=false; next=0; }
    boolean complete(int token,int sent,int size){
        if(token!=generation || paused || sent!=next || size<=0)return false;
        next=(sent+1)%size;
        return true;
    }
}
