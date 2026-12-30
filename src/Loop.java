package app.ying.taploop;
import android.accessibilityservice.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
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
    TextView rec,play,speed,clear,merge,pop;
    Merge session;
    String iconGame;
    Board.Book icons;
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
    boolean registered;
    // Playback stop() clears main; wake-up work must survive it.
    final Handler wake=new Handler(Looper.getMainLooper());
    final Runnable checkWindow=this::restoreBar;
    int attempts;
    long attachUntil;
    boolean sleeping;
    final DisplayManager.DisplayListener displayListener=new DisplayManager.DisplayListener(){
        public void onDisplayAdded(int id){}
        public void onDisplayRemoved(int id){}
        public void onDisplayChanged(int id){
            if(id!=Display.DEFAULT_DISPLAY || live!=Loop.this)return;
            if(!interactive())sleep();
            else if(sleeping || missing())queueRestore(90);
        }
    };
    BroadcastReceiver lock=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction()))sleep();
            else {attempts=0;queueRestore(75);}
        }
    };
    boolean interactive(){return getSystemService(PowerManager.class).isInteractive();}
    boolean unlocked(){
        return interactive() && !getSystemService(android.app.KeyguardManager.class).isKeyguardLocked();
    }
    boolean missing(){
        return bar==null || !bar.isAttachedToWindow() || bar.getVisibility()!=View.VISIBLE;
    }
    void queueRestore(long delay){
        wake.removeCallbacks(checkWindow);
        if(live==this && prefs.getBoolean("toolbar",true))wake.postDelayed(checkWindow,delay);
    }
    void sleep(){
        sleeping=true;attempts=0;
        wake.removeCallbacks(checkWindow);
        if(mode!=0)stop();
        if(bar!=null)bar.setVisibility(View.GONE);
        // Uptime-based check does not wake a suspended device.
        queueRestore(1500);
    }
    void restoreBar(){
        wake.removeCallbacks(checkWindow);
        if(live!=this)return;
        boolean wanted=prefs.getBoolean("toolbar",true);
        boolean exists=bar!=null;
        boolean attached=exists && bar.isAttachedToWindow();
        boolean shown=attached && bar.getVisibility()==View.VISIBLE;
        ToolbarRecovery.Action action=ToolbarRecovery.decide(true,wanted,unlocked(),
            exists,attached,shown,SystemClock.uptimeMillis()<attachUntil);
        switch(action){
            case REMOVE: hide();return;
            case HIDE:
                sleeping=true;
                if(mode!=0)stop();
                if(bar!=null)bar.setVisibility(View.GONE);
                queueRestore(interactive()?ToolbarRecovery.delay(attempts++):5000);
                return;
            case READY:
                sleeping=false;attempts=0;return;
            case REVEAL:
                bar.setVisibility(View.VISIBLE);
                render();break;
            case REBUILD:
                hide();show();break;
            case CREATE:
                show();break;
            case WAIT: break;
        }
        sleeping=false;
        queueRestore(ToolbarRecovery.delay(attempts++));
    }
    void visible(boolean wanted){
        prefs.edit().putBoolean("toolbar",wanted).apply();
        attempts=0;wake.removeCallbacks(checkWindow);
        if(wanted)restoreBar();else hide();
    }
    boolean foregroundActive;
    void keepAvailable(boolean wanted){
        if(foregroundActive==wanted)return;
        if(!wanted){
            stopForeground(STOP_FOREGROUND_REMOVE);
            foregroundActive=false;
            return;
        }
        // Promote only the system-bound service. Never start or re-enable it ourselves.
        try{
            String channel="toolbar";
            android.app.NotificationManager manager=getSystemService(android.app.NotificationManager.class);
            manager.createNotificationChannel(new android.app.NotificationChannel(channel,
                "工具条待命",android.app.NotificationManager.IMPORTANCE_LOW));
            Intent home=new Intent(this,Home.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            android.app.PendingIntent open=android.app.PendingIntent.getActivity(this,0,home,
                android.app.PendingIntent.FLAG_IMMUTABLE|android.app.PendingIntent.FLAG_UPDATE_CURRENT);
            android.app.Notification note=new android.app.Notification.Builder(this,channel)
                .setSmallIcon(getApplicationInfo().icon).setContentTitle("点循环 · 服务已连接")
                .setContentText("点此管理工具条和后台常驻").setContentIntent(open)
                .setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true).build();
            startForeground(101,note);
            foregroundActive=true;
        }catch(RuntimeException restricted){
            // Background promotion may be restricted. Home retries while visible.
            foregroundActive=false;
        }
    }
    protected void onServiceConnected(){
        super.onServiceConnected();
        if(live==this){restoreBar();return;}
        wm=getSystemService(WindowManager.class);
        prefs=getSharedPreferences("local",0);
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        if(!registered){
            if(Build.VERSION.SDK_INT>=33)registerReceiver(lock,filter,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(lock,filter);
            getSystemService(DisplayManager.class).registerDisplayListener(displayListener,wake);
            registered=true;
        }
        live=this;
        prefs.edit().putBoolean("connectedBefore",true).apply();
        keepAvailable(prefs.getBoolean("keepAvailable",true));
        load();restoreBar();
    }
    void detach(){
        if(live==this)live=null;
        keepAvailable(false);
        if(registered){
            unregisterReceiver(lock);
            getSystemService(DisplayManager.class).unregisterDisplayListener(displayListener);
            registered=false;
        }
        wake.removeCallbacksAndMessages(null);
        feedback.removeCallbacksAndMessages(null);
        hide();
    }
    @Override public boolean onUnbind(Intent intent){
        detach();
        return super.onUnbind(intent);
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
    // The last window event may be from a transient system panel. Only
    // consult the focused window's package, never traverse its content.
    String foreground(){
        try {
            for(AccessibilityWindowInfo w:getWindows()){
                if(!w.isFocused() || w.getType()==AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY)continue;
                if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)return "";
                AccessibilityNodeInfo root=w.getRoot();
                if(root==null)return "";
                CharSequence name=root.getPackageName();
                root.recycle();
                return name==null?"":name.toString();
            }
            AccessibilityNodeInfo root=getRootInActiveWindow();
            if(root==null)return "";
            CharSequence name=root.getPackageName();
            root.recycle();
            return name==null?"":name.toString();
        }catch(RuntimeException unavailable){return "";}
    }
    public void onAccessibilityEvent(AccessibilityEvent e){
        if(live!=this)return;
        if((sleeping || missing()) && prefs.getBoolean("toolbar",true) && unlocked()){
            if(sleeping || SystemClock.uptimeMillis()>=attachUntil)queueRestore(0);
        }
        if(e.getPackageName()==null)return;
        String next=e.getPackageName().toString();
        if(next.equals(getPackageName()) && !Home.class.getName().contentEquals(String.valueOf(e.getClassName())))return;
        if(mode==0)return;
        if(mode==3){
            if(session!=null && !session.game.equals(next))session.safe();
            return;
        }
        if(!target.equals(next)){
            current=foreground();
            if(!target.equals(current)){stop();tip("前台已变，请切回游戏");}
        }
    }
    public void onInterrupt(){if(mode!=0){stop();tip("系统中断，请重试");}}
    public void onDestroy(){
        detach();
        super.onDestroy();
    }
    public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        if(live==this){hide();queueRestore(140);}
    }
    final Handler feedback=new Handler(Looper.getMainLooper());
    void tip(String s){
        if(bar==null)return;
        feedback.removeCallbacksAndMessages(null);
        rec.setText(s);rec.setTextSize(11);rec.setSingleLine(false);rec.setMaxLines(2);
        rec.setAlpha(1);rec.setTextColor(0xffffd597);
        feedback.postDelayed(this::render,3500);
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView button(String title,int w,View.OnClickListener action){
        TextView t=new TextView(this); t.setGravity(Gravity.CENTER);
        t.setTextColor(-1); t.setTextSize(14); t.setText(title);
        t.setSingleLine(); t.setOnClickListener(action);
        int available=getResources().getDisplayMetrics().widthPixels;
        int width=Math.min(dp(w),available*w/384);
        if(!title.isEmpty())t.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        bar.addView(t,width,dp(46));return t;
    }
    WindowManager.LayoutParams params(int w,int h,int flags){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(w,h,TYPE_ACCESSIBILITY_OVERLAY,
            FLAG_NOT_FOCUSABLE|flags,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.LEFT|Gravity.TOP;return p;
    }
    void toggleMerge(boolean bubbles){
        if(mode==3){stop();tip("已停止");return;}
        if(mode!=0){tip("请先停止");return;}
        if(Build.VERSION.SDK_INT<30){tip("需安卓11+");return;}
        String game=foreground();
        if(game.isEmpty() || game.equals(getPackageName())){tip("请打开游戏");return;}
        confirm=0;mode=3;
        session=new Merge(this,game,bubbles);
        render();session.later(100);
    }
    void show(){
        if(bar!=null)return;
        bar=new LinearLayout(this);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xf016333b);bg.setCornerRadius(dp(18));bar.setBackground(bg);
        pos=params(-2,-2,0);pos.y=dp(72);
        TextView drag=button("⋮⋮",29,null);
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
        play=button("",62,v->{if(mode==2)stop();else if(mode==0)begin();else tip("请先完成录制");});
        // Pause on touch-down, before another injected gesture can cancel the button click.
        play.setOnTouchListener(new View.OnTouchListener(){
            boolean armed;
            public boolean onTouch(View v,MotionEvent e){
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        armed=mode!=2;
                        if(!armed)stop();
                        v.setBackgroundColor(0x445ef0d0);
                        break;
                    case MotionEvent.ACTION_UP:
                        v.setBackgroundColor(0);
                        if(armed && e.getX()>=0 && e.getX()<v.getWidth() && e.getY()>=0 && e.getY()<v.getHeight())v.performClick();
                        armed=false;
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        armed=false;v.setBackgroundColor(0);break;
                }
                return true;
            }
        });
        merge=button("合成",50,v->toggleMerge(false));
        pop=button("破泡",48,v->toggleMerge(true));
        speed=button("",39,v->{rate=(rate+1)%4;prefs.edit().putInt("r",rate).apply();render();});
        clear=button("清除",48,v->{
            if(mode!=0)return;
            long now=SystemClock.uptimeMillis();
            if(now>confirm){confirm=now+2200;tip("再点一次清除记录");return;}
            prefs.edit().remove("t").remove("p").remove("s").remove("next").apply();load();render();confirm=0;
        });
        button("×",32,v->visible(false)).setTextSize(23);
        bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){if(v==bar)attachUntil=0;}
            public void onViewDetachedFromWindow(View v){
                if(v==bar && live==Loop.this)queueRestore(250);
            }
        });
        attachUntil=SystemClock.uptimeMillis()+900;
        try{wm.addView(bar,pos);render();}
        catch(WindowManager.BadTokenException | WindowManager.InvalidDisplayException gone){bar=null;}
    }
    void render(){
        if(bar==null)return;
        feedback.removeCallbacksAndMessages(null);
        boolean popping=mode==3 && session!=null && session.bubbles!=null;
        pop.setText(popping?"停止":"破泡");
        pop.setTextColor(popping?0xffffad9c:0xff91e5ff);
        pop.setEnabled(mode==0||popping);
        pop.setAlpha(pop.isEnabled()?1:.35f);
        merge.setText(mode==3&&!popping?"停止":"合成");
        merge.setTextColor(mode==3&&!popping?0xffffad9c:0xffffd582);
        merge.setEnabled(mode==0||mode==3&&!popping);
        merge.setAlpha(merge.isEnabled()?1:.35f);
        play.setEnabled(mode!=3);rec.setEnabled(mode!=3);
        speed.setEnabled(mode!=3);speed.setAlpha(mode==3?.35f:1);
        rec.setSingleLine(true);
        rec.setText(mode==1?"完成 "+taps.length():taps.length()==0?"录制":"重录 "+taps.length());
        rec.setTextSize(taps.length()>=100?12:14);
        rec.setTextColor(mode==1?0xffffad9c:0xffffffff);
        play.setText(mode==2?"暂停":mode==0&&cursor.paused?"继续":"播放");play.setTextColor(mode==2?0xffffad9c:0xff76f3d6);
        rec.setAlpha(mode==2?.35f:1);play.setAlpha(mode==3||mode==1||taps.length()==0?.4f:1);
        if(mode==3)rec.setText("识别中");
        clear.setAlpha(mode==0?1:.35f);speed.setText(names[rate]);
    }
    void removeOverlay(View view){
        try{wm.removeViewImmediate(view);}catch(IllegalArgumentException alreadyRemoved){}
    }
    void hide(){
        stop();
        if(bar!=null){View old=bar;bar=null;removeOverlay(old);}
    }
    void finishRecording(){
        if(mode==1 && taps.length()>0){
            prefs.edit().putString("t",taps.toString()).putString("s",screen)
                .putString("p",target).remove("next").apply();
        }
        stop();
    }
    void stop(){
        main.removeCallbacksAndMessages(null);busy=false;
        if(session!=null){session.close();session=null;}
        if(mode==2){
            cursor.pause();
            prefs.edit().putInt("next",cursor.next).apply();
        }
        if(layer!=null){removeOverlay(layer);layer=null;}
        if(mode==1){
            cursor.reset();
            load(); // Unfinished or empty recordings leave the previous sequence intact.
        }
        mode=0;render();
    }
    void record(){
        current=foreground();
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

        if(!screen.equals(geometry())){tip("请恢复原屏幕方向");return;}
        cursor.start();mode=2;render();
        main.postDelayed(()->verifyAndSend(cursor.generation,0),180);
    }
    void verifyAndSend(int token,int attempt){
        if(mode!=2 || token!=cursor.generation)return;
        current=foreground();
        if(cursor.matches(target,current)){send(cursor.next);return;}
        if(attempt<2){
            main.postDelayed(()->verifyAndSend(token,attempt+1),180);
        }else{
            stop();tip(current.isEmpty()?"未识别前台":"请回原应用");
        }
    }
    void send(int i){
        if(mode==0)return;
        if(!screen.equals(geometry())){stop();tip("屏幕方向变化");return;}
        if(!cursor.matches(target,current)){stop();tip("请回原应用");return;}
        JSONArray tap=taps.optJSONArray(i);
        int x=tap.optInt(0),y=tap.optInt(1);
        int[] loc=new int[2];bar.getLocationOnScreen(loc);
        if(new Rect(loc[0],loc[1],loc[0]+bar.getWidth(),loc[1]+bar.getHeight()).contains(x,y)){
            stop();tip("工具条挡住点击点");return;
        }
        Path path=new Path();path.moveTo(x,y);
        GestureDescription g=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,35)).build();
        int token=cursor.generation;long start=SystemClock.uptimeMillis();
        Runnable timeout=()->{
            if(token==cursor.generation){stop();tip("点击超时，请重试");}
        };
        GestureResultCallback callback=new GestureResultCallback(){
            public void onCancelled(GestureDescription g){
                main.removeCallbacks(timeout);
                if(cursor.generation!=token)return;
                interruptedTap(token);
            }
            public void onCompleted(GestureDescription g){
                main.removeCallbacks(timeout);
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
        main.postDelayed(timeout,1800);
        if(!dispatchGesture(g,callback,main)){
            main.removeCallbacks(timeout);interruptedTap(token);
        }
    }
    void interruptedTap(int token){
        if(mode==2 && cursor.retry(token)){
            main.postDelayed(()->verifyAndSend(token,0),300);
        }else{
            stop();tip("点击中断，请重试");
        }
    }
}
