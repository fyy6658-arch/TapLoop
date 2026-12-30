package app.ying.taploop;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.provider.Settings;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
import android.content.ComponentName;
import android.net.Uri;
import android.os.SystemClock;
import android.content.SharedPreferences;
import android.view.accessibility.AccessibilityManager;
public class Home extends Activity {
    LinearLayout body;
    Button start,off;
    TextView status;
    boolean waiting,known;
    long since;
    Loop attempted;
    SharedPreferences prefs;
    final Runnable refreshTask=this::refresh;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView line(String s,int size,int color){
        TextView t=new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setLineSpacing(dp(4),1); t.setPadding(0,dp(12),0,dp(8));
        body.addView(t); return t;
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        prefs=getSharedPreferences("local",0);
        ScrollView page=new ScrollView(this);
        page.setBackgroundColor(0xfff3f8f7);
        body=new LinearLayout(this); body.setOrientation(1);
        body.setPadding(dp(26),dp(56),dp(26),dp(52)); page.addView(body);
        setContentView(page);
        int ink=0xff14393e,soft=0xff466567;
        line("T A P   L O O P    /    01",13,0xff007967);
        line("点循环",36,ink);
        line("录一次，让点击自动重复。",17,soft);
        start=new Button(this);
        GradientDrawable bg=new GradientDrawable(); bg.setColor(0xff00695c); bg.setCornerRadius(dp(16));
        start.setBackground(bg); start.setTextColor(-1); start.setTextSize(17);
        body.addView(start,-1,dp(56));
        status=line("",14,soft);
        start.setOnClickListener(v->{
            ToolbarRecovery.Access state=access();
            if(state==ToolbarRecovery.Access.CONNECTED){openBar();return;}
            if(state==ToolbarRecovery.Access.OFF){accessibility();return;}
            waiting=true;
            prefs.edit().putBoolean("toolbar",true).apply();
            refresh();
        });
        Switch keep=new Switch(this);
        keep.setText("后台常驻");keep.setTextSize(17);
        keep.setChecked(prefs.getBoolean("keepAvailable",true));
        keep.setOnCheckedChangeListener((button,on)->{
            prefs.edit().putBoolean("keepAvailable",on).apply();
            if(Loop.live!=null)Loop.live.keepAvailable(on);
            refresh();
        });
        body.addView(keep,-1,dp(48));
        line("开启后服务会用常驻通知保持待命。点 × 只隐藏工具条并停止操作，保留无障碍开关。",14,soft);
        off=new Button(this);
        off.setText("隐藏工具条并停止操作");
        body.addView(off);
        off.setOnClickListener(v->{
            waiting=false;
            prefs.edit().putBoolean("toolbar",false).apply();
            if(Loop.live!=null)Loop.live.visible(false);
            refresh();
        });
        Button power=new Button(this);power.setText("后台运行与电池设置");
        power.setOnClickListener(v->{
            try{startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
            catch(android.content.ActivityNotFoundException missing){
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
            }
        });
        body.addView(power);
        line("锁屏时自动停止操作，解锁后恢复工具条。若系统经常中断服务，可为点循环允许后台运行。",14,soft);
        line("智能合成    ·    安卓 11 及以上",19,ink);
        line("竖屏打开 7 列 9 行棋盘，工具条放到棋盘上方。点「合成」自动配对拖动，再点「停止」。仅合成时截屏，本机识别，不保存或上传画面。可能误配，请留意操作。",15,soft);
        line("合成会保留带绿勾的待提交物品和蓝泡泡。点「破泡」会逐个打破当前识别到的蓝泡泡，换取金币，操作不可撤销。再点「停止」可中止后续操作。",15,soft);
        line("01    进入游戏后点「录制」",19,ink);
        line("拖动 ⋮⋮ 移开工具条。依次轻点需要跳过和确认的位置，点「完成」。录制时每次轻点都会在游戏中执行一次。",15,soft);
        line("02    点「播放」开始循环",19,ink);
        line("同一按钮可暂停、继续。重录旁的数字是已保存的点击数。点倍速切换速度。单点默认每 0.5 秒一次，多点按录制节奏重复。",15,soft);
        line("03    使用后点 × 关闭工具条",19,ink);
        line("无障碍服务需要获取窗口内容权限，用于核对前台应用并模拟操作。仅本机保存最近一组坐标、时间和应用包名。请勿在输入密码或支付时录制。",15,soft);
        Button settings=new Button(this);
        settings.setText("管理系统无障碍设置");
        settings.setOnClickListener(v->accessibility());
        body.addView(settings);
    }
    void accessibility(){startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
    boolean enabled(){
        ComponentName me=new ComponentName(this,Loop.class);
        String list=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if(list!=null)for(String entry:list.split(":"))
            if(me.equals(ComponentName.unflattenFromString(entry)))return true;
        for(android.accessibilityservice.AccessibilityServiceInfo s:
            getSystemService(AccessibilityManager.class).getEnabledAccessibilityServiceList(
                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK))
            if(me.equals(ComponentName.unflattenFromString(s.getId())))return true;
        return false;
    }
    void openBar(){
        waiting=false;
        Loop.live.visible(true);
        if(Loop.live.bar!=null)moveTaskToBack(true);
        else status.setText("正在恢复工具条，请稍后再试。");
    }
    ToolbarRecovery.Access access(){
        boolean live=Loop.live!=null;
        boolean on=live || enabled();
        if(on)known=true;
        return ToolbarRecovery.access(live,on,known,SystemClock.elapsedRealtime()-since);
    }
    void refresh(){
        start.removeCallbacks(refreshTask);
        ToolbarRecovery.Access state=access();
        boolean connected=state==ToolbarRecovery.Access.CONNECTED;
        if(connected && attempted!=Loop.live){
            attempted=Loop.live;
            attempted.keepAvailable(prefs.getBoolean("keepAvailable",true));
        }
        if(connected && waiting){openBar();if(Loop.live.bar!=null)return;}
        if(state==ToolbarRecovery.Access.OFF)waiting=false;
        boolean showing=connected && Loop.live.bar!=null;
        off.setVisibility(showing || waiting?android.view.View.VISIBLE:android.view.View.GONE);
        off.setText(showing?"隐藏工具条并停止操作":"取消等待显示");
        switch(state){
            case CONNECTED:
                start.setText("显示悬浮工具条");
                status.setText(Loop.live.foregroundActive?"无障碍已连接 · 后台常驻中":
                    prefs.getBoolean("keepAvailable",true)?"无障碍已连接，系统限制了常驻。请检查后台运行设置。":"无障碍已连接");
                break;
            case OFF:
                start.setText("前往无障碍设置 · 启用点循环");
                status.setText("系统当前未显示点循环已启用");
                break;
            default:
                start.setText(waiting?"连接后自动显示工具条":"连接后显示工具条");
                status.setText(state==ToolbarRecovery.Access.STALLED?"开关已开启，系统尚未连接。请检查后台运行与电池设置。":
                    state==ToolbarRecovery.Access.CHECKING?"正在核对系统开关…":"开关已开启，正在等待系统连接…");
        }
        start.postDelayed(refreshTask,connected?1800:650);
    }
    protected void onResume(){
        super.onResume();
        known=prefs.getBoolean("connectedBefore",false) || prefs.contains("toolbar") || prefs.contains("t");
        since=SystemClock.elapsedRealtime();attempted=null;
        refresh();
    }
    protected void onPause(){start.removeCallbacks(refreshTask);waiting=false;super.onPause();}
}
