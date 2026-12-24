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
        tile(a,8,0x1d94ee);tile(a,37,0x1d94ee);tile(a,17,0xeb2145);
        Board b=new Board(a.clone());
        assert b.from==8 && b.to==37;
        assert b.samePair(new Board(a));
        assert !b.changedAfter(new Board(a));
        tile(a,8,0);tile(a,37,0x27bd45);
        Board done=new Board(a);
        assert done.from<0 && done.changedAfter(b);
        tile(a,58,0x27bd45);
        assert new Board(a).from<0;
        System.out.println("Board checks passed");
    }
}
