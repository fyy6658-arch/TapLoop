package app.ying.taploop;

// Each transition consumes a fresh frame. A tap is issued at most once per stage.
final class BubbleFlow {
    enum Step { FIND, SELECTED, DIALOG, VERIFY }
    enum Result { WAIT, TAP, DONE, STOP }
    Step step=Step.FIND;
    final boolean[] pending=new boolean[Board.N];
    int top=-1,id=-1,x,y,count,tries,missing;
    String reason="画面不符";
    Result waitFor(String msg){
        reason=msg;
        return ++tries>=5?Result.STOP:Result.WAIT;
    }
    Result tap(int px,int py,Step following){
        x=px;y=py;step=following;tries=0;return Result.TAP;
    }
    Result inspect(Board b){
        int h=b.pixels.length/Board.W;
        if(step==Step.DIALOG){
            int row=confirmRow(b);
            if(row<0)return waitFor("未确认打破按钮");
            return tap(222,row,Step.VERIFY);
        }
        if(b.top<0)return waitFor("未识别棋盘");
        if(top<0){
            top=b.top;
            for(int i=0;i<Board.N;i++)pending[i]=b.bubble[i]&&!b.reserved[i];
            return Result.WAIT;
        }
        if(Math.abs(top-b.top)>3)return waitFor("棋盘移动");
        if(step==Step.VERIFY){
            if(b.bubble[id]){missing=0;return waitFor("泡泡未消失");}
            if(++missing<2)return Result.WAIT;
            pending[id]=false;count++;step=Step.FIND;tries=missing=0;
        }
        if(step==Step.FIND){
            id=-1;
            for(int i=0;i<Board.N;i++)if(pending[i] && b.bubble[i] && !b.reserved[i]){
                id=i;break;
            }
            if(id<0)return Result.DONE;
            if(!selected(b,id))return tap(Board.x(id),b.y(id),Step.SELECTED);
            step=Step.SELECTED;
        }
        if(!b.bubble[id] || b.reserved[id] || !selected(b,id))return waitFor("未选中泡泡");
        int row=toolRow(b,h);
        if(row<0)return waitFor("未找到破泡工具");
        return tap(398,row,Step.DIALOG);
    }
    static boolean selected(Board b,int i){
        for(int dx=-1;dx<=1;dx+=2)for(int dy=-1;dy<=1;dy+=2){
            int n=0;
            for(int u=31;u<=47;u++)for(int v=31;v<=47;v++){
                int c=b.cell(i,dx*u,dy*v);
                if(Board.b(c)-Board.r(c)>50 && Board.b(c)-Board.g(c)>17 && Board.b(c)>138)n++;
            }
            if(n<65)return false;
        }
        return true;
    }
    static boolean near(Board b,int x,int y,int color,int limit){
        return Board.delta(b.pixels[y*Board.W+x],color)<limit;
    }
    static int toolRow(Board b,int h){
        // Require the blue pin, its white head, and the neighboring video and gem tiles.
        for(int y=Math.max(b.top+917,h-174);y<=Math.min(h-28,b.top+1040);y++){
            if(!near(b,378,y-20,0x69addd,27)||!near(b,418,y-20,0x69addd,27)||
               !near(b,378,y+20,0x5597c6,28)||!near(b,418,y+20,0x5597c6,28)||
               !near(b,456,y-20,0x69addd,32)||!near(b,531,y-20,0x76c396,32)||
               !near(b,548,y,0xd63729,48))continue;
            int white=0;
            for(int v=-12;v<=-2;v+=2)for(int u=397;u<=409;u+=2)
                if(near(b,u,y+v,0xfff6dd,27))white++;
            if(white>=32)return y;
        }
        return -1;
    }
    // 3x3 occupancy of light strokes in the two characters 打破, no screenshot stored.
    static final int[] LABEL={0x80008,0x19e7c8,0x7a6338,0x3e6308,0x3fe308,0x27e31c,
        0x33e30e,0x1be308,0x1be308,0x7d638c,0x20010c,0};
    static boolean label(Board b,int x,int y){
        int error=0;
        for(int row=0;row<LABEL.length;row++){
            int mask=0;
            for(int col=0;col<24;col++){
                int n=0;
                for(int v=0;v<3;v++)for(int u=0;u<3;u++){
                    int c=b.pixels[(y+row*3+v)*Board.W+x+col*3+u];
                    if(Board.r(c)>210 && Board.g(c)>183 && Board.b(c)>155 && Board.r(c)-Board.b(c)<100)n++;
                }
                if(n>=3)mask|=1<<col;
            }
            error+=Integer.bitCount(mask^LABEL[row]);
            if(error>39)return false;
        }
        return true;
    }
    static int confirmRow(Board b){
        int mid=b.pixels.length/Board.W/2;
        for(int y=mid+105;y<=mid+210;y++){
            if(!near(b,135,y,0xdb5434,44)||!near(b,305,y,0xdb5434,44)||
               !near(b,405,y,0x70c398,37)||!near(b,570,y,0x70c398,37)||
               !near(b,350,y,0xfdf6e6,21)||!near(b,110,y-186,0xfdf6e6,25)||
               !near(b,608,y-186,0xfdf6e6,25))continue;
            for(int dx=-3;dx<=3;dx++)if(label(b,186+dx,y-18))return y;
        }
        return -1;
    }
}
