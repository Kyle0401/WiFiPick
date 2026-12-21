package cn.local.hotspotguard;
import android.app.*;
import android.content.*;
import android.net.wifi.*;
import android.os.*;
import java.util.*;
import java.text.SimpleDateFormat;

@SuppressWarnings("deprecation")
public final class GuardService extends Service {
    static final String STOP="cn.local.hotspotguard.STOP",START="cn.local.hotspotguard.START";
    static final String CH="watch";
    static volatile boolean running;
    static volatile String message="尚未启动";
    private Radio radio;
    private NotificationManager nm;
    private Handler handler;
    private HandlerThread worker;
    private PowerManager.WakeLock pulse;
    private volatile boolean stopped,mending;
    private int target=-1, failures=0;
    private long highSince=-1,lastTry=-1,startedAt=-1;
    private String lastMessage="";
    private final Runnable tick=this::step;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){ if(!stopped && running)handler.post(()->{if(!mending)schedule(1000);}); }
    };
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();radio=new Radio(this);nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH,"热点守护状态",NotificationManager.IMPORTANCE_LOW));
        worker=new HandlerThread("UCAS-monitor");worker.start();handler=new Handler(worker.getLooper());
        pulse=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"HotspotGuard:reconnect");
        pulse.setReferenceCounted(false);
        IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);f.addAction(Radio.AP);f.addAction(WifiManager.RSSI_CHANGED_ACTION);
        registerReceiver(receiver,f);
    }
    private Notification notice(String text){
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent end=PendingIntent.getService(this,2,new Intent(this,GuardService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CH).setContentTitle("热点守护 · UCAS").setContentText(text)
            .setOnlyAlertOnce(true).setOngoing(true).setShowWhen(false).setSmallIcon(R.drawable.status)
            .setContentIntent(open).addAction(new Notification.Action.Builder(null,"停止守护",end).build()).build();
    }
    @Override public int onStartCommand(Intent i,int flags,int start){
        if(i!=null && STOP.equals(i.getAction())){
            stopped=true;radio.prefs.edit().putBoolean("active",false).apply();stopSelf();return START_NOT_STICKY;
        }
        if(i!=null && START.equals(i.getAction())){
            target=i.getIntExtra("target",-1);
            radio.prefs.edit().putInt("net",target).putBoolean("active",true).apply();
        }else target=radio.prefs.getInt("net",-1);
        if(!radio.prefs.getBoolean("active",false) || target<0 || !"V2166A".equals(Build.MODEL)){stopSelf();return START_NOT_STICKY;}
        if(!running){
            running=true;message="检查 WLAN 和热点";startForeground(24,notice(message));
            handler.post(()->{log("启动守护");try{clearTemporary();}catch(RuntimeException ignored){} schedule(0);});
        }
        return START_STICKY;
    }
    private void log(String msg){
        String time=new SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date());
        String list=time+"  "+msg+"\n"+radio.prefs.getString("history","");
        int n=0;for(int i=0;i<list.length();i++)if(list.charAt(i)=='\n' && ++n==16){list=list.substring(0,i);break;}
        radio.prefs.edit().putString("history",list).apply();
    }
    private void update(String s){
        if(stopped)return;
        message=s;
        if(!s.equals(lastMessage)){lastMessage=s;nm.notify(24,notice(s));}
    }
    private void schedule(long ms){
        if(!stopped){handler.removeCallbacks(tick);handler.postDelayed(tick,ms);}
    }
    private void release(){if(pulse.isHeld())try{pulse.release();}catch(RuntimeException ignored){}}
    private void finishAttempt(boolean healthy,long now){
        mending=false;release();
        if(healthy){
            int sec=(int)((now-startedAt)/1000);
            log("回到 2.4 GHz，用时 "+sec+" 秒");
            radio.prefs.edit().putInt("success",radio.prefs.getInt("success",0)+1).apply();
        }else{
            failures=Math.min(4,failures+1);log("本次未确认回到 2.4 GHz");
        }
        update(healthy?"已回到 2.4 GHz":"等待重连结果，暂缓重试");
        schedule(4000);
    }
    // Re-select the saved WLAN through a temporary, randomly named, encrypted
    // profile. Direct reconnect() reuses stale association state on MT6833.
    private boolean refreshProfile(){
        Radio.State first=radio.read(true);
        if(!first.reason(target).isEmpty()||!first.pin||!first.profile||stopped)return false;
        String key="\"HG-"+UUID.randomUUID().toString().replace("-","").substring(0,26)+"\"";
        WifiConfiguration temp=new WifiConfiguration();
        temp.SSID=key;temp.hiddenSSID=false;
        temp.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK);
        temp.preSharedKey="\""+UUID.randomUUID().toString().replace("-","")+"\"";
        if(!radio.prefs.edit().putString("pendingProfile",key).commit())return false;
        int id=-1;boolean chosen=false;boolean accepted=false;
        try{
            id=radio.wifi.addNetwork(temp);
            if(id<0||id==target){log("系统不允许创建临时配置");return false;}
            if(stopped||!radio.read(false).reason(target).isEmpty())return false;
            chosen=radio.wifi.enableNetwork(id,true);
            if(!chosen){log("切换请求未受理");return false;}
            SystemClock.sleep(1150);
        }finally{
            try{
                if(chosen && radio.wifi.isWifiEnabled()){
                    Radio.State after=radio.read(false);
                    if(after.id<0 || after.id==id || after.id==target){
                        accepted=radio.wifi.enableNetwork(target,true);
                        if(!accepted)radio.wifi.reconnect();
                    }
                }
            }finally{
                if(id>=0 && id!=target && radio.wifi.removeNetwork(id)){
                    radio.prefs.edit().remove("pendingProfile").apply();
                }else if(!clearTemporary()){
                    log("未能确认清理，暂停自动操作");
                }
            }
        }
        log(accepted?"已请求重新选择 UCAS":"等待系统自动选择");
        return chosen;
    }
    private boolean clearTemporary(){
        String k=radio.prefs.getString("pendingProfile","");
        if(k.isEmpty())return true;
        if(!k.matches("\"HG-[a-f0-9]{26}\""))return false;
        List<WifiConfiguration> list=radio.wifi.getConfiguredNetworks();
        if(list==null||list.isEmpty())return false;
        for(WifiConfiguration c:list){
            if(k.equals(c.SSID) && c.networkId!=target){
                if(!radio.wifi.removeNetwork(c.networkId))return false;
            }
        }
        radio.prefs.edit().remove("pendingProfile").apply();
        return true;
    }
    private void step(){
        if(stopped)return;
        try{
            long now=SystemClock.elapsedRealtime();
            Radio.State s=radio.read(false);
            if(mending){
                if(s.id==target && s.ucas && Policy.low(s.freq)){finishAttempt(true,now);return;}
                if(now-startedAt>=22000){finishAttempt(false,now);return;}
                update("等待指定网络重连");schedule(1800);return;
            }
            String reason=s.reason(target);
            if(!reason.isEmpty()){
                highSince=-1;
                if(Policy.low(s.freq) && s.id==target && s.ucas && s.hotspot && s.noMobile){
                    if(lastTry<0 || now-lastTry>120000)failures=0;
                    update(s.validated?"2.4 GHz · WLAN 已联网":"2.4 GHz · 等待网络验证");
                }else update("待机 · "+reason);
                schedule(s.hotspot?6500:20000);return;
            }
            if(lastTry>=0 && now-lastTry<Policy.delay(failures)){
                update("仍在 5 GHz · 重试间隔内");schedule(4500);return;
            }
            if(highSince<0){highSince=now;update("检测到 5 GHz，复查中");schedule(3000);return;}
            if(now-highSince<2800){schedule(2800-(now-highSince));return;}
            highSince=-1;
            if(stopped)return;
            Radio.State check=radio.read(true);
            if(!check.reason(target).isEmpty()){schedule(2000);return;}
            if(!clearTemporary()){update("等待清理临时配置");schedule(30000);return;}
            if(!check.profile||!check.pin){update("未确认指定接入点，暂停重连");schedule(30000);return;}
            if(lastTry>=0 && now-lastTry<60000)failures=Math.min(4,failures+1);
            lastTry=startedAt=now;
            if(stopped)return;
            pulse.acquire(25000L);
            mending=true;update("5 GHz · 正在重新连接 UCAS");log("确认 5 GHz，开始重连");
            if(!refreshProfile()){
                failures=4;finishAttempt(false,now);return;
            }
            schedule(1600);
        }catch(RuntimeException e){
            release();highSince=-1;mending=false;failures=4;lastTry=SystemClock.elapsedRealtime();
            update("系统未允许本次操作");log("操作异常 "+e.getClass().getSimpleName());schedule(30000);
        }
    }
    @Override public void onDestroy(){
        stopped=true;running=false;message="守护已停止";unregisterReceiver(receiver);
        handler.removeCallbacksAndMessages(null);handler.post(()->{release();log("停止守护");});
        worker.quitSafely();stopForeground(true);super.onDestroy();
    }
}
