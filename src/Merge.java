package app.ying.taploop;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.view.Display;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// One instance per user-started session. No screenshots go to disk.
final class Merge {
    final Loop host;
    final String game,geometry;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    Board candidate,previous;
    int unstable,misses,errors,count;
    volatile boolean closed;
    final Runnable timeout=()->end("识别超时");
    Merge(Loop service,String name){
        host=service;game=name;geometry=host.geometry();
    }
    void close(){
        closed=true;
        candidate=previous=null;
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
        if(active())host.main.postDelayed(this::scan,delay);
    }
    void scan(){
        if(!safe())return;
        host.main.postDelayed(timeout,5000);
        try{
            host.takeScreenshot(Display.DEFAULT_DISPLAY,host.getMainExecutor(),new AccessibilityService.TakeScreenshotCallback(){
                public void onFailure(int code){
                    if(!active())return;
                    host.main.removeCallbacks(timeout);
                    if(code==AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && errors++<3)later(850);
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
        if(b.top<0){end("未识别棋盘");return;}
        int[] loc=new int[2];host.bar.getLocationOnScreen(loc);
        if(loc[1]+host.bar.getHeight()>=b.top*w/Board.W && loc[1]<(b.top+864)*w/Board.W){
            end("请上移工具条");return;
        }
        if(previous!=null){
            if(!b.changedAfter(previous)){end("合成未生效");return;}
            previous=null;count++;
        }
        if(b.from<0){
            candidate=null;
            if(++misses<2)later(680);else end(count>0?"已合成 "+count:"无可配对");
            return;
        }
        misses=0;
        if(!b.samePair(candidate)){
            if(++unstable>5){end("画面不稳定");return;}
            candidate=b;later(640);return;
        }
        unstable=0;candidate=null;
        if(!safe())return;
        float k=w/(float)Board.W;
        Path p=new Path();
        p.moveTo(k*Board.x(b.from),k*b.y(b.from));
        p.lineTo(k*Board.x(b.to),k*b.y(b.to));
        GestureDescription gesture=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p,0,470)).build();
        host.main.postDelayed(timeout,3000);
        if(!host.dispatchGesture(gesture,new AccessibilityService.GestureResultCallback(){
            public void onCancelled(GestureDescription g){end("拖动中断");}
            public void onCompleted(GestureDescription g){
                if(!active())return;
                host.main.removeCallbacks(timeout);
                previous=b;later(1050);
            }
        },host.main))end("拖动失败");
    }
}
