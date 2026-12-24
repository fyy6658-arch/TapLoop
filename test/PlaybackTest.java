package app.ying.taploop;
public class PlaybackTest {
    public static void main(String[] args){
        Playback p=new Playback();
        for(int size:new int[]{1,3,1000}){
            p.reset();
            for(int i=0;i<2000;i++){
                p.start();
                int token=p.generation;
                assert p.next==i%size;
                assert p.complete(token,p.next,size);
                p.pause();
                assert !p.complete(token,p.next,size);
                assert p.paused && p.next==(i+1)%size;
                if(i%2==0){
                    int saved=p.next;
                    p=new Playback();
                    p.restore(saved,size);
                    assert p.paused && p.next==saved;
                }
                p.start();
                int interrupted=p.generation;
                p.pause();
                p.start();
                assert !p.complete(interrupted,p.next,size);
                assert p.next==(i+1)%size;
                p.pause();
            }
        }
        p.restore(99,3);
        assert !p.paused && p.next==0;
        p.reset();
        assert !p.paused && p.next==0;
        System.out.println("Playback checks passed");
    }
}
