package cn.local.wifipick;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import rikka.shizuku.Shizuku;

/** One foreground session. Reuse a live user service, never replay mutating requests. */
final class Bridge {
    interface Client {
        void done(int op,String ssid,String addr,String result);
        boolean confirmStillValid(int op,String ssid,String addr);
    }
    private final Client ui;
    private final Context ctx;
    private final Handler main=new Handler(Looper.getMainLooper());
    private Shizuku.UserServiceArgs args;
    private static final int GRANT=158;
    private String net,mac;
    private int task,token,phase,attempt,serial;
    private boolean closed;
    private ServiceConnection conn;
    private IBinder remote;
    private final Runnable idle=()->{if(task==0)release();};
    private final Runnable timeout=()->{
        if(phase==1){finish("permission");return;}
        if(phase==2){bindingProblem();return;}
        // A late reply could still correspond to an applied change. Never repeat the command.
        release();finish("timeout");
    };
    private final Shizuku.OnRequestPermissionResultListener grant=(r,status)->{
        if(r!=GRANT||task==0||closed||phase!=1)return;
        if(status==PackageManager.PERMISSION_GRANTED)connect();
        else finish("permission");
    };
    Bridge(Context context,Client client){
        ui=client;ctx=context.getApplicationContext();
        Shizuku.addRequestPermissionResultListener(grant);
    }
    static boolean ready(){try{return Shizuku.pingBinder();}catch(Throwable e){return false;}}
    boolean pending(){return task!=0;}
    boolean live(){return remote!=null && remote.isBinderAlive();}
    String state(){
        if(phase==1)return "等待你授权";
        if(phase==2)return attempt==1?"正在连接助手服务":"正在重新连接助手服务";
        if(phase==3)return "正在读取系统结果";
        return !ready()?"Shizuku 未运行":live()?"已连接，可连续操作":"Shizuku 可用";
    }
    void start(int code,String ssid,String address){
        if(pending()||closed)return;
        main.removeCallbacks(idle);
        task=code;net=ssid;mac=address;attempt=0;token++;
        try{
            if(!ready()){release();finish("missing");return;}
            if(Shizuku.getUid()!=2000){finish("uid");return;}
            if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){
                phase=1;main.postDelayed(timeout,45000);Shizuku.requestPermission(GRANT);
            }else connect();
        }catch(Throwable e){finish("permission");}
    }
    private void connect(){
        if(closed||task==0)return;
        main.removeCallbacks(timeout);
        if(live()){send(remote);return;}
        release();
        if(!ready()){finish("missing");return;}
        phase=2;attempt++;
        final int current=++serial;
        // Different service tags avoid reusing a stale entry in older managers after a dead binding.
        args=new Shizuku.UserServiceArgs(new ComponentName(ctx,RadioService.class))
            .daemon(false).version(3).tag("pick3."+Long.toHexString(SystemClock.elapsedRealtimeNanos()))
            .debuggable(false).processNameSuffix("wifi_pick");
        conn=new ServiceConnection(){
            @Override public void onServiceConnected(ComponentName name,IBinder service){
                main.post(()->{
                    if(closed||serial!=current||task==0||phase!=2)return;
                    if(service==null||!service.isBinderAlive()){bindingProblem();return;}
                    remote=service;send(service);
                });
            }
            @Override public void onServiceDisconnected(ComponentName name){
                main.post(()->{
                    if(closed||serial!=current)return;
                    if(phase==2)bindingProblem();
                    else{release();if(phase==3)finish("lost");}
                });
            }
        };
        main.postDelayed(timeout,5500);
        try{Shizuku.bindUserService(args,conn);}catch(Throwable e){bindingProblem();}
    }
    private void bindingProblem(){
        if(closed||phase!=2)return;
        main.removeCallbacks(timeout);release();
        if(!ready())finish("missing");
        else if(attempt<2)connect();
        else finish("bindfail");
    }
    private void send(IBinder endpoint){
        main.removeCallbacks(timeout);
        if(!ui.confirmStillValid(task,net,mac)){finish("changed");return;}
        phase=3;main.postDelayed(timeout,15000);
        final int seq=token,code=task;
        final String ssid=net,address=mac;
        new Thread(()->{
            Parcel input=Parcel.obtain(),reply=Parcel.obtain();
            String result;
            try{
                input.writeInterfaceToken(RadioService.TOKEN);
                input.writeString(ssid);input.writeString(address);
                if(!endpoint.transact(code,input,reply,0))throw new RemoteException();
                reply.readException();result=reply.readString();
            }catch(Throwable e){result="lost";}
            finally{input.recycle();reply.recycle();}
            final String value=result;
            main.post(()->{
                if(!closed && phase==3 && seq==token){
                    if("lost".equals(value))release();
                    finish(value);
                }
            });
        },"wifi-check").start();
    }
    private void release(){
        ++serial;remote=null;
        ServiceConnection old=conn;conn=null;
        if(old!=null)try{Shizuku.unbindUserService(args,old,true);}catch(Throwable ignored){}
    }
    private void finish(String result){
        if(task==0)return;
        main.removeCallbacks(timeout);int op=task;task=0;phase=0;
        main.removeCallbacks(idle);main.postDelayed(idle,180000);
        if(!closed)ui.done(op,net,mac,result);
    }
    void close(){
        closed=true;main.removeCallbacksAndMessages(null);release();
        Shizuku.removeRequestPermissionResultListener(grant);
    }
}
