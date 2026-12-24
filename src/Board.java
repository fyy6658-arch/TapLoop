package app.ying.taploop;

// All coordinates below are in a 713-pixel-wide portrait frame.
final class Board {
    static final int W=713;
    final int[] pixels;
    final boolean[][] paired=new boolean[56][56];
    final int top;
    final boolean[] open=new boolean[63], timed=new boolean[63];
    final int[] ink=new int[63];
    int from=-1,to=-1;
    int extraFrom=-1,extraTo=-1;
    // Use the actual scaled height, including rounding, for the vertical axis.
    int screenX(int n,int width){return Math.round((x(n)+0.5f)*width/W-0.5f);}
    int screenY(int n,int height){return Math.round((y(n)+0.5f)*height/(pixels.length/W)-0.5f);}
    static int gap(int a,int b){
        return Math.max(Math.abs(a%7-b%7),Math.abs(a/7-b/7));
    }
    boolean used(int n){return n==from || n==to || n==extraFrom || n==extraTo;}
    void exclude(int i,int j){
        if(i<0 || j<0)return;
        paired[Math.min(i,j)][Math.max(i,j)]=false;
        if(!((from==i && to==j)||(from==j && to==i)))return;
        from=to=-1;
        for(int a=0;a<56;a++)for(int c=a+1;c<56;c++)if(paired[a][c]){
            from=timed[a]?c:a;to=timed[a]?a:c;return;
        }
    }
    // Only batch a second, visually steady pair in a separate region.
    void planExtra(Board old){
        extraFrom=extraTo=-1;
        if(old==null || from<0 || difference(old,from)>10 || difference(old,to)>10 || timed[to] || gap(from,to)>3 || Math.abs(old.top-top)>1)return;
        for(int i=0;i<56;i++)for(int j=i+1;j<56;j++){
            if(!paired[i][j] || !old.paired[i][j] || gap(i,j)>3)continue;
            if(timed[i]||timed[j]||old.timed[i]||old.timed[j])continue;
            if(gap(i,from)<2||gap(i,to)<2||gap(j,from)<2||gap(j,to)<2)continue;
            if(difference(old,i)>8||difference(old,j)>8||distance(i,j)>12)continue;
            extraFrom=i;extraTo=j;return;
        }
    }
    double best=Double.MAX_VALUE;
    static int x(int n){return 68+(n%7)*96;}
    int y(int n){return top+48+(n/7)*96;}
    static int r(int c){return (c>>16)&255;}
    static int g(int c){return (c>>8)&255;}
    static int b(int c){return c&255;}
    static int delta(int a,int z){
        return (Math.abs(r(a)-r(z))+Math.abs(g(a)-g(z))+Math.abs(b(a)-b(z)))/3;
    }
    int cell(int n,int dx,int dy){return pixels[(y(n)+dy)*W+x(n)+dx];}
    static boolean sand(int c){
        return r(c)>204 && r(c)<249 && g(c)>164 && b(c)>133 &&
          r(c)-g(c)>=22 && r(c)-g(c)<52 && g(c)-b(c)>12 && g(c)-b(c)<44;
    }
    int locate(){
        int h=pixels.length/W;
        if(h<1130 || h>2100)return -1;
        int found=-1,score=0;
        for(int t=Math.max(160,h-1250);t<=h-950;t++){
            int rails=0;
            for(int x=32;x<688;x+=8){
                int a=pixels[(t-7)*W+x],d=pixels[(t+883)*W+x];
                if(delta(a,0x5b4a3c)<23 && delta(d,0x795e3d)<29 &&
                    r(pixels[(t+898)*W+x])>175)rails++;
            }
            if(rails<56)continue;
            int corners=0;
            for(int row=0;row<9;row++)for(int col=0;col<7;col++){
                int k=(t+row*96+12)*W+col*96+30;
                if(sand(pixels[k]))corners++;
                if(sand(pixels[k+74]))corners++;
            }
            if(corners>=49 && rails*3+corners>score){
                found=t;score=rails*3+corners;
            }
        }
        return found;
    }
    void classify(int i){
        int wood=0,bolt=0,badge=0,detail=0;
        for(int u=-39;u<=39;u+=2)for(int v=-39;v<=41;v+=2){
            int c=cell(i,u,v);
            if(v>=27 && r(c)<206 && g(c)<170 && b(c)<145 &&
                r(c)>g(c)+16 && g(c)>b(c)+12)wood++;
            if(u>=19 && v>=19 && r(c)>235 && g(c)>190 && b(c)<135)bolt++;
            if(u>=23 && v<=-23 && r(c)<120 && g(c)<115 && b(c)<105)badge++;
            if(Math.abs(u)<=31 && Math.abs(v)<=31 && !sand(c)){
                ink[i]++;
                if(delta(c,cell(i,u+3,v+3))>25)detail++;
            }
        }
        timed[i]=badge>=26;
        open[i]=wood<235 && bolt<45 && ink[i]>155 && detail>25;
    }
    double distance(int i,int j){
        double result=999;
        for(int sx=-3;sx<=3;sx+=3) shift: for(int sy=-3;sy<=3;sy+=3){
            int sum=0,n=0,big=0;
            for(int u=-32;u<=32;u+=3)for(int v=-32;v<=32;v+=3){
                if(u*u+v*v>1100)continue;
                int a=cell(i,u,v),d=cell(j,u+sx,v+sy);
                if(sand(a)&&sand(d))continue;
                int diff=delta(a,d);
                sum+=diff;n++;
                // At most 22 x 22 samples. This alignment cannot pass the 14% limit.
                if(diff>48 && ++big*100>484*14)continue shift;
            }
            if(n>=60 && big*100<=n*14)result=Math.min(result,(double)sum/n);
        }
        return result;
    }
    Board(int[] pixels){
        this.pixels=pixels;top=locate();
        if(top<0)return;
        for(int i=0;i<63;i++){
            classify(i);
            // Bottom row reward bubbles, mystery boxes and keys are never dragged.
            if(i>=56)open[i]=false;
        }
        for(int i=0;i<56;i++)if(open[i])for(int j=i+1;j<56;j++){
            if(!open[j] || timed[i]&&timed[j] || Math.abs(ink[i]-ink[j])>145)continue;
            double diff=distance(i,j);
            paired[i][j]=diff<(timed[i]||timed[j]?26:17);
            if(paired[i][j] && diff<best){
                best=diff;from=timed[i]?j:i;to=timed[i]?i:j;
            }
        }
    }
    // The result frame is also the second observation for unchanged, unrelated
    // pairs. Never reuse a cell touched by the preceding drag.
    boolean confirmIndependent(Board before){
        if(before==null || before.from<0 || top<0 || Math.abs(before.top-top)>3)return false;
        for(int i=0;i<56;i++){
            if(before.used(i) || !open[i] || !before.open[i])continue;
            for(int j=i+1;j<56;j++){
                if(before.used(j) || !open[j] || !before.open[j])continue;
                if(timed[i]!=before.timed[i] || timed[j]!=before.timed[j] || timed[i]&&timed[j])continue;
                if(Math.abs(ink[i]-ink[j])>145 || Math.abs(before.ink[i]-before.ink[j])>145)continue;
                if(!paired[i][j] || !before.paired[i][j])continue;
                if(!still(before,i) || !still(before,j))continue;
                from=timed[i]?j:i;to=timed[i]?i:j;
                return true;
            }
        }
        return false;
    }
    // A sparkle elsewhere can change which valid pair ranks first. Recheck
    // the same two cells in the new frame before switching candidates.
    boolean confirm(Board old){
        if(old==null || old.from<0 || top<0 || Math.abs(top-old.top)>3)return false;
        int i=old.from,j=old.to;
        if(!open[i] || !open[j] || timed[i] || Math.abs(ink[i]-ink[j])>145)return false;
        if(!paired[Math.min(i,j)][Math.max(i,j)])return false;
        if(!still(old,i) || !still(old,j))return false;
        from=i;to=j;
        return true;
    }
    boolean still(Board old,int i){
        if(difference(old,i)<17)return true;
        // Match a slight vertical bounce without moving the grid's drag points.
        for(int offset=-6;offset<=6;offset+=3){
            if(offset==0)continue;
            int sum=0;
            for(int x=-27;x<=27;x+=3)for(int y=-27;y<=27;y+=3)
                sum+=delta(cell(i,x,y+offset),old.cell(i,x,y));
            if(sum<17*361)return true;
        }
        return false;
    }
    boolean changedAt(Board old,int i,int j){
        if(old==null || i<0 || j<0 || top<0 || Math.abs(old.top-top)>3)return false;
        return !paired[Math.min(i,j)][Math.max(i,j)] &&
            difference(old,i)>24 && difference(old,j)>18 &&
            !still(old,i) && !still(old,j);
    }
    boolean changedAfter(Board old){
        return old!=null && changedAt(old,old.from,old.to);
    }
    boolean samePair(Board old){
        return old!=null && from>=0 && Math.abs(top-old.top)<=3 &&
          from==old.from && to==old.to && difference(old,from)<17 && difference(old,to)<17;
    }
    int difference(Board old,int i){
        int sum=0;
        for(int a=-27;a<=27;a+=3)for(int d=-27;d<=27;d+=3)
            sum+=delta(cell(i,a,d),old.cell(i,a,d));
        return sum/361;
    }
}
