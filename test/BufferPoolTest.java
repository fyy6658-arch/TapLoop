package app.ying.taploop;
public class BufferPoolTest {
    static Board board(){
        return new Board(new int[Board.W*1536]);
    }
    public static void main(String[] args){
        BufferPool pool=new BufferPool();
        Board a=board(),b=board(),c=board();
        int[] one=pool.acquire(1000,a);
        assert one.length==1000;
        pool.owned(one,a);
        int[] two=pool.acquire(1000,a);
        assert two!=one && two.length==1000;
        pool.owned(two,b);
        int[] back=pool.acquire(1000,b);
        assert back==one;
        pool.owned(back,c);
        int[] fresh=pool.acquire(1000,b,c);
        assert fresh!=one && fresh!=two && fresh.length==1000;
        pool.owned(fresh,a);
        int[] grown=pool.acquire(1200,a);
        assert grown.length==1200;
        int[] idle=pool.acquire(1000);
        assert idle.length==1000;
        pool.clear();
        assert pool.acquire(1000).length==1000;
        System.out.println("Buffer pool checks passed");
    }
}
