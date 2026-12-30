package app.ying.taploop;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.media.Image;
import android.media.ImageReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import android.view.Display;
import android.os.SystemClock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// One instance per user-started session. No screenshots go to disk.
final class Merge {
    final Loop host;
    final String game,geometry;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final MergeTracker tracker;
    // The scaled scratch bitmap and the two pixel arrays are reused across
    // frames instead of being allocated for every screenshot.
    final BufferPool pool=new BufferPool();
    final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    Bitmap small;
    private volatile Board lastBoard;
    // Main thread only. Remember system throttling across sessions in this process.
    static int interval=350;
    long lastScan;
    int errors,dragFailures;
    volatile int request;
    long captured;
    boolean reading;
    volatile boolean closed;
    final Runnable timeout=()->{
        if(!active())return;
        if(reading){request++;recover("识别超时");}
        else end("拖动超时");
    };
    final BubbleFlow bubbles;
    Merge(Loop service,String name,boolean popping){
        bubbles=popping?new BubbleFlow():null;
        host=service;game=name;geometry=host.geometry();
        if(!game.equals(host.iconGame)){
            host.iconGame=game;host.icons=new Board.Book();
        }
        tracker=new MergeTracker(host.icons);
    }
    void close(){
        closed=true;
        lastBoard=null;
        tracker.clear();
        // Queue cleanup after any in-flight read. Never destroy its surface on the UI thread.
        worker.execute(()->{
            releaseGpu();
            if(small!=null){small.recycle();small=null;}
            pool.clear();
        });
        worker.shutdown();
    }
    boolean active(){return !closed && host.session==this && host.mode==3;}
    boolean safe(){
        if(!active())return false;
        if(!geometry.equals(host.geometry()) || !game.equals(host.foreground())){
            end("前台已变");return false;
        }
        return true;
    }
    void end(String msg){
        if(active()){host.stop();host.tip(msg);}
    }
    void later(int delay){
        if(active())host.main.postAtTime(this::scan,
            Math.max(SystemClock.uptimeMillis()+delay,lastScan+interval));
    }
    void recover(String msg){
        if(!active())return;
        host.main.removeCallbacks(timeout);
        tracker.rescan();
        if(++errors>3){end(msg);return;}
        host.rec.setText("重识别中");later(280);
    }
    void scan(){
        if(!safe())return;
        final int token=++request;
        reading=true;
        lastScan=SystemClock.uptimeMillis();
        host.main.postDelayed(timeout,5000);
        try{
            host.takeScreenshot(Display.DEFAULT_DISPLAY,host.getMainExecutor(),new AccessibilityService.TakeScreenshotCallback(){
                public void onFailure(int code){
                    if(!active() || token!=request)return;
                    if(code==AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT){
                        interval=MergeTracker.slowerInterval(interval);
                        host.main.removeCallbacks(timeout);
                        if(++errors>4){end("截屏频率受限");return;}
                        later(60);
                    }else if(code==AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR)recover("截屏失败 "+code);
                    else end("截屏失败 "+code);
                }
                public void onSuccess(AccessibilityService.ScreenshotResult shot){
                    HardwareBuffer buffer=shot.getHardwareBuffer();
                    if(!active() || token!=request){buffer.close();return;}
                    captured=SystemClock.uptimeMillis();
                    worker.execute(()->read(buffer,shot.getColorSpace(),token));
                }
            });
        }catch(RuntimeException ex){end("无法截屏");}
    }
    // Owned by the single scan worker. Never draw a HARDWARE bitmap on a software canvas.
    private GpuScale gpu;
    private boolean cpuOnly,checkedMissingBoard;
    private void releaseGpu(){
        if(gpu!=null){gpu.close();gpu=null;}
    }
    private void software(Bitmap source,int height,int[] pixels){
        Bitmap copy=source.copy(Bitmap.Config.ARGB_8888,false);
        if(copy==null)throw new IllegalStateException("Screenshot copy failed");
        try{
            if(small==null || small.getHeight()!=height){
                if(small!=null)small.recycle();
                small=Bitmap.createBitmap(Board.W,height,Bitmap.Config.ARGB_8888);
            }
            new Canvas(small).drawBitmap(copy,null,new Rect(0,0,Board.W,height),paint);
            small.getPixels(pixels,0,Board.W,0,0,Board.W,height);
        }finally{copy.recycle();}
    }

    private static final class GpuScale {
        final int height;
        final Rect dst;
        HardwareRenderer renderer;
        RenderNode node;
        ImageReader reader;
        GpuScale(int h){
            height=h;
            dst=new Rect(0,0,Board.W,h);
            try{
                reader=ImageReader.newInstance(Board.W,h,PixelFormat.RGBA_8888,2,
                    HardwareBuffer.USAGE_CPU_READ_OFTEN);
                node=new RenderNode("TapLoop scale");
                node.setPosition(0,0,Board.W,h);
                renderer=new HardwareRenderer();
                renderer.setOpaque(true);
                renderer.setSurface(reader.getSurface());
                renderer.setContentRoot(node);
            }catch(RuntimeException | LinkageError ex){
                close();throw ex;
            }
        }
        void close(){
            if(renderer!=null){
                try{renderer.destroy();}catch(RuntimeException ignored){}
                renderer=null;
            }
            if(node!=null){
                try{node.discardDisplayList();}catch(RuntimeException ignored){}
                node=null;
            }
            if(reader!=null){
                try{reader.close();}catch(RuntimeException ignored){}
                reader=null;
            }
        }
        boolean draw(Bitmap source,Paint paint,int[] out){
            RecordingCanvas canvas=node.beginRecording();
            try{
                canvas.drawBitmap(source,null,dst,paint);
            }finally{node.endRecording();}
            try{
                int result=renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw();
                if((result & ~HardwareRenderer.SYNC_REDRAW_REQUESTED)!=0)return false;
                try(Image frame=reader.acquireLatestImage()){
                    if(frame==null || frame.getFormat()!=PixelFormat.RGBA_8888 ||
                       frame.getWidth()!=Board.W || frame.getHeight()!=height ||
                       !dst.equals(frame.getCropRect()))return false;
                    Image.Plane[] planes=frame.getPlanes();
                    if(planes.length!=1)return false;
                    Image.Plane p=planes[0];
                    return rgba(p.getBuffer(),Board.W,height,p.getRowStride(),p.getPixelStride(),out);
                }
            }finally{
                // Drop the display list's reference before recycling the screenshot.
                node.discardDisplayList();
            }
        }
    }

    // RGBA byte order is fixed, independent of the device's native int order.
    // Only opaque screenshots map directly to Bitmap.getPixels() without unpremultiplication.
    static boolean rgba(ByteBuffer data,int width,int height,int row,int stride,int[] out){
        if(width<1 || height<1 || stride<4 || (long)width*height>out.length)return false;
        long span=(long)(width-1)*stride+4;
        if(row<span || (long)(height-1)*row+span>data.remaining())return false;
        int start=data.position(),k=0;
        if(stride==4 && (row&3)==0){
            IntBuffer words=data.slice().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
            for(int y=0;y<height;y++){
                words.position(y*(row/4));
                words.get(out,k,width);
                int end=k+width;
                for(;k<end;k++){
                    int v=out[k];
                    if((v>>>24)!=255)return false;
                    out[k]=(v&0xff00ff00)|((v&255)<<16)|((v>>>16)&255);
                }
            }
        }else{
            for(int y=0;y<height;y++){
                int pos=start+y*row;
                for(int x=0;x<width;x++,pos+=stride){
                    if(data.get(pos+3)!=(byte)255)return false;
                    out[k++]=0xff000000|((data.get(pos)&255)<<16)|
                        ((data.get(pos+1)&255)<<8)|(data.get(pos+2)&255);
                }
            }
        }
        return true;
    }

    void read(HardwareBuffer buffer,ColorSpace color,int token){
        Bitmap hardware=null;
        try{
            if(closed || token!=request)return;
            hardware=Bitmap.wrapHardwareBuffer(buffer,color);
            if(hardware==null)throw new IllegalStateException();
            int w=hardware.getWidth(),h=hardware.getHeight();
            int height=Math.round(h*(float)Board.W/w);
            if(height<1130 || height>2100){host.main.post(()->{if(token==request)end("请竖屏游戏");});return;}
            Board old=lastBoard;
            int[] pixels=pool.acquire(Board.W*height,old,tracker.candidate,tracker.previous);
            boolean scaled=false;
            if(!cpuOnly){
                try{
                    if(gpu!=null && gpu.height!=height)releaseGpu();
                    if(gpu==null)gpu=new GpuScale(height);
                    scaled=gpu.draw(hardware,paint,pixels);
                }catch(RuntimeException | LinkageError unsupported){
                    scaled=false;
                }
                if(!scaled){cpuOnly=true;releaseGpu();}
            }
            if(closed || token!=request)return;
            if(!scaled)software(hardware,height,pixels);
            Board result=new Board(pixels,old,bubbles!=null);
            if(scaled && result.top<0 && !checkedMissingBoard && (bubbles==null || bubbles.top<0)){
                checkedMissingBoard=true;
                // Blank or color-incompatible GPU frames must not mask a valid board.
                software(hardware,height,pixels);
                result=new Board(pixels,old,bubbles!=null);
                if(result.top>=0){cpuOnly=true;releaseGpu();}
            }
            if(result.top>=0)checkedMissingBoard=false;
            if(closed || token!=request)return;
            if(bubbles==null)result.assist(tracker.book);
            final Board board=result;
            pool.owned(pixels,board);
            host.main.post(()->{if(token==request)inspect(board,w,h);});
        }catch(RuntimeException ex){host.main.post(()->{if(token==request)recover("识别失败");});}
        finally{
            if(hardware!=null)hardware.recycle();
            buffer.close();
        }
    }
    void inspect(Board b,int w,int h){
        if(!active())return;
        host.main.removeCallbacks(timeout);
        if(SystemClock.uptimeMillis()-captured>450){recover("画面延迟");return;}
        lastBoard=b;
        reading=false;errors=0;
        if(!safe())return;
        Point real=new Point();host.wm.getDefaultDisplay().getRealSize(real);
        if(w!=real.x || h!=real.y){end("请全屏游戏");return;}

        int[] loc=new int[2];host.bar.getLocationOnScreen(loc);
        if(b.top>=0 && loc[1]+host.bar.getHeight()>=b.top*w/Board.W && loc[1]<(b.top+864)*w/Board.W){
            end("请上移工具条");return;
        }
        if(bubbles!=null){
            if(bubbles.top>=0 && loc[1]+host.bar.getHeight()>=bubbles.top*w/Board.W){
                end("请上移工具条");return;
            }
            popNext(b,w,h);return;
        }
        switch(tracker.inspect(b)){
            case LOST: end("未识别棋盘");return;
            case EMPTY: end(tracker.count>0?"已合成 "+tracker.count:"无可配对");return;
            case UNCHANGED: end("合成未生效");return;
            case RETRY: host.rec.setText("重识别中");later(60);return;
            case WAIT: host.rec.setText("识别中");later(60);return;
            case DRAG: host.rec.setText("合成中");break;
            default: return;
        }
        int planned=b.batch;
        worker.execute(()->{if(!closed)b.preview=new Board.Preview(b,planned);});
        drag(b,w,h,0);
    }
    void popNext(Board b,int w,int h){
        switch(bubbles.inspect(b)){
            case STOP: end(bubbles.reason);return;
            case DONE: end(bubbles.count==0?"未发现泡泡":"已破泡 "+bubbles.count);return;
            case WAIT: host.rec.setText("核对中");later(70);return;
            case TAP: break;
        }
        if(!safe())return;
        host.rec.setText("破泡 "+(bubbles.count+1));
        int height=b.pixels.length/Board.W;
        Path path=new Path();
        path.moveTo((bubbles.x+0.5f)*w/Board.W-0.5f,(bubbles.y+0.5f)*h/height-0.5f);
        host.main.postDelayed(timeout,1800);
        send(new GestureDescription.StrokeDescription(path,0,65),()->{
            host.main.removeCallbacks(timeout);
            later(bubbles.step==BubbleFlow.Step.VERIFY?340:180);
        });
    }
    void drag(Board b,int w,int h,int index){
        if(!safe())return;
        if(index==0 && SystemClock.uptimeMillis()-captured>450){tracker.rescan();later(40);return;}
        if(index>0){
            int[] xy=new int[2];host.bar.getLocationOnScreen(xy);
            if(SystemClock.uptimeMillis()-captured>365+155*(index-1) ||
                (xy[1]+host.bar.getHeight()>=b.top*w/Board.W && xy[1]<(b.top+864)*w/Board.W)){
                finishBatch(b,index);return;
            }
        }
        int i=b.source(index),j=b.target(index);
        int x=b.screenX(j,w),y=b.screenY(j,h);
        Path p=new Path();
        p.moveTo(b.screenX(i,w),b.screenY(i,h));
        p.lineTo(x,y);
        int duration=MergeTracker.travel(Board.gap(i,j))+(tracker.failures>0?40:0);
        GestureDescription.StrokeDescription move=new GestureDescription.StrokeDescription(p,0,duration,true);
        host.main.postDelayed(timeout,1800);
        send(move,()->{
            // Keep the same pointer down inside the target cell for multiple frames.
            Path hold=new Path();hold.moveTo(x,y);hold.lineTo(x+1,y);
            send(move.continueStroke(hold,0,tracker.failures>0?75:45,false),()->{
                host.main.removeCallbacks(timeout);
                dragFailures=0;
                if(index+1<b.batch)host.main.postDelayed(()->drag(b,w,h,index+1),25);
                else finishBatch(b,index+1);
            });
        });
    }
    void finishBatch(Board b,int completed){
        b.batch=completed;tracker.dragged(b);later(tracker.cooldown==0 && tracker.failures==0?b.nextDelay():130);
    }
    void send(GestureDescription.StrokeDescription stroke,Runnable next){
        if(!active())return;
        GestureDescription g=new GestureDescription.Builder().addStroke(stroke).build();
        boolean accepted=host.dispatchGesture(g,new AccessibilityService.GestureResultCallback(){
            public void onCancelled(GestureDescription ignored){cancelled();}
            public void onCompleted(GestureDescription ignored){if(active())next.run();}
        },host.main);
        if(!accepted)cancelled();
    }
    void cancelled(){
        if(!active())return;
        host.main.removeCallbacks(timeout);
        if(bubbles!=null){end("破泡中断");return;}
        if(++dragFailures>2){end("拖动中断");return;}
        tracker.rescan();host.rec.setText("重识别中");later(250);
    }
}
