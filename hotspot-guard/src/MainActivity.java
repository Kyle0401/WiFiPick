package cn.local.hotspotguard;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.Manifest;
import java.util.*;
public final class MainActivity extends Activity{
    private Radio radio;
    private final Handler h=new Handler(Looper.getMainLooper());
    private TextView freq,summary,runState,reason,history,stats;
    private Button start;
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private LinearLayout.LayoutParams size(int gap){LinearLayout.LayoutParams o=new LinearLayout.LayoutParams(-1,-2);o.topMargin=dp(gap);return o;}
    private GradientDrawable fill(int col){GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(16));d.setColor(col);return d;}
    private LinearLayout box(LinearLayout p,int col){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setBackground(fill(col));
        row.setPadding(dp(17),dp(17),dp(17),dp(17));p.addView(row,size(14));return row;
    }
    private TextView text(LinearLayout p,String value,int sp,int col,boolean bold,int gap){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(sp);t.setTextColor(col);t.setIncludeFontPadding(false);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setLineSpacing(dp(3),1);p.addView(t,size(gap));return t;
    }
    private final Runnable monitor=new Runnable(){public void run(){refresh();h.postDelayed(this,1800);}};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);radio=new Radio(this);
        ScrollView sv=new ScrollView(this);LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);page.setPadding(dp(18),dp(21),dp(18),dp(32));
        sv.addView(page);setContentView(sv);
        int ink=0xff0b3532,gray=0xff506b67,white=0xffffffff;
        text(page,"热点守护",25,ink,true,0);
        text(page,"Y33s   /   UCAS   ·   2.4 GHz",14,gray,false,5);
        LinearLayout card=box(page,0xff083f3c);
        text(card,"校园网接收频段",14,0xffb5e4d5,true,0);
        freq=text(card,"正在读取",32,white,true,6);
        summary=text(card,"",14,0xffd2f2eb,false,8);
        LinearLayout action=box(page,white);
        runState=text(action,"",18,ink,true,0);
        reason=text(action,"",14,gray,false,7);
        start=new Button(this);start.setTextSize(16);start.setAllCaps(false);start.setElevation(0);start.setStateListAnimator(null);
        start.setMinHeight(dp(50));start.setOnClickListener(v->click());action.addView(start,size(12));
        stats=text(action,"",13,gray,false,11);
        LinearLayout events=box(page,white);text(events,"最近记录",16,ink,true,0);
        history=text(events,"",14,gray,false,8);
        text(page,"需启用精确位置才能识别 Wi-Fi 名称和接入点。只在本机处理，不读取坐标和密码。仅记录状态和时间。",13,gray,false,16);
        text(page,"手机重启后请重新打开并启动守护。热点关闭、移动数据开启或网络不符时暂停。",13,gray,false,10);
    }
    private void refresh(){
        Radio.State s=radio.read(true);
        boolean on=GuardService.running;
        freq.setText(!s.location?"等待权限":!s.ucas?"等待 UCAS":Policy.band(s.freq));
        summary.setText((s.ucas?s.freq+" MHz   ·   ":"")+"热点"+(s.hotspot?"已开启":"未确认开启")+"   ·   "+(s.noMobile?"流量已关":"请检查移动数据")
          +"\n"+(s.profile?s.pin?"已保存指定接入点":"未确认接入点绑定":"未读到已保存网络")+"   ·   "+(s.validated?"Wi-Fi 已联网":"待验证"));
        runState.setText(on?"守护中":"守护未开启");
        String desc="共享期间若切回 5 GHz，借助随机加密的临时配置重新选择 UCAS，随即移除临时配置。期间会短暂断网。";
        if(!s.location)desc="请打开系统定位，并允许本应用使用精确位置。";
        else if(!s.possible())desc=s.reason(s.id);
        else if(!s.pin)desc="还没有读到固定接入点，暂不重连。";
        reason.setText(on?GuardService.message:desc);
        start.setText(on?"停止守护":!radio.permission()?"允许读取 Wi-Fi":!s.location?"打开系统定位":"启动守护");
        start.setTextColor(on?0xff9e3c20:0xffffffff);start.setBackground(fill(on?0xffffede6:0xff006e5e));
        stats.setText("已观察到 "+radio.prefs.getInt("success",0)+" 次重连后回到 2.4 GHz");
        history.setText(radio.prefs.getString("history","尚无记录"));
    }
    private void click(){
        if(GuardService.running){
            radio.prefs.edit().putBoolean("active",false).apply();stopService(new Intent(this,GuardService.class));h.postDelayed(this::refresh,250);return;
        }
        if(!radio.permission()){requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},18);return;}
        Radio.State s=radio.read(true);
        if(!s.location){startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));return;}
        if(!"V2166A".equals(Build.MODEL)||!s.possible()||!s.pin){
            refresh();Toast.makeText(this,"请检查手机、位置、UCAS 绑定、移动数据和个人热点状态",Toast.LENGTH_LONG).show();return;
        }
        startForegroundService(new Intent(this,GuardService.class).setAction(GuardService.START).putExtra("target",s.id));
        h.postDelayed(this::refresh,400);
    }
    @Override public void onResume(){super.onResume();monitor.run();}
    @Override public void onPause(){h.removeCallbacks(monitor);super.onPause();}
}
