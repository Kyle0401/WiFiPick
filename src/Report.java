package cn.local.wifipick;
import java.util.*;
import java.util.regex.*;

/** Reduces the Wi-Fi service dump to a single saved BSSID and live hotspot frequencies. */
final class Report {
    private boolean section, hotspot, up, started, tethered, historical;
    private final String marker;
    private static final Pattern FREQ=Pattern.compile("(?i)\\b(?:m?frequency|m?frequencyMhz)\\s*[:=]\\s*([0-9]{4})(?!\\d)");
    private final Set<String> matches=new HashSet<>();
    private final Set<Integer> down=new TreeSet<>();
    Report(String name){ marker=" SSID: \""+name+"\" "; }
    static boolean supportedName(String value){
        return value!=null && value.matches("[A-Za-z0-9][A-Za-z0-9_. -]{0,31}") && !value.endsWith(" ");
    }
    void line(String line){
        String s=line.trim();
        if(s.startsWith("WifiConfigManager - Configured networks Begin")) {section=true;return;}
        if(s.startsWith("WifiConfigManager - Configured networks End")) {section=false;return;}
        if(section && s.contains(marker) && s.matches("^[* +\\-]*(?:(?:DSBLE|ENABLED|DISABLED) )?ID: \\d+ SSID: .*")){
            int start=s.indexOf(" BSSID: ",s.indexOf(marker)+marker.length()-1);
            if(start>=0){
                String b=s.substring(start+8).split("\\s+",2)[0].toLowerCase(Locale.ROOT);
                if(Radio.validMac(b))matches.add(b);
                else if(b.equals("null")||b.equals("any"))matches.add("any");
            }
        }
        if(s.startsWith("Stopped SoftApManagers:") || s.startsWith("Previously active SoftApManagers"))historical=true;
        if(historical)return;
        if(s.startsWith("Dump of ")){
            hotspot=s.startsWith("Dump of SoftApManager");
            started=up=tethered=false;
        }
        if(!hotspot)return;
        if(s.startsWith("current StateMachine mode:"))started=s.endsWith("StartedState");
        if(s.startsWith("mRole:") && s.contains("SOFTAP_TETHERED"))tethered=true;
        if(s.startsWith("mOriginalModeConfiguration.targetMode:"))tethered=s.endsWith(" 1")||s.endsWith("TETHERED");
        if(s.startsWith("mIfaceIsUp:"))up=s.endsWith("true");
        if(s.startsWith("mCurrentSoftApInfoMap") && started && up && tethered){
            Matcher m=FREQ.matcher(s);
            while(m.find()){
                int f=Integer.parseInt(m.group(1));
                if(!Radio.band(f).equals("待确认"))down.add(f);
            }
        }
    }
    String saved(){return matches.size()==1?matches.iterator().next():"unknown";}
    String bands(){
        List<String> names=new ArrayList<>();
        for(int f:down)names.add(Radio.band(f)+" ("+f+" MHz)");
        return String.join("、",names);
    }
    static boolean canTarget(String help){
        for(String s:help.split("\n"))if(s.trim().startsWith("connect-network ") && s.contains("-b <bssid>"))return true;
        return false;
    }
}
