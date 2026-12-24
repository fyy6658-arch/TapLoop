package app.ying.taploop;
import android.accessibilityservice.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import org.json.JSONArray;
import static android.view.WindowManager.LayoutParams.*;

public class Loop extends AccessibilityService {
    static Loop live;
    final Handler main=new Handler(Looper.getMainLooper());
    WindowManager wm;
    WindowManager.LayoutParams pos,cover;
    LinearLayout bar;
    View layer;
    TextView rec,play,speed,clear;
    SharedPreferences prefs;
    String current="",target="",screen="";
    final Playback cursor=new Playback();
    int mode,rate=1;
    long last,confirm;
    float downX,downY;
    boolean busy;
    final float[] rates={.5f,1,2,5};
    final String[] names={"½×","1×","2×","5×"};
    JSONArray taps=new JSONArray();
    BroadcastReceiver lock=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){hide();}
    };
    protected void onServiceConnected(){
        if(live==this)return;
        live=this; wm=getSystemService(WindowManager.class);
        prefs=getSharedPreferences("local",0);
        registerReceiver(lock,new IntentFilter(Intent.ACTION_SCREEN_OFF));
        load(); show();
    }
    void load(){
        try { taps=new JSONArray(prefs.getString("t","[]")); }
        catch(Exception e){taps=new JSONArray();}
        screen=prefs.getString("s",""); target=prefs.getString("p","");
        cursor.restore(prefs.getInt("next",-1),taps.length());
        rate=prefs.getInt("r",1);
    }
    String geometry(){
        Point p=new Point(); Display d=wm.getDefaultDisplay(); d.getRealSize(p);
        return p.x+"x"+p.y+"/"+d.getRotation();
    }
    public void onAccessibilityEvent(AccessibilityEvent e){
        if(e.getPackageName()==null)return;
        String next=e.getPackageName().toString();
        if(next.equals(getPackageName()) && !Home.class.getName().contentEquals(String.valueOf(e.getClassName())))return;
        current=next;
        if(mode!=0 && !target.equals(next)) stop();
    }
    public void onInterrupt(){stop();}
    public void onDestroy(){
        if(live==this){hide();unregisterReceiver(lock);live=null;}
        super.onDestroy();
    }
    public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        if(bar!=null){hide();show();}
    }
    void tip(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView button(String title,int w,View.OnClickListener action){
        TextView t=new TextView(this); t.setGravity(Gravity.CENTER);
        t.setTextColor(-1); t.setTextSize(14); t.setText(title);
        t.setSingleLine(); t.setOnClickListener(action);
        bar.addView(t,dp(w),dp(46));return t;
    }
    WindowManager.LayoutParams params(int w,int h,int flags){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(w,h,TYPE_ACCESSIBILITY_OVERLAY,
            FLAG_NOT_FOCUSABLE|flags,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.LEFT|Gravity.TOP;return p;
    }
    void show(){
        if(bar!=null)return;
        bar=new LinearLayout(this);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xf016333b);bg.setCornerRadius(dp(18));bar.setBackground(bg);
        pos=params(-2,-2,0);pos.y=dp(72);
        TextView drag=button("⋮⋮",34,null);
        drag.setOnTouchListener((v,e)->{
            if(e.getAction()==0){downX=e.getRawX()-pos.x;downY=e.getRawY()-pos.y;}
            if(e.getAction()==2){
                Point size=new Point();wm.getDefaultDisplay().getSize(size);
                pos.x=Math.max(0,Math.min(size.x-bar.getWidth(),(int)(e.getRawX()-downX)));
                pos.y=Math.max(0,Math.min(size.y-bar.getHeight(),(int)(e.getRawY()-downY)));
                wm.updateViewLayout(bar,pos);
            }return true;
        });
        rec=button("",72,v->{if(mode==1)finishRecording();else if(mode==0)record();});
        play=button("",58,v->{if(mode==2)stop();else if(mode==0)begin();});
        // Pause on touch-down, before another injected gesture can cancel the button click.
        play.setOnTouchListener(new View.OnTouchListener(){
            boolean consumed;
            public boolean onTouch(View v,MotionEvent e){
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                    consumed=mode==2;
                    if(consumed)stop();
                }
                return consumed;
            }
        });
        speed=button("",44,v->{rate=(rate+1)%4;prefs.edit().putInt("r",rate).apply();render();});
        clear=button("清除",48,v->{
            if(mode!=0)return;
            long now=SystemClock.uptimeMillis();
            if(now>confirm){confirm=now+2200;tip("再点一次清除记录");return;}
            prefs.edit().remove("t").remove("p").remove("s").remove("next").apply();load();render();confirm=0;
        });
        button("×",38,v->hide()).setTextSize(23);
        wm.addView(bar,pos);render();
    }
    void render(){
        if(bar==null)return;
        rec.setText(mode==1?"完成 "+taps.length():taps.length()==0?"录制":"重录 "+taps.length());
        rec.setTextSize(taps.length()>=100?12:14);
        rec.setTextColor(mode==1?0xffffad9c:0xffffffff);
        play.setText(mode==2?"暂停":mode==0&&cursor.paused?"继续":"播放");play.setTextColor(mode==2?0xffffad9c:0xff76f3d6);
        rec.setAlpha(mode==2?.35f:1);play.setAlpha(mode==1||taps.length()==0?.4f:1);
        clear.setAlpha(mode==0?1:.35f);speed.setText(names[rate]);
    }
    void hide(){stop();if(bar!=null){wm.removeViewImmediate(bar);bar=null;}}
    void finishRecording(){
        if(mode==1 && taps.length()>0){
            prefs.edit().putString("t",taps.toString()).putString("s",screen)
                .putString("p",target).remove("next").apply();
        }
        stop();
    }
    void stop(){
        main.removeCallbacksAndMessages(null);busy=false;
        if(mode==2){
            cursor.pause();
            prefs.edit().putInt("next",cursor.next).apply();
        }
        if(layer!=null){wm.removeViewImmediate(layer);layer=null;}
        if(mode==1){
            cursor.reset();
            load(); // Unfinished or empty recordings leave the previous sequence intact.
        }
        mode=0;render();
    }
    void record(){
        if(current.isEmpty()||current.equals(getPackageName())){tip("请先切换到游戏");return;}
        confirm=0;cursor.reset();mode=1;target=current;screen=geometry();taps=new JSONArray();last=0;
        layer=new View(this);
        cover=params(-1,-1,FLAG_LAYOUT_IN_SCREEN);
        layer.setOnTouchListener(new View.OnTouchListener(){
            float x,y; boolean moved;
            public boolean onTouch(View v,MotionEvent e){
                if(busy)return true;
                if(e.getActionMasked()==0){x=e.getRawX();y=e.getRawY();moved=false;}
                if(e.getPointerCount()>1||Math.hypot(e.getRawX()-x,e.getRawY()-y)>dp(16))moved=true;
                if(e.getActionMasked()==1&&!moved&&e.getEventTime()-e.getDownTime()<600){
                    long now=e.getEventTime();
                    taps.put(new JSONArray().put(Math.round(x)).put(Math.round(y)).put(last==0?0:now-last));
                    last=now;render();busy=true;
                    cover.flags|=FLAG_NOT_TOUCHABLE;wm.updateViewLayout(layer,cover);
                    main.postDelayed(()->send(taps.length()-1),48);
                }
                return true;
            }
        });
        wm.removeViewImmediate(bar);wm.addView(layer,cover);wm.addView(bar,pos);render();
    }
    void begin(){
        confirm=0;load();
        if(taps.length()==0){tip("请先录制");return;}
        if(!target.equals(current)){tip("请切回录制时的应用");return;}
        if(!screen.equals(geometry())){tip("请恢复录制时的屏幕方向和分辨率");return;}
        cursor.start();mode=2;render();main.postDelayed(()->send(cursor.next),250);
    }
    void send(int i){
        if(mode==0 || !screen.equals(geometry()) || !target.equals(current)){stop();return;}
        JSONArray tap=taps.optJSONArray(i);
        int x=tap.optInt(0),y=tap.optInt(1);
        int[] loc=new int[2];bar.getLocationOnScreen(loc);
        if(new Rect(loc[0],loc[1],loc[0]+bar.getWidth(),loc[1]+bar.getHeight()).contains(x,y)){
            stop();tip("请把工具条移出点击位置");return;
        }
        Path path=new Path();path.moveTo(x,y);
        GestureDescription g=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,35)).build();
        int token=cursor.generation;long start=SystemClock.uptimeMillis();
        GestureResultCallback callback=new GestureResultCallback(){
            public void onCancelled(GestureDescription g){if(cursor.generation!=token)return;
                if(mode==2){
                    // Let a simultaneous press on Pause settle before changing the button.
                    main.postDelayed(()->{if(cursor.generation==token)stop();},180);
                }else stop();}
            public void onCompleted(GestureDescription g){
                if(cursor.generation!=token)return;
                if(mode==1){
                    cover.flags&=~FLAG_NOT_TOUCHABLE;wm.updateViewLayout(layer,cover);busy=false;
                    if(taps.length()>=1000)finishRecording();
                }else if(mode==2){
                    if(!cursor.complete(token,i,taps.length()))return;
                    int index=cursor.next;
                    long interval=index==0?500:taps.optJSONArray(index).optLong(2);
                    main.postAtTime(()->send(index),Math.max(SystemClock.uptimeMillis()+30,start+Math.round(interval/rates[rate])));
                }
            }
        };
        if(!dispatchGesture(g,callback,main)){stop();tip("系统未接受模拟点击");}
    }
}
