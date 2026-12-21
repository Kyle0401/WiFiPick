package cn.local.wifipick;

import android.os.IBinder;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Used only from the authorized user service. Only band, channel and state leave the service. */
final class Hotspot {
    private static final int OFF=11;
    private final Class<?> wifi=Class.forName("android.net.wifi.IWifiManager");
    private final Class<?> config=Class.forName("android.net.wifi.SoftApConfiguration");
    private final Object mgr;
    Hotspot()throws Exception{
        IBinder binder=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"wifi");
        mgr=Class.forName("android.net.wifi.IWifiManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,binder);
    }
    private int state()throws Exception{return (int)wifi.getMethod("getWifiApEnabledState").invoke(mgr);}
    private Object get()throws Exception{return wifi.getMethod("getSoftApConfiguration").invoke(mgr);}
    private int band(Object item)throws Exception{
        int[] bands=(int[])config.getMethod("getBands").invoke(item);
        return bands.length==1?bands[0]:-1;
    }
    private int channel(Object item)throws Exception{return (int)config.getMethod("getChannel").invoke(item);}
    static String perform(boolean write,int expected,int target){
        try{
            Hotspot ap=new Hotspot();
            Object original=ap.get();
            int band=ap.band(original),channel=ap.channel(original);
            if(!write)return "inspect|"+band+"|"+channel+"|"+ap.state();
            if(ap.state()!=OFF)return "active";
            if(band!=expected || channel!=0 || band<1 || band>3 || target<1 || target>3)return "changed";
            if(target==band)return "same";
            Class<?> builder=Class.forName("android.net.wifi.SoftApConfiguration$Builder");
            Object copy=builder.getConstructor(ap.config).newInstance(original);
            builder.getMethod("setBand",int.class).invoke(copy,target);
            Object update=builder.getMethod("build").invoke(copy);
            Method set=ap.wifi.getMethod("setSoftApConfiguration",ap.config,String.class);
            if(ap.state()!=OFF)return "active";
            if(!Boolean.TRUE.equals(set.invoke(ap.mgr,update,"com.android.shell")))return "refused";
            Thread.sleep(450);
            Object after=ap.get();
            return ap.band(after)==target && ap.channel(after)==0 ? "applied|"+target : "uncertain";
        }catch(InvocationTargetException e){
            return e.getCause() instanceof SecurityException ? "refused" : "unsupported";
        }catch(Exception | LinkageError e){return "unsupported";}
    }
}
