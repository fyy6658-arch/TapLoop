package app.ying.taploop;

// All coordinates below are in a 713-pixel-wide portrait frame.
final class Board {
    static final int W=713, N=7*9;
    final int[] pixels;
    // Only keep numeric comparison scores. A previous Board is never retained here.
    final double[] quick=new double[N*N],fine=new double[N*N];
    final boolean[] unchanged=new boolean[N];
    boolean identicalCell(Board old,int i){
        if(old==null || old.top<0)return false;
        // Covers classification, edge features and every alignment offset.
        int a=(y(i)-47)*W+x(i)-47,b=(old.y(i)-47)*W+x(i)-47;
        for(int row=0;row<95;row++,a+=W,b+=W)
            for(int k=0;k<95;k++)if(pixels[a+k]!=old.pixels[b+k])return false;
        return true;
    }
    static int[] offsets(int start,int step,int radius2){
        int[] out=new int[1024];int n=0;
        // Test the center first, where different objects most often disagree.
        for(int ring=0;ring<=4;ring++)
            for(int v=start;v<=32;v+=step)for(int u=start;u<=32;u+=step){
                int rr=u*u+v*v;
                if(rr<=radius2 && rr/256==ring)out[n++]=v*W+u;
            }
        return java.util.Arrays.copyOf(out,n);
    }
    static final int[] FAST=offsets(-32,3,1100),DETAIL=offsets(-32,4,1030);
    static final int[] SHIFTS={0,-3,3};
    final boolean[][] paired=new boolean[N][N];
    final int top;
    final boolean[] open=new boolean[N], timed=new boolean[N];
    final boolean[] reserved=new boolean[N],bubble=new boolean[N];
    final int[] ink=new int[N];
    int from=-1,to=-1;
    static final int LIMIT=4;
    final int[] sources=new int[LIMIT],targets=new int[LIMIT];
    int batch=1;
    int source(int k){return k==0?from:sources[k];}
    int target(int k){return k==0?to:targets[k];}
    // Use the actual scaled height, including rounding, for the vertical axis.
    int screenX(int n,int width){return Math.round((x(n)+0.5f)*width/W-0.5f);}
    int screenY(int n,int height){return Math.round((y(n)+0.5f)*height/(pixels.length/W)-0.5f);}
    static int gap(int a,int b){
        return Math.max(Math.abs(a%7-b%7),Math.abs(a/7-b/7));
    }
    boolean used(int n){
        for(int k=0;k<batch;k++)if(n==source(k)||n==target(k))return true;
        return false;
    }
    boolean separate(int n){
        for(int k=0;k<batch;k++)if(gap(n,source(k))<2||gap(n,target(k))<2)return false;
        return true;
    }
    void exclude(int i,int j){
        if(i<0 || j<0)return;
        paired[Math.min(i,j)][Math.max(i,j)]=false;
        if(!((from==i && to==j)||(from==j && to==i)))return;
        from=to=-1;
        for(int a=0;a<N;a++)for(int c=a+1;c<N;c++)if(paired[a][c]){
            from=timed[a]?c:a;to=timed[a]?a:c;return;
        }
    }
    // Keep a one-cell buffer between separate gestures, never within a pair.
    void planExtra(Board old,boolean afterDrag){
        batch=1;
        if(old==null || from<0 || difference(old,from)>10 || difference(old,to)>10 || timed[to] || Math.abs(old.top-top)>1)return;
        for(int i=0;i<N;i++)for(int j=i+1;j<N;j++){
            if(!paired[i][j] || !old.paired[i][j])continue;
            if(timed[i]||timed[j]||old.timed[i]||old.timed[j])continue;
            if(afterDrag && (old.used(i)||old.used(j)))continue;
            if(!separate(i)||!separate(j)||quick[i*N+j]<0)continue;
            if(difference(old,i)>8||difference(old,j)>8||quick[i*N+j]>12)continue;
            sources[batch]=i;targets[batch++]=j;
            if(batch==LIMIT)return;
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
    // The order check has a short descending arm and a longer rising one.
    void detectMarks(int i){
        int green=0,left=0,right=0;
        for(int v=12;v<=46;v+=2)for(int u=0;u<=46;u+=2){
            int c=cell(i,u,v);
            if(g(c)-r(c)>36 && g(c)-b(c)>15 && b(c)>75 && g(c)>135){
                green++;
                if(u<=18 && Math.abs(v-u-19)<=7)left++;
                if(u>=20 && Math.abs(v+u*3/4-51)<=7)right++;
            }
        }
        reserved[i]=green>=95 && left>=17 && right>=30;
        int nw=0,ne=0,sw=0,se=0;
        for(int v=-46;v<=46;v+=2)for(int u=-46;u<=46;u+=2){
            int rr=u*u+v*v;
            if(rr<36*36 || rr>=47*47)continue;
            int c=cell(i,u,v);
            if(g(c)-r(c)>32 && b(c)-r(c)>43 && g(c)>183 && b(c)>201){
                if(v<0){if(u<0)nw++;else ne++;}
                else if(u<0)sw++;else se++;
            }
        }
        bubble[i]=nw>=15 && ne>=15 && sw>=15 && se>=15 && nw+ne+sw+se>=145;
    }
    void classify(int i){
        detectMarks(i);
        if(reserved[i] || bubble[i])return;
        int wood=0,bolt=0,badge=0,detail=0,reward=0,coin=0;
        for(int u=-39;u<=39;u+=2)for(int v=-39;v<=41;v+=2){
            int c=cell(i,u,v);
            if(v>=27 && r(c)<206 && g(c)<170 && b(c)<145 &&
                r(c)>g(c)+16 && g(c)>b(c)+12)wood++;
            if(u>=19 && v>=19 && r(c)>198 && g(c)>157 && b(c)<116 && g(c)-b(c)>85)bolt++;
            if(u>=17 && v<=-15 && g(c)>r(c)+36 && g(c)>b(c)+5 && b(c)>90)reward++;
            if(u>=19 && v>=19 && r(c)>220 && g(c)>180 && b(c)<100)coin++;
            if(u>=23 && v<=-23 && r(c)<120 && g(c)<115 && b(c)<105)badge++;
            if(Math.abs(u)<=31 && Math.abs(v)<=31 && !sand(c)){
                ink[i]++;
                if(delta(c,cell(i,u+3,v+3))>25)detail++;
            }
        }
        timed[i]=badge>=26;
        open[i]=wood<282 && bolt<53 && !(reward>35 && coin>12)
                && ink[i]>120 && detail>20 && !shutter(i);
    }
    // Full-cell wooden shutters have many parallel slats. Brown objects do not.
    boolean shutter(int i){
        int jumps=0,woodRows=0,last=0;
        for(int v=-38;v<=38;v++){
            int total=0,n=0;
            for(int u=-36;u<=36;u+=3){
                int c=cell(i,u,v),rg=r(c)-g(c),gb=g(c)-b(c);
                total+=r(c);
                if(r(c)>135 && r(c)<245 && rg>24 && rg<67 && gb>22 && gb<62)n++;
            }
            if(n>=16)woodRows++;
            if(v>-38 && Math.abs(total-last)>150)jumps++;
            last=total;
        }
        return jumps>=32 && woodRows>=40;
    }
    // A compact color signature rejects unrelated pieces before alignment.
    final int[] palette=new int[N];
    void summarize(int i){
        int red=0,green=0,blue=0,n=0;
        for(int v=-30;v<=30;v+=5)for(int u=-30;u<=30;u+=5){
            int c=cell(i,u,v);
            if(sand(c)||glint(c))continue;
            red+=r(c);green+=g(c);blue+=b(c);n++;
        }
        if(n>0)palette[i]=((red/n)<<16)|((green/n)<<8)|(blue/n);
    }
    static boolean glint(int c){return r(c)>242 && g(c)>239 && b(c)>231;}
    // Fallback for animation: align silhouettes, local colors and edge directions.
    // Ignore small white highlights and keep badges outside the sampled circle.
    double refine(int i,int j){
        int colors=delta(palette[i],palette[j]);
        if(colors>25)return 999;
        double coarse=aligned(i,j,false);
        // Fractional cell pitch can shift fine details by one or two pixels
        // across the board. Only retry close colors that missed the coarse grid.
        if(coarse<18 || colors>15)return coarse;
        return aligned(i,j,true);
    }
    static final int[] LOCAL_OFFSETS={0,-1,1,-2,2};
    double aligned(int i,int j,boolean local){
        int range=local?2:9;
        return aligned(i,j,local?LOCAL_OFFSETS:SHIFTS,-range,range,local?1:3,local);
    }
    double aligned(int i,int j,int[] xs,int low,int high,int step,boolean local){
        double result=999;
        int left=y(i)*W+x(i),right=y(j)*W+x(j);
        for(int sx:xs) align: for(int sy=low;sy<=high;sy+=step){
            if(local && sx==0 && sy==0)continue;
            int n=0,wrong=0,outline=0,error=0,edges=0,agree=0;
            int other=right+sy*W+sx;
            for(int offset:DETAIL){
                int a=pixels[left+offset],z=pixels[other+offset];
                if((sand(a)&&sand(z))||glint(a)||glint(z))continue;
                if(sand(a)!=sand(z))outline++;
                int d=delta(a,z);
                error+=Math.min(60,d);n++;
                if(d>40)wrong++;
                if(wrong*100>DETAIL.length*22 || outline*100>DETAIL.length*17 ||
                    error>=18*DETAIL.length)continue align;
                int ax=r(a)+g(a)+b(a),zx=r(z)+g(z)+b(z);
                for(int dir=0;dir<2;dir++){
                    int edge=offset+(dir==0?4:4*W);
                    int c=pixels[left+edge],e=pixels[other+edge];
                    int da=ax-r(c)-g(c)-b(c),dz=zx-r(e)-g(e)-b(e);
                    if(Math.abs(da)>84 || Math.abs(dz)>84){
                        edges++;if(da*dz>0 && Math.min(Math.abs(da),Math.abs(dz))>26)agree++;
                    }
                }
            }
            if(n>=38 && edges>=10 && agree*100>=edges*52 && outline*100<=n*17 &&
                wrong*100<=n*22 && error<18*n)result=Math.min(result,error/(double)n);
        }
        return result;
    }
    double distance(int i,int j){
        double result=999;
        int left=y(i)*W+x(i),right=y(j)*W+x(j);
        for(int sx:SHIFTS) shift: for(int sy:SHIFTS){
            int sum=0,n=0,big=0,other=right+sy*W+sx;
            for(int offset:FAST){
                int a=pixels[left+offset],d=pixels[other+offset];
                if(sand(a)&&sand(d))continue;
                int diff=delta(a,d);
                sum+=diff;n++;
                // Even if every remaining sample matched, this shift cannot qualify.
                if(diff>48 && ++big*100>FAST.length*14)continue shift;
                if(sum>=26*FAST.length)continue shift;
            }
            if(n>=60 && big*100<=n*14){
                if(sum==0)return 0;
                result=Math.min(result,(double)sum/n);
            }
        }
        return result;
    }
    Board(int[] pixels){this(pixels,null);}
    Board(int[] pixels,Board old){this(pixels,old,false);}
    Board(int[] pixels,Board old,boolean marksOnly){
        this.pixels=pixels;top=locate();
        if(top<0)return;
        if(marksOnly){
            for(int i=0;i<N;i++)detectMarks(i);
            return;
        }
        java.util.Arrays.fill(quick,-1);java.util.Arrays.fill(fine,-1);
        for(int i=0;i<N;i++){
            if(identicalCell(old,i)){
                unchanged[i]=true;
                reserved[i]=old.reserved[i];bubble[i]=old.bubble[i];
                open[i]=old.open[i];timed[i]=old.timed[i];
                ink[i]=old.ink[i];palette[i]=old.palette[i];
            }else{
                classify(i);if(open[i])summarize(i);
            }
        }
        findPairs(false,old);
        findPairs(true,old);
    }
    void findPairs(boolean precise,Board old){
        double[] scores=precise?fine:quick;
        for(int i=0;i<N;i++)if(open[i])for(int j=i+1;j<N;j++){
            if(paired[i][j] || !open[j] || timed[i]&&timed[j] || Math.abs(ink[i]-ink[j])>(precise?250:145))continue;
            if(delta(palette[i],palette[j])>45)continue;
            int key=i*N+j;
            double diff=unchanged[i] && unchanged[j]?(precise?old.fine:old.quick)[key]:-1;
            if(diff<0)diff=precise?refine(i,j):distance(i,j);
            scores[key]=diff;
            paired[i][j]=diff<(precise?18:(timed[i]||timed[j]?26:17));
            // Preserve quick matches while also indexing bouncing pairs.
            double rank=precise?26+diff:diff;
            if(paired[i][j] && rank<best){
                best=rank;from=timed[i]?j:i;to=timed[i]?i:j;
            }
        }
    }
    // Sparse color samples only. No Board or pixel buffer retained by the service.
    static final class Icon {
        final int color;
        final int[] samples=new int[81];
        Icon(Board b,int i){
            color=b.palette[i];
            int k=0;
            for(int y=-24;y<=24;y+=6)for(int x=-24;x<=24;x+=6)
                samples[k++]=b.cell(i,x,y);
        }
        int shift(Board b,int i){
            if(delta(color,b.palette[i])>18)return -1;
            int best=12*81,match=-1;
            for(int dx:LOCAL_OFFSETS) scan: for(int dy=-7;dy<=7;dy++){
                int k=0,error=0,usable=0;
                for(int y=-24;y<=24;y+=6)for(int x=-24;x<=24;x+=6){
                    int a=samples[k++],z=b.cell(i,x+dx,y+dy);
                    if(glint(a)||glint(z))continue;
                    usable++;
                    error+=Math.min(60,delta(a,z));
                    if(error>=best)continue scan;
                }
                if(usable>=64 && error<12*usable){
                    best=error;match=(dx+2)*15+dy+7;
                    if(error==0)return match;
                }
            }
            return match;
        }
    }
    static final class Book {
        volatile Icon[] entries=new Icon[0];
        void learn(Icon icon){
            Icon[] old=entries;
            for(Icon seen:old)if(java.util.Arrays.equals(icon.samples,seen.samples))return;
            Icon[] next=new Icon[Math.min(32,old.length+1)];
            System.arraycopy(old,0,next,1,next.length-1);
            next[0]=icon;entries=next;
        }
    }
    void assist(Book book){
        if(top<0 || book.entries.length==0)return;
        boolean[] eligible=new boolean[N];
        for(int i=0;i<N;i++)if(open[i] && !timed[i]){
            for(int j=i+1;j<N;j++)if(open[j] && !timed[j] && !paired[i][j] &&
                delta(palette[i],palette[j])<=25)eligible[i]=eligible[j]=true;
        }
        int[] shifts=new int[N];
        for(Icon icon:book.entries){
            for(int i=0;i<N;i++){
                shifts[i]=eligible[i]?icon.shift(this,i):-1;
                if(shifts[i]<0)continue;
                for(int j=0;j<i;j++){
                    if(shifts[j]<0 || paired[j][i] || delta(palette[j],palette[i])>25)continue;
                    int dx=shifts[i]/15-shifts[j]/15,dy=shifts[i]%15-shifts[j]%15;
                    // History suggests an alignment only. Verify actual current edges and colors.
                    if(Math.abs(dy)>12 || aligned(j,i,new int[]{dx},dy,dy,1,false)>=18)continue;
                    paired[j][i]=true;
                    if(from<0){from=j;to=i;}
                }
            }
        }
    }
    static final class Preview {
        final Icon[] icons;
        final int a,b;
        Preview(Board board,int size){
            icons=new Icon[size];
            boolean[] used=new boolean[N];
            for(int k=0;k<size;k++){
                int i=board.source(k),j=board.target(k);
                used[i]=used[j]=true;
                if(!board.timed[j])icons[k]=new Icon(board,i);
            }
            for(int i=0;i<N;i++)if(!used[i])for(int j=i+1;j<N;j++){
                if(!used[j] && board.paired[i][j] && !board.timed[i] && !board.timed[j]){
                    a=i;b=j;return;
                }
            }
            a=b=-1;
        }
    }
    volatile Preview preview;
    int nextDelay(){
        Preview plan=preview;
        return plan!=null && plan.a>=0 && plan.icons.length==batch?65:130;
    }
    // The result frame is also the second observation for unchanged, unrelated
    // pairs. Never reuse a cell touched by the preceding drag.
    boolean confirmIndependent(Board before){
        if(before==null || before.from<0 || top<0 || Math.abs(before.top-top)>3)return false;
        Preview plan=before.preview;
        if(plan!=null && plan.icons.length==before.batch && plan.a>=0){
            int i=plan.a,j=plan.b;
            if(!before.used(i) && !before.used(j) && paired[i][j] && before.paired[i][j] &&
               !timed[i] && !timed[j] && still(before,i) && still(before,j)){
                from=i;to=j;return true;
            }
        }
        for(int i=0;i<N;i++){
            if(before.used(i) || !open[i] || !before.open[i])continue;
            for(int j=i+1;j<N;j++){
                if(before.used(j) || !open[j] || !before.open[j])continue;
                if(timed[i]!=before.timed[i] || timed[j]!=before.timed[j] || timed[i]&&timed[j])continue;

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
        if(!open[i] || !open[j] || timed[i])return false;
        if(!paired[Math.min(i,j)][Math.max(i,j)])return false;
        if(!still(old,i) || !still(old,j))return false;
        from=i;to=j;
        return true;
    }
    boolean still(Board old,int i){
        if(difference(old,i)<17)return true;
        // Match a slight vertical bounce without moving the grid's drag points.
        for(int offset=-9;offset<=9;offset+=3){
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
