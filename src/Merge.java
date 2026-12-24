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
    long lastScan;
    int errors;
    volatile boolean closed;
    final Runnable timeout=()->end("识别超时");
    Merge(Loop service,String name){
        host=service;game=name;geometry=host.geometry();
    }
    void close(){
        closed=true;
        tracker.clear();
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
            Math.max(SystemClock.uptimeMillis()+delay,lastScan+530));
    }
    void scan(){
        if(!safe())return;
        lastScan=SystemClock.uptimeMillis();
        host.main.postDelayed(timeout,5000);
        try{
            host.takeScreenshot(Display.DEFAULT_DISPLAY,host.getMainExecutor(),new AccessibilityService.TakeScreenshotCallback(){
                public void onFailure(int code){
                    if(!active())return;
                    host.main.removeCallbacks(timeout);
                    if(code==AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && errors++<3)later(580);
                    else end("截屏失败 "+code);
                }
                public void onSuccess(AccessibilityService.ScreenshotResult shot){
                    HardwareBuffer buffer=shot.getHardwareBuffer();
                    if(!active()){buffer.close();return;}
                    worker.execute(()->read(buffer,shot.getColorSpace()));
                }
            });
        }catch(RuntimeException ex){end("无法截屏");}
    }
    void read(HardwareBuffer buffer,ColorSpace color){
        Bitmap hardware=null,soft=null,scaled=null;
        try{
            hardware=Bitmap.wrapHardwareBuffer(buffer,color);
            if(hardware==null)throw new IllegalStateException();
            int w=hardware.getWidth(),h=hardware.getHeight();
            int height=Math.round(h*(float)Board.W/w);
            if(height<1130 || height>2100){host.main.post(()->end("请竖屏游戏"));return;}
            soft=hardware.copy(Bitmap.Config.ARGB_8888,false);
            scaled=Bitmap.createScaledBitmap(soft,Board.W,height,true);
            int[] pixels=new int[Board.W*height];
            scaled.getPixels(pixels,0,Board.W,0,0,Board.W,height);
            if(closed)return;
            Board board=new Board(pixels);
            host.main.post(()->inspect(board,w,h));
        }catch(RuntimeException ex){host.main.post(()->end("识别失败"));}
        finally{
            if(scaled!=null && scaled!=soft)scaled.recycle();
            if(soft!=null)soft.recycle();
            if(hardware!=null)hardware.recycle();
            buffer.close();
        }
    }
    void inspect(Board b,int w,int h){
        if(!active())return;
        host.main.removeCallbacks(timeout);
        errors=0;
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
        if(!safe())return;
        float k=w/(float)Board.W;
        Path p=new Path();
        p.moveTo(k*Board.x(b.from),k*b.y(b.from));
        p.lineTo(k*Board.x(b.to),k*b.y(b.to));
        int cells=Math.max(Math.abs(b.from%7-b.to%7),Math.abs(b.from/7-b.to/7));
        int duration=90+5*cells;
        GestureDescription gesture=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p,0,duration)).build();
        host.main.postDelayed(timeout,3000);
        if(!host.dispatchGesture(gesture,new AccessibilityService.GestureResultCallback(){
            public void onCancelled(GestureDescription g){end("拖动中断");}
            public void onCompleted(GestureDescription g){
                if(!active())return;
                host.main.removeCallbacks(timeout);
                tracker.dragged(b);later(175);
            }
        },host.main))end("拖动失败");
    }
}
