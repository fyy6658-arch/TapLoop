package app.ying.taploop;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.view.Display;
import android.os.SystemClock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// One instance per user-started session. No screenshots go to disk.
final class Merge {
    final Loop host;
    final String game,geometry;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final MergeTracker tracker=new MergeTracker();
    // The scaled scratch bitmap and the two pixel arrays are reused across
    // frames instead of being allocated for every screenshot.
    final BufferPool pool=new BufferPool();
    final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    Bitmap small;
    private volatile Board lastBoard;
    long lastScan;
    int errors,request,dragFailures;
    long captured;
    boolean reading;
    volatile boolean closed;
    final Runnable timeout=()->{
        if(!active())return;
        if(reading){request++;recover("识别超时");}
        else end("拖动超时");
    };
    Merge(Loop service,String name){
        host=service;game=name;geometry=host.geometry();
    }
    void close(){
        closed=true;
        lastBoard=null;
        tracker.clear();
        pool.clear();
        small=null;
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
            Math.max(SystemClock.uptimeMillis()+delay,lastScan+515));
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
                    if(code==AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ||
                        code==AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR)recover("截屏失败 "+code);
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
    void read(HardwareBuffer buffer,ColorSpace color,int token){
        Bitmap hardware=null;
        try{
            hardware=Bitmap.wrapHardwareBuffer(buffer,color);
            if(hardware==null)throw new IllegalStateException();
            int w=hardware.getWidth(),h=hardware.getHeight();
            int height=Math.round(h*(float)Board.W/w);
            if(height<1130 || height>2100){host.main.post(()->{if(token==request)end("请竖屏游戏");});return;}
            if(small==null || small.getHeight()!=height)
                small=Bitmap.createBitmap(Board.W,height,Bitmap.Config.ARGB_8888);
            // Scale straight into the scratch bitmap: no full-size copy and no
            // per-frame bitmap allocation.
            new Canvas(small).drawBitmap(hardware,new Rect(0,0,w,h),new Rect(0,0,Board.W,height),paint);
            // Each scan is submitted from the main thread, so the boards listed
            // here are exactly the ones still held after the previous inspect.
            int[] pixels=pool.acquire(Board.W*height,lastBoard,tracker.candidate,tracker.previous);
            small.getPixels(pixels,0,Board.W,0,0,Board.W,height);
            if(closed)return;
            Board board=new Board(pixels,lastBoard);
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
        switch(tracker.inspect(b)){
            case LOST: end("未识别棋盘");return;
            case EMPTY: end(tracker.count>0?"已合成 "+tracker.count:"无可配对");return;
            case UNCHANGED: end("合成未生效");return;
            case RETRY: host.rec.setText("重识别中");later(60);return;
            case WAIT: host.rec.setText("识别中");later(60);return;
            case DRAG: host.rec.setText("合成中");break;
            default: return;
        }
        drag(b,w,h,false);
    }
    void drag(Board b,int w,int h,boolean extra){
        if(!safe())return;
        if(SystemClock.uptimeMillis()-captured>450){tracker.rescan();later(40);return;}
        int i=extra?b.extraFrom:b.from,j=extra?b.extraTo:b.to;
        int x=b.screenX(j,w),y=b.screenY(j,h);
        Path p=new Path();
        p.moveTo(b.screenX(i,w),b.screenY(i,h));
        p.lineTo(x,y);
        int duration=68+10*Board.gap(i,j)+(tracker.failures>0?40:0);
        GestureDescription.StrokeDescription move=new GestureDescription.StrokeDescription(p,0,duration,true);
        host.main.postDelayed(timeout,1800);
        send(move,()->{
            // Keep the same pointer down inside the target cell for multiple frames.
            Path hold=new Path();hold.moveTo(x,y);hold.lineTo(x+1,y);
            send(move.continueStroke(hold,0,tracker.failures>0?75:45,false),()->{
                host.main.removeCallbacks(timeout);
                dragFailures=0;
                if(!extra && b.extraFrom>=0 && SystemClock.uptimeMillis()-captured<310){
                    host.main.postDelayed(()->{
                        if(!safe())return;
                        int[] xy=new int[2];host.bar.getLocationOnScreen(xy);
                        if(SystemClock.uptimeMillis()-captured<365 &&
                            (xy[1]+host.bar.getHeight()<b.top*w/Board.W || xy[1]>(b.top+864)*w/Board.W)){
                            drag(b,w,h,true);
                        }else finishSingle(b);
                    },45);
                }else if(!extra)finishSingle(b);
                else {tracker.dragged(b);later(130);}
            });
        });
    }
    void finishSingle(Board b){
        b.extraFrom=b.extraTo=-1;tracker.dragged(b);later(135);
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
        if(++dragFailures>2){end("拖动中断");return;}
        tracker.rescan();host.rec.setText("重识别中");later(250);
    }
}
