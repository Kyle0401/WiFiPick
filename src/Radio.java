package cn.local.wifipick;
import java.util.*;
import java.util.regex.Pattern;

/** All decisions about candidate eligibility and displayed frequency live here. */
final class Radio {
    static final class AP {
        final String name, mac;
        final int mhz, rssi;
        final boolean open;
        final long age;
        AP(String s, String m, int f, int r, boolean o, long a) {
            name = s; mac = m == null ? "" : m.toLowerCase(Locale.ROOT);
            mhz = f; rssi = r; open = o; age = a;
        }
    }
    static String band(int f) {
        if (is24(f)) return "2.4 GHz";
        if (f>=4900 && f<5925) return "5 GHz";
        if (f>=5925 && f<=7125) return "6 GHz";
        return "待确认";
    }
    static boolean is24(int f){return (f>=2412 && f<=2472 && (f-2412)%5==0) || f==2484;}
    static String name(String s){
        if(s==null || "<unknown ssid>".equals(s)) return "";
        if(s.length()>=2 && s.startsWith("\"") && s.endsWith("\"")) return s.substring(1,s.length()-1);
        return s;
    }
    static boolean safeName(String s){
        return s!=null && !s.trim().isEmpty() && !Pattern.compile("[\\p{Cc}\\p{Cf}]").matcher(s).find()
               && s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=32;
    }
    static boolean validMac(String m){
        return m!=null && m.matches("[0-9a-fA-F][02468aAcCeE](:[0-9a-fA-F]{2}){5}") &&
            !"02:00:00:00:00:00".equals(m) && !"00:00:00:00:00:00".equals(m);
    }
    static boolean openLegacy(String caps){
        if(caps==null) return false;
        String rest=caps.toUpperCase(Locale.ROOT).replace("[ESS]","").replace("[WPS]","").replace("[WPS-PBC]","");
        return caps.contains("[ESS]") && rest.isEmpty();
    }
    static List<AP> candidates(String ssid, Collection<AP> inputs){
        Map<String,AP> unique=new HashMap<>();
        if (safeName(ssid)) for(AP ap : inputs){
            if(!ssid.equals(ap.name) || !ap.open || !is24(ap.mhz) || !validMac(ap.mac)
                    || ap.age < 0 || ap.age > 120000) continue;
            AP prev=unique.get(ap.mac);
            if(prev==null || ap.age<prev.age || (ap.age==prev.age && ap.rssi>prev.rssi)) unique.put(ap.mac,ap);
        }
        List<AP> out=new ArrayList<>(unique.values());
        out.sort(Comparator.comparingInt((AP a)->-a.rssi).thenComparing(a->a.mac));
        return out;
    }
}
