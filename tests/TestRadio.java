package cn.local.wifipick;
import java.util.*;
public class TestRadio {
    static int count;
    static void check(boolean b) {if(!b) throw new AssertionError("case "+(count+1)); ++count;}
    static Radio.AP ap(String s,int m,int f,int r,boolean o,long a) {
        return new Radio.AP(s,"00:22:33:44:55:0"+m,f,r,o,a);
    }
    public static void main(String[] args) {
        check(Radio.is24(2412) && Radio.is24(2437) && Radio.is24(2462) && Radio.is24(2484));
        check(!Radio.is24(5765) && !Radio.is24(2413) && !Radio.is24(0));
        check(Radio.band(5765).equals("5 GHz") && Radio.band(5955).equals("6 GHz"));
        check(Radio.name("\"Campus\"").equals("Campus") && Radio.name("<unknown ssid>").equals(""));
        check(Radio.openLegacy("[ESS]") && !Radio.openLegacy("[WPA2-PSK-CCMP][ESS]") && !Radio.openLegacy("[OWE_TRANSITION][ESS]"));
        check(!Radio.safeName("campus\n") && !Radio.safeName("a\u202eb") && Radio.safeName("校园网"));
        check(!Radio.validMac("ff:ff:ff:ff:ff:ff") && !Radio.validMac("02:00:00:00:00:00") && Radio.validMac("00:13:10:85:fe:01"));
        List<Radio.AP> inputs=Arrays.asList(ap("Campus",1,2412,-60,true,1000),ap("Campus",2,2437,-53,true,2000),
                ap("Campus",3,2462,-55,true,500),ap("campus",4,2412,-1,true,0),ap("Campus",5,5765,-10,true,0),
                ap("Campus",6,2412,-20,false,2),ap("Campus",7,2412,-15,true,120001),ap("Campus",1,2412,-15,true,3000));
        List<Radio.AP> out=Radio.candidates("Campus",inputs);
        check(out.size()==3 && out.get(0).mhz==2437 && out.get(2).rssi==-60);
        check(Radio.candidates("",inputs).isEmpty());
        check(Radio.candidates("Another",inputs).isEmpty());
        Report r=new Report("Campus");
        r.line("ID: 1 SSID: \"Campus\" BSSID: 00:22:33:44:55:11");
        check(r.saved().equals("unknown"));
        r.line("WifiConfigManager - Configured networks Begin ----");
        r.line("ID: 1 SSID: \"Different\" BSSID: 00:22:33:44:55:11");
        check(r.saved().equals("unknown"));
        r.line("- DSBLE ID: 0 SSID: \"Campus\" PROVIDER-NAME: null BSSID: 00:22:33:44:55:0A FQDN: null");
        r.line("WifiConfigManager - Configured networks End ----");
        check(r.saved().equals("00:22:33:44:55:0a"));
        r.line("Dump of SoftApManager id=17");
        r.line("current StateMachine mode: StartedState");
        r.line("mIfaceIsUp: true");
        r.line("mOriginalModeConfiguration.targetMode: 1");
        r.line("mCurrentSoftApInfoMap {ap0=SoftApInfo{bandwidth= 1, frequency= 2412}}");
        check(r.bands().equals("2.4 GHz (2412 MHz)"));
        r.line("Stopped SoftApManagers: 1 total");
        r.line("mCurrentSoftApInfoMap {ap0=SoftApInfo{frequency= 5765}}");
        check(!r.bands().contains("5765"));
        check(Report.supportedName("Campus 2") && !Report.supportedName("-m") && !Report.supportedName("C; ls"));
        check(!Report.canTarget("add-suggestion <ssid> open [-b <bssid>]"));
        check(Report.canTarget("  connect-network <ssid> open [-b <bssid>]"));
        Report empty=new Report("Open");
        empty.line("WifiConfigManager - Configured networks Begin ----");
        empty.line("* ID: 1 SSID: \"Open\" PROVIDER-NAME: null BSSID: null FQDN: null");
        check(empty.saved().equals("any"));
        System.out.println("Radio tests OK: "+count);
    }
}
