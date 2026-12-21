package cn.local.hotspotguard;
import android.Manifest;
import android.content.*;
import android.location.LocationManager;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.net.*;
import android.net.wifi.*;
import java.net.NetworkInterface;
import java.util.*;
@SuppressWarnings("deprecation")
final class Radio {
    final Context ctx;
    final WifiManager wifi;
    final SharedPreferences prefs;
    static final String AP="android.net.wifi.WIFI_AP_STATE_CHANGED";
    static final String NAME="UCAS";
    static final class State {
        boolean hotspot,location,wlan,ucas,open,noMobile,validated,profile,pin;
        int freq,id=-1;
        String reason(int target){
            return Policy.allowed(location,hotspot,wlan,noMobile,ucas && id==target && target>=0,open,freq);
        }
        boolean possible(){return ucas && open && id>=0 && location && wlan && noMobile && hotspot && (Policy.high(freq)||Policy.low(freq));}
    }
    Radio(Context ctx){
        this.ctx=ctx.getApplicationContext();
        wifi=this.ctx.getSystemService(WifiManager.class);
        prefs=this.ctx.getSharedPreferences("guard",0);
    }
    boolean permission(){return ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    boolean hotspot(){
        try{
            Object on=WifiManager.class.getMethod("isWifiApEnabled").invoke(wifi);
            if(Boolean.TRUE.equals(on))return true;
        }catch(Exception ignored){}
        try{
            NetworkInterface n=NetworkInterface.getByName("ap0");
            if(n!=null && n.isUp() && n.getInetAddresses().hasMoreElements())return true;
        }catch(Exception ignored){}
        try{
            Intent i=ctx.registerReceiver(null,new IntentFilter(AP));
            return i!=null && i.getIntExtra("wifi_state",-1)==13;
        }catch(Exception ignored){return false;}
    }
    State read(boolean full){
        State s=new State();
        try{
            s.wlan=wifi.isWifiEnabled();s.hotspot=hotspot();
            s.location=permission()&&ctx.getSystemService(LocationManager.class).isLocationEnabled();
            s.noMobile=Settings.Global.getInt(ctx.getContentResolver(),"mobile_data",-1)==0
                && Settings.Global.getInt(ctx.getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,-1)==0;
            if(!s.wlan || !s.location)return s;
            WifiInfo i=wifi.getConnectionInfo();
            if(i==null || i.getSupplicantState()!=SupplicantState.COMPLETED)return s;
            s.freq=i.getFrequency();s.id=i.getNetworkId();
            s.ucas=("\""+NAME+"\"").equals(i.getSSID())||NAME.equals(i.getSSID());
            s.open=Build.VERSION.SDK_INT>=31 && i.getCurrentSecurityType()==WifiInfo.SECURITY_TYPE_OPEN;
            ConnectivityManager cm=ctx.getSystemService(ConnectivityManager.class);
            NetworkCapabilities cap=cm.getNetworkCapabilities(cm.getActiveNetwork());
            s.validated=cap!=null && cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
              && !cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            if(full && s.ucas){
                List<WifiConfiguration> configs=wifi.getConfiguredNetworks();
                if(configs!=null)for(WifiConfiguration c:configs)if(c.networkId==s.id && ("\""+NAME+"\"").equals(c.SSID)){
                    s.profile=true;
                    s.pin=c.BSSID!=null && c.BSSID.matches("(?i)[a-f0-9]{2}(:[a-f0-9]{2}){5}") && !"02:00:00:00:00:00".equals(c.BSSID);
                }
            }
        }catch(RuntimeException ignored){}
        return s;
    }
}
