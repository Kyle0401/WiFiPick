package cn.local.wifipick;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.location.LocationManager;
import android.net.*;
import android.net.wifi.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

@SuppressWarnings("deprecation")
public final class MainActivity extends Activity implements Bridge.Client {
    private static final int INK=0xff112e2b, GRAY=0xff516762, SEA=0xff006b5e, TINT=0xffe3f3ee,
        PAPER=0xffffffff, AMBER=0xff8d4908, DARK=0xff093f3c;
    private static final int PERM=11;
    private final Handler h=new Handler(Looper.getMainLooper());
    private WifiManager wifi;
    private ConnectivityManager cm;
    private SharedPreferences prefs;
    private ScrollView scroll;
    private LinearLayout page;
    private String name="",mac="",internet="",notice="",scanNote="",lastKey="";
    private boolean enabled, fine, loc, open, concurrent, checked, busy, foreground;
    private int freq;
    private List<Radio.AP> aps=Collections.emptyList();
    private long scanStart;
    private final Runnable timer=new Runnable(){
        @Override public void run(){ if(foreground){ read(false); h.postDelayed(this,2000); } }
    };
    private final WifiManager.ScanResultsCallback scans=new WifiManager.ScanResultsCallback(){
        @Override public void onScanResultsAvailable(){
            busy=false; scanNote=""; if(foreground)read(true);
        }
    };
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout.LayoutParams lp(int gap){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(gap);return p;
    }
    private GradientDrawable tile(int color,int r){
        GradientDrawable d=new GradientDrawable(); d.setColor(color);d.setCornerRadius(dp(r));return d;
    }
    private LinearLayout card(int color){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setBackground(tile(color,18));
        l.setPadding(dp(17),dp(16),dp(17),dp(16));page.addView(l,lp(13));return l;
    }
    private TextView label(LinearLayout parent,String s,int size,int color,boolean strong,int gap){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setIncludeFontPadding(false);v.setLineSpacing(dp(3),1);v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_LTR);
        if(strong)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);parent.addView(v,lp(gap));return v;
    }
    private void detail(LinearLayout c,String s){label(c,s,14,GRAY,false,7);}
    private void heading(LinearLayout c,String s){label(c,s,17,INK,true,0);}
    private void action(LinearLayout c,String s,boolean primary,Runnable fn){
        Button b=new Button(this);b.setAllCaps(false);b.setTextSize(15);b.setText(s);
        b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(primary?PAPER:SEA);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x26000000),
            tile(primary?SEA:TINT,12),null));
        b.setStateListAnimator(null);b.setElevation(0);b.setMinHeight(dp(48));b.setPadding(dp(9),dp(10),dp(9),dp(10));b.setOnClickListener(v->fn.run());
        c.addView(b,lp(11));
    }
    private void go(String... actions){
        for(String a:actions)try{startActivity(new Intent(a));return;}catch(RuntimeException ignored){}
        Toast.makeText(this,"请手动打开系统设置",Toast.LENGTH_LONG).show();
    }
    private void wlan(){go(Settings.ACTION_WIFI_SETTINGS,Settings.ACTION_SETTINGS);}
    private void hotspot(){go("android.settings.WIFI_TETHER_SETTINGS","android.settings.TETHER_SETTINGS",Settings.ACTION_WIRELESS_SETTINGS,Settings.ACTION_SETTINGS);}
    private void top(){scroll.post(()->scroll.scrollTo(0,0));}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);bridge=new Bridge(this,this);
        wifi=getApplicationContext().getSystemService(WifiManager.class);
        cm=getSystemService(ConnectivityManager.class); prefs=getSharedPreferences("selection",MODE_PRIVATE);requested=prefs.getString("suggestion","");
        scroll=new ScrollView(this);page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(19),dp(18),dp(28));scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        setContentView(scroll);
        try{concurrent=wifi.isStaApConcurrencySupported();checked=true;}catch(RuntimeException ignored){}
    }
    @Override public void onResume(){
        super.onResume();foreground=true;
        try{wifi.registerScanResultsCallback(getMainExecutor(),scans);}catch(RuntimeException ignored){}
        read(true);h.postDelayed(timer,2000);
    }
    @Override public void onPause(){
        foreground=false;h.removeCallbacks(timer);
        try{wifi.unregisterScanResultsCallback(scans);}catch(RuntimeException ignored){}
        super.onPause();
    }
    private boolean permission(){return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    private void request(){
        requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},PERM);
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] r){
        super.onRequestPermissionsResult(code,p,r);
        if(code==PERM){
            if(permission()){notice="";scan();}
            else{notice="未获得精确位置权限。请在应用权限里选择使用期间允许，并开启精确位置。";read(true);}
        }
    }
    private void scan(){
        if(!permission()){request();return;}
        if(!wifi.isWifiEnabled()){wlan();return;}
        if(!getSystemService(LocationManager.class).isLocationEnabled()){go(Settings.ACTION_LOCATION_SOURCE_SETTINGS);return;}
        try{busy=wifi.startScan();}catch(RuntimeException e){busy=false;}
        scanStart=SystemClock.elapsedRealtime();
        scanNote=busy?"正在扫描附近的接入点…":"系统暂未接受扫描，已使用两分钟内的结果。稍后再试。";
        read(true);
    }
    private String wifiStatus(){
        try{
            String status="尚未确认网络可用";
            for(Network n:cm.getAllNetworks()){
                NetworkCapabilities c=cm.getNetworkCapabilities(n);
                if(c==null || !c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
                if(c.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL))return "等待校园网认证";
                if(c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))return "系统已验证可上网";
                status="请检查校园网登录状态";
            }
            return status;
        }catch(RuntimeException e){return "请自行确认已联网";}
    }
    private boolean isOpen(ScanResult s){
        if(Build.VERSION.SDK_INT>=33){
            try{
                int[] t=s.getSecurityTypes();
                return t.length==1 && t[0]==WifiInfo.SECURITY_TYPE_OPEN;
            }catch(RuntimeException ignored){}
        }
        return Radio.openLegacy(s.capabilities);
    }
    private void read(boolean force){
        enabled=wifi.isWifiEnabled();loc=getSystemService(LocationManager.class).isLocationEnabled();
        fine=permission();name="";mac="";freq=0;open=false;internet="";
        long now=SystemClock.elapsedRealtime();
        if(busy && now-scanStart>12000){busy=false;scanNote="没有收到新的扫描结果。请稍后重试。";}
        List<Radio.AP> all=new ArrayList<>();
        if(enabled && loc && fine)try{
            WifiInfo i=wifi.getConnectionInfo();
            if(i!=null && i.getSupplicantState()==SupplicantState.COMPLETED){
                String n=Radio.name(i.getSSID());
                if(Radio.safeName(n)){ name=n; mac=i.getBSSID()==null?"":i.getBSSID().toLowerCase(Locale.ROOT);
                    freq=i.getFrequency();open=i.getCurrentSecurityType()==WifiInfo.SECURITY_TYPE_OPEN;
                    internet=wifiStatus();
                }
            }
            for(ScanResult s:wifi.getScanResults()){
                if(s.SSID==null || (!s.SSID.equals(name) && !s.SSID.equals(target())))continue;
                all.add(new Radio.AP(s.SSID,s.BSSID,s.frequency,s.level,isOpen(s),now-s.timestamp/1000));
            }
        }catch(RuntimeException e){scanNote="读取无线状态失败，请检查 Wi-Fi 与定位权限。";}
        aps=Radio.candidates(name.isEmpty()?target():name,all);
                if(submitted>0 && SystemClock.elapsedRealtime()-submitted<60000){
            String point=name.isEmpty()?"断开":Radio.band(freq)+" / "+shortMac(mac);
            if(!point.equals(lastSeen)){
                lastSeen=point;
                if(observed.length()<150)observed+=(observed.isEmpty()?"":" → ")+point;
            }
        }
        StringBuilder k=new StringBuilder().append(report).append(progress()).append(bridge.state()).append(requested).append(apRead).append(bridge.pending()).append(observed).append(enabled).append(fine).append(loc).append(name).append(mac)
          .append(freq).append(open).append(internet).append(scanNote).append(notice).append(target()).append(targetMac());
        for(Radio.AP a:aps)k.append(a.mac).append(a.rssi).append(a.mhz);
        if(force || !lastKey.contentEquals(k)){lastKey=k.toString();render();}
    }
    private String target(){return prefs.getString("name","");}
    private String targetMac(){return prefs.getString("mac","");}
    private String shortMac(String m){return Radio.validMac(m)?m.substring(9).toUpperCase(Locale.ROOT):"未知";}
    private String ch(int f){int n=ScanResult.convertFrequencyMhzToChannelIfSupported(f);return n>0?"信道 "+n:f+" MHz";}
    private boolean hasSelection(){return Radio.safeName(target()) && Radio.validMac(targetMac());}
    private Bridge bridge;
    private long submitted;
    private String report="",stamp="",observed="",lastSeen="";

    @Override public void onDestroy(){
        if(bridge!=null)bridge.close();
        super.onDestroy();
    }
    private void setup(){
        new AlertDialog.Builder(this).setTitle("在手机上启动 Shizuku")
          .setMessage("增强功能使用 Shizuku 的无线调试权限。它能以较高权限调用系统功能，请只授权可信应用。\n\n1. 从 Shizuku 官网安装并打开它。\n2. 根据“通过无线调试启动”的指引，在开发者选项中用配对码配对本机，然后点启动。\n3. 显示运行中后返回这里，重新点击检测或直连并授权。\n\n只在可信网络上配对，不分享配对码。用完可关闭无线调试并撤销授权。")
          .setPositiveButton("打开 Shizuku",(d,w)->{
              Intent i=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
              if(i!=null){try{startActivity(i);return;}catch(RuntimeException ignored){}}
              web("https://shizuku.rikka.app/zh-hans/download/");
          }).setNeutralButton("官方步骤",(d,w)->web("https://shizuku.rikka.app/zh-hans/guide/setup/"))
          .setNegativeButton("取消",null).show();
    }
    private void web(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(RuntimeException e){Toast.makeText(this,"请在浏览器访问 shizuku.rikka.app",Toast.LENGTH_LONG).show();}
    }
    @Override public boolean confirmStillValid(int op,String network,String addr){
        if(op==RadioService.CHECK||op==RadioService.INSPECT||op==RadioService.BAND)return true;
        read(false);
        if(!enabled || !fine || !loc || !hasSelection() || !network.equals(target()) || !addr.equals(targetMac())
          || !Report.supportedName(network))return false;
        if(op==RadioService.AUTO)return (name.isEmpty() || (name.equals(network) && open));
        if(!name.equals(network) || !open)return false;
        for(Radio.AP a:aps)if(a.mac.equals(addr))return true;
        return false;
    }
    private void prepare(int op){
        if(bridge.pending())return;
        read(true);
        boolean check=op==RadioService.CHECK,restore=op==RadioService.AUTO;
        String ssid=check&&!name.isEmpty()?name:target(),addr=targetMac();
        if(!Bridge.ready()){setup();return;}
        if(!check && !confirmStillValid(op,ssid,addr)){
            notice=restore?"请保持 Wi-Fi 开启，并先断开其他网络。":"请连接已选的开放校园网，重新扫描并选择附近的 2.4 GHz 信号。增强模式只支持常用英文名称。";
            read(true);top();return;
        }
        String msg=check?"只读检查系统 Wi-Fi 配置和正在广播的个人热点。结果只保留所选网络的接入点状态和热点频率。":
          "目标网络  "+ssid+"\n"+(restore?"取消指定接入点，允许系统重新选择频段。":"指定接入点  "+addr.toUpperCase(Locale.ROOT)+"\n请核对是学校开放网络。")+
          "\n\n将请求系统更新这个网络并连接。连接可能短暂中断或需要重新认证。使用固定 IP、代理、特殊 MAC 设置时请取消，以免覆盖。";
        new AlertDialog.Builder(this).setTitle(check?"只读检测":restore?"恢复自动选频？":"直连所选 2.4 GHz 接入点？")
          .setMessage(msg+"\n\n使用 Shizuku 的调试权限。不会重置网络，也不会切换 Wi-Fi 开关。")
          .setNegativeButton("取消",null).setPositiveButton(check?"检测":restore?"恢复":"直连",(d,w)->{
              notice="";report="";apRead="";submitted=0;observed="";lastSeen="";

              bridge.start(op,ssid,addr);read(true);top();
          }).show();
    }
    @Override public void done(int op,String ssid,String address,String value){
        String[] v=(value==null?"":value).split("\\|",-1);
        String code=v[0];
        if(op==RadioService.BAND || op==RadioService.INSPECT){
            stamp=android.text.format.DateFormat.format("HH:mm:ss",new java.util.Date()).toString();
            apBand=0;
            if(code.equals("inspect") && v.length==4){
                apBand=Integer.parseInt(v[1]);apChannel=Integer.parseInt(v[2]);apState=Integer.parseInt(v[3]);
                apRead="系统热点预设  ·  "+bandText(apBand);
                if(apState!=11)apRead+="。如要调整预设，请关闭热点再读取。";
                else if(apChannel!=0 || apBand<1 || apBand>3)apRead+="。保留已有多频段或固定信道配置。";
                else if(apBand==1)apRead+="。如实际发射 5 GHz，说明预设没有决定此时的发射频段。";
                else apRead+="。下方可尝试改为 2.4 GHz。";
                message("");return;
            }
            if(code.equals("applied") && v.length==2){
                apBand=Integer.parseInt(v[1]);apState=11;apChannel=0;
                if(apBand!=1)prefs.edit().remove("oldBand").apply();
                apRead="已回读到热点预设  ·  "+bandText(apBand)+"。请打开个人热点，用第二台手机核对实际频段。";
                message("");return;
            }
            if(code.equals("active")){message("设置未更改。请先关闭个人热点。");return;}
            if(code.equals("unsupported")||code.equals("refused")){message("系统未开放此配置接口。可关闭 WLAN，在个人热点设置中选择 2.4 GHz。");return;}
            if(code.equals("uncertain")||code.equals("same")||code.equals("changed")){message("请重新读取热点预设，核对是否生效。");return;}
        }
        switch(code){
            case "missing":notice="请启动 Shizuku 后重试。";break;
            case "permission":notice="未获授权。请在 Shizuku 的应用管理中确认权限。";break;
            case "uid":notice="仅支持通过无线调试启动的 Shizuku。没有执行操作。";break;
            case "changed":notice="当前网络或扫描结果有变化。重新连接原校园网并扫描后再试。";break;
            case "unsupported":notice="本机没有报告指定接入点的连接命令，未执行更改。";break;
            case "denied":notice="系统拒绝了直连请求。无需重置网络。";break;
            case "timeout":notice="操作超时。助手没有重发修改请求。可用另一台手机核实热点频段，无需重新配对。";break;
            case "lost":notice="助手服务连接中断，未重发请求。请先核对实际连接。";break;
            case "bindfail":notice="Shizuku 仍在运行，助手服务未能连接。请使用无需调试的网络建议，无须再次配对。";break;
            case "read":case "set":case "auto":
                if(v.length<3){notice="未能解析检测结果。";break;}
                String cfg=v[1].equals("any")?"自动选择":Radio.validMac(v[1])?
                    (v[1].equals(address) && ssid.equals(target())?"已指定所选尾号 ":"指定尾号 ")+shortMac(v[1]):"系统未提供可核实的记录";
                String ap=v[2].isEmpty()?"未读到正在广播的频率":"发射频段 "+v[2];
                stamp=android.text.format.DateFormat.format("HH:mm:ss",new java.util.Date()).toString();
                report="个人热点  ·  "+ap+(ssid.isEmpty()?"":"\n已存配置  ·  "+ssid+"  ·  "+cfg);
                if(op==RadioService.PICK){
                    submitted=SystemClock.elapsedRealtime();notice="";
                    prefs.edit().putBoolean("modified",true).apply();
                }else if(op==RadioService.AUTO){
                    notice=v[1].equals("any")?"已回读到自动选择配置。下次重连时系统可重新选频。":"已提交恢复请求。请核对已存配置，系统可能没有取消指定。";
                    if(v[1].equals("any"))prefs.edit().putBoolean("modified",false).apply();
                }else notice="";
                break;
            default:notice="系统未返回有效结果。请检查实际连接，不用重置。";
        }
        read(true);top();
    }
    private boolean advanced=false;
    private String requested="", apRead="";
    private int apBand,apChannel,apState;
    private void message(String text){
        notice=text;read(true);top();
    }
    private void askSuggestion(Radio.AP candidate){
        String msg=candidate.name+"   ·   "+ch(candidate.mhz)+"   ·   尾号 "+shortMac(candidate.mac)+
            "\n\n先关个人热点。确认是学校提供的开放 Wi-Fi 后，允许系统接收此建议。如果原网络也已保存，系统仍可能优先选它。\n\n不会忘记网络。替换旧建议可能暂时断开 Wi-Fi。";
        new AlertDialog.Builder(this).setTitle("建议连接这个 2.4 GHz 信号？").setMessage(msg)
            .setNegativeButton("取消",null)
            .setPositiveButton("提交建议",(d,w)->suggest(candidate)).show();
    }
    private void suggest(Radio.AP a){
        read(false);
        boolean fresh=false;
        for(Radio.AP b:aps)if(b.name.equals(a.name)&&b.mac.equals(a.mac))fresh=true;
        if(!fresh || !fine || !enabled || !loc || !a.open ||
          (!name.isEmpty()&&(!open||!name.equals(a.name)))){
            message("信号或当前连接有变化。请先重新扫描。");return;
        }
        try{
            WifiNetworkSuggestion suggestion=new WifiNetworkSuggestion.Builder()
              .setSsid(a.name).setBssid(MacAddress.fromString(a.mac)).build();
            List<WifiNetworkSuggestion> before=wifi.getNetworkSuggestions();
            if(!before.isEmpty() && !before.contains(suggestion)){
                int err=wifi.removeNetworkSuggestions(before);
                if(err!=WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS){message("旧建议未能取消，请在系统设置里检查 WLAN 控制权限。");return;}
                requested="";prefs.edit().remove("suggestion").apply();
            }
            int rc=before.contains(suggestion)?WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS:
                    wifi.addNetworkSuggestions(Collections.singletonList(suggestion));
            if(rc!=WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS){
                message(rc==WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_APP_DISALLOWED?
                  "系统不允许本应用建议 Wi-Fi。可在应用权限中查看 WLAN 控制权限。":
                  "系统没有接受连接建议（"+rc+"）。手机网络没有重置。");return;
            }
            requested=a.mac;
            prefs.edit().putString("suggestion",a.mac).putString("name",a.name)
              .putString("mac",a.mac).putInt("mhz",a.mhz).apply();
            submitted=SystemClock.elapsedRealtime();observed="";lastSeen="";report="";
            message("");
        }catch(RuntimeException e){message("系统限制了添加 Wi-Fi 建议。无需重新授权 Shizuku。");}
    }
    private void revokeSuggestion(){
        new AlertDialog.Builder(this).setTitle("撤销本应用的 Wi-Fi 建议？")
          .setMessage("若正在用这条建议联网，Wi-Fi 可能短暂断开。系统保存的校园网仍会保留。")
          .setNegativeButton("取消",null).setPositiveButton("撤销",(d,w)->{
            try{
                if(wifi.removeNetworkSuggestions(Collections.emptyList())!=WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS){
                    message("撤销请求未被接受。");return;
                }
                prefs.edit().remove("suggestion").apply();
                requested="";submitted=0;observed="";message("已撤销本应用的网络建议。");
            }catch(Exception e){message("系统未允许撤销。请检查 WLAN 控制权限。");}
          }).show();
    }
    private String bandText(int b){
        return b==1?"2.4 GHz":b==2?"5 GHz":b==3?"2.4 / 5 GHz 自动":"其他频段组合";
    }
    private void bandRequest(boolean restore){
        if(!Bridge.ready()){setup();return;}
        int desired=restore?prefs.getInt("oldBand",0):1;
        int from=apBand;
        if(from<1 || from>3 || desired<1 || desired>3 || from==desired || apState!=11 || apChannel!=0){
            message("请先关热点并读取预设。仅支持单频配置和自动信道。");return;
        }
        new AlertDialog.Builder(this).setTitle(restore?"恢复原来的热点频段？":"把个人热点预设为 2.4 GHz？")
          .setMessage(bandText(from)+" → "+bandText(desired)+"\n\n只调整系统个人热点的频段，保持名称和密码。请先关闭热点。部分系统共享 WLAN 时会覆盖预设，实际以另一台手机的测量为准。")
          .setNegativeButton("取消",null).setPositiveButton("确认",(d,w)->{
              if(!restore)prefs.edit().putInt("oldBand",from).apply();
              notice="";report="";apRead="";
              bridge.start(RadioService.BAND,String.valueOf(from),String.valueOf(desired));read(true);top();
          }).show();
    }
    private void inspect(){
        if(!Bridge.ready()){setup();return;}
        notice="";apRead="";report="";apBand=0;
        bridge.start(RadioService.INSPECT,"","");read(true);top();
    }
    private String progress(){
        if(submitted==0)return "";
        if(name.equals(target()) && Radio.is24(freq))return "手机已连接 2.4 GHz。现在开热点，用另一台手机确认发射频段。";
        if(!requested.isEmpty()){
            return SystemClock.elapsedRealtime()-submitted<15000?
                "已提交建议。若有系统通知，请允许连接。顶部显示手机实际连接。":
                "如果仍是 5 GHz，先关闭热点，再只关开一次 WLAN，等系统自动连接。若仍无效，撤销建议即可，不必重置。";
        }
        return SystemClock.elapsedRealtime()-submitted<13000?"正在核对实际连接。":
            "没有确认 2.4 GHz 连接。请关闭热点后再选频，若仍无效请恢复自动选频。";
    }
    private void toolsCard(){
        LinearLayout c=card(PAPER);heading(c,"可选工具  ·  "+bridge.state());
        if(bridge.pending()){detail(c,"请稍等，不需要重新配对。");return;}
        if(!advanced && !Bridge.ready()){
            detail(c,"用第二台手机测频和提交网络建议均不需要 Shizuku。");
            action(c,"展开高级选项",false,()->{advanced=true;read(true);});return;
        }
        if(!Bridge.ready()){action(c,"查看 Shizuku 说明",false,this::setup);return;}
        action(c,"检测正在发射的热点频段",false,()->prepare(RadioService.CHECK));
        action(c,"读取热点预设",false,this::inspect);
        if(apBand>0 && apBand<=3 && apChannel==0 && apState==11){
            if(apBand!=1)action(c,"预设 2.4 GHz 热点",true,()->bandRequest(false));
            else if(prefs.getInt("oldBand",0)>1)action(c,"恢复热点预设",false,()->bandRequest(true));
        }
        if(hasSelection() && enabled && fine && loc){
            detail(c,"校园网目标  ·  "+ch(prefs.getInt("mhz",0))+"  ·  "+shortMac(targetMac()));
            if(name.equals(target()) && open && requested.isEmpty())
                action(c,"尝试直连该接入点",false,()->prepare(RadioService.PICK));
            action(c,"恢复校园网自动选频",false,()->prepare(RadioService.AUTO));
        }
        detail(c,"助手操作超时无须重新配对。预设只代表系统配置，实际发射频段需在热点开启后检测。");
    }
    private void render(){
        page.removeAllViews();
        label(page,"校园网选频  3.0",24,INK,true,0);
        label(page,"在连接热点的那台手机上可直接看频段",14,GRAY,false,4);
        LinearLayout hero=card(DARK);
        label(hero,"此手机连接的 Wi-Fi",13,0xffade2d4,true,0);
        String state=!enabled?"Wi-Fi 已关闭":!fine?"等待授权":!loc?"定位已关闭":name.isEmpty()?"尚未连接":Radio.band(freq);
        label(hero,state,name.isEmpty()?26:33,PAPER,true,6);
        if(!name.isEmpty()){
            label(hero,name+"   ·   "+ch(freq)+"   ·   "+freq+" MHz",15,PAPER,true,7);
            label(hero,internet+"   ·   尾号 "+shortMac(mac),13,0xffbfe5de,false,7);
        }else label(hero,"上方只显示接收状态。",13,0xffbfe5de,false,6);
        String status=bridge.pending()?bridge.state():!notice.isEmpty()?notice:progress();
        if(!status.isEmpty()){
            LinearLayout a=card(0xfffff2df);
            label(a,status,14,AMBER,false,0);
        }
        if(!apRead.isEmpty() || !report.isEmpty()){
            LinearLayout a=card(TINT);heading(a,"上次检测  ·  "+stamp);
            if(!report.isEmpty())label(a,report,15,INK,false,8);
            if(!apRead.isEmpty())label(a,apRead,15,INK,false,8);
            detail(a,"切换 Wi-Fi 或热点后，请重新测量。");
        }
        if(!requested.isEmpty()){
            LinearLayout c=card(PAPER);
            heading(c,"已提交建议  ·  "+shortMac(requested));
            detail(c,"建议不会强制切换频段，也不会改掉系统原有的网络配置。");
            if(!bridge.pending())action(c,"撤销连接建议",false,this::revokeSuggestion);
        }
        if(!enabled || !fine || !loc){
            LinearLayout c=card(PAPER);
            if(!enabled){heading(c,"先连接 Wi-Fi");detail(c,"若开启个人热点后 Wi-Fi 关闭，请检查是否在使用移动数据。");action(c,"打开 WLAN 设置",true,this::wlan);}
            else if(!fine){heading(c,"允许读取 Wi-Fi 信息");
                detail(c,"Android 要求位置权限才能显示 Wi-Fi 名称和接入点。助手不读取定位坐标，不请求互联网权限。");
                action(c,"允许使用期间访问精确位置",true,this::request);
                action(c,"查看应用权限",false,()->{
                    try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}
                    catch(RuntimeException e){go(Settings.ACTION_SETTINGS);}
                });
            }else{heading(c,"打开系统定位即可扫描");action(c,"定位服务设置",true,()->go(Settings.ACTION_LOCATION_SOURCE_SETTINGS));}
            toolsCard();return;
        }
        if(name.isEmpty()){
            LinearLayout c=card(PAPER);heading(c,"等待 Wi-Fi 连接");action(c,"打开 WLAN 设置",true,this::wlan);
        }
        if(!name.isEmpty() && open){
            LinearLayout c=card(PAPER);
            heading(c,"同名 2.4 GHz 信号  ·  "+aps.size());
            detail(c,"先关个人热点。选择信号后，向 Android 提交连接建议，无需 Shizuku。信号由强到弱排列。");
            if(!scanNote.isEmpty())detail(c,scanNote);
            if(aps.isEmpty()&&!busy)detail(c,"暂时没有近期扫描结果。请刷新，或在 WLAN 设置里查看附近信号。");
            action(c,busy?"正在扫描…":"重新扫描",aps.isEmpty(),()->{if(!busy)scan();});
            if(!bridge.pending())for(Radio.AP a:aps){
                String title=ch(a.mhz)+"   ·   "+a.rssi+" dBm   ·   "+shortMac(a.mac);
                action(c,title,a==aps.get(0)&&!Radio.is24(freq),()->askSuggestion(a));
                if(a.mac.equals(mac))label(c,"当前连接",13,SEA,true,4);
            }
        }
        if(!name.isEmpty()){
            LinearLayout c=card(PAPER);
            if(!open){
                heading(c,Radio.is24(freq)?"已连接 2.4 GHz":"当前 Wi-Fi 频段");
                detail(c,Radio.is24(freq)?"如果这台手机连的是 Y33s 热点，确认可以上网后，在这台手机上打开向日葵配网。":"如果这台手机连的是 Y33s 热点，请检查 Y33s 发出的频段。此处不修改加密网络。");
            }else{
                heading(c,"给插座配网");
                detail(c,"先在 Y33s 上确认校园网能上网，再打开个人热点。另一台手机连上热点后，检查它显示的频段和联网状态。");
                action(c,"打开个人热点设置",false,this::hotspot);
            }
        }
        toolsCard();
        if(!observed.isEmpty())label(page,"本次连接记录  "+observed,13,GRAY,false,12);
        if(!bridge.pending())action(page,"打开 WLAN 设置",false,this::wlan);
    }
}
