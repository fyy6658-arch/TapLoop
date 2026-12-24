package app.ying.taploop;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.provider.Settings;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
import android.content.ComponentName;
import android.net.Uri;
import android.app.AlertDialog;
import android.view.accessibility.AccessibilityManager;
public class Home extends Activity {
    LinearLayout body;
    Button start,off;
    TextView status;
    boolean waiting;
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
            if(Loop.live!=null){openBar();return;}
            if(enabled()){
                waiting=true;
                getSharedPreferences("local",0).edit().putBoolean("toolbar",true).apply();
                refresh();
            }else accessibility();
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
        line("01    进入游戏后点「录制」",19,ink);
        line("拖动 ⋮⋮ 移开工具条。依次轻点需要跳过和确认的位置，点「完成」。录制时每次轻点都会在游戏中执行一次。",15,soft);
        line("02    点「播放」开始循环",19,ink);
        line("同一按钮可暂停、继续。重录旁的数字是已保存的点击数。点倍速切换速度。单点默认每 0.5 秒一次，多点按录制节奏重复。",15,soft);
        line("03    使用后点 × 关闭工具条",19,ink);
        line("无障碍服务需要获取窗口内容权限，用于核对前台应用并模拟操作。仅本机保存最近一组坐标、时间和应用包名。请勿在输入密码或支付时录制。",15,soft);
        off=new Button(this);
        body.addView(off);
        off.setOnClickListener(v->{
            if(Loop.live==null){accessibility();return;}
            new AlertDialog.Builder(this).setTitle("关闭点循环无障碍服务？")
                .setMessage("仅隐藏工具条请点 ×。关闭服务后，下次需要手动开启。")
                .setNegativeButton("取消",null).setPositiveButton("关闭服务",(d,n)->{
                    if(Loop.live!=null)Loop.live.disableSelf();
                }).show();
        });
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
    void refresh(){
        start.removeCallbacks(refreshTask);
        boolean connected=Loop.live!=null;
        boolean on=connected || enabled();
        if(!on)waiting=false;
        if(connected && waiting){openBar();if(Loop.live.bar!=null)return;}
        start.setText(connected?"显示悬浮工具条":on?"等待连接后显示工具条":"前往无障碍设置 · 启用点循环");
        status.setText(connected?"无障碍服务已连接":on?(waiting?"正在等待系统重新连接…":"开关已开启，等待系统连接。无需重复授权。"):"无障碍服务未开启");
        off.setText(connected?"关闭无障碍服务":"查看无障碍设置");
        start.postDelayed(refreshTask,connected?1800:650);
    }
    protected void onResume(){super.onResume();refresh();}
    protected void onPause(){start.removeCallbacks(refreshTask);waiting=false;super.onPause();}
}
