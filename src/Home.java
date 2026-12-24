package app.ying.taploop;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.provider.Settings;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
public class Home extends Activity {
    LinearLayout body;
    Button start;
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
        start.setOnClickListener(v->{
            if(Loop.live==null) startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            else { Loop.live.show(); moveTaskToBack(true); }
        });
        line("智能合成    ·    安卓 11 及以上",19,ink);
        line("竖屏打开 7 列 9 行棋盘，工具条放到棋盘上方。点「合成」自动配对拖动，再点「停止」。仅合成时截屏，本机识别，不保存或上传画面。可能误配，请留意操作。",15,soft);
        line("01    进入游戏后点「录制」",19,ink);
        line("拖动 ⋮⋮ 移开工具条。依次轻点需要跳过和确认的位置，点「完成」。录制时每次轻点都会在游戏中执行一次。",15,soft);
        line("02    点「播放」开始循环",19,ink);
        line("同一按钮可暂停、继续。重录旁的数字是已保存的点击数。点倍速切换速度。单点默认每 0.5 秒一次，多点按录制节奏重复。",15,soft);
        line("03    使用后点 × 关闭工具条",19,ink);
        line("无障碍服务需要获取窗口内容权限，用于核对前台应用并模拟操作。仅本机保存最近一组坐标、时间和应用包名。请勿在输入密码或支付时录制。",15,soft);
        Button off=new Button(this); off.setText("关闭无障碍服务");
        body.addView(off); off.setOnClickListener(v->{if(Loop.live!=null){Loop.live.hide();Loop.live.disableSelf();} start.postDelayed(this::refresh,500);});
    }
    void refresh(){start.setText(Loop.live==null?"前往无障碍设置 · 启用点循环":"显示悬浮工具条");}
    protected void onResume(){super.onResume();refresh();start.postDelayed(this::refresh,600);}
}
