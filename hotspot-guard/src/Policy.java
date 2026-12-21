package cn.local.hotspotguard;
final class Policy {
    static boolean low(int f){return (f>=2412 && f<=2472 && (f-2412)%5==0)||f==2484;}
    static boolean high(int f){return f>=5000 && f<5925;}
    static String band(int f){return low(f)?"2.4 GHz":high(f)?"5 GHz":"未连接";}
    static String allowed(boolean permission, boolean hotspot, boolean wifi, boolean noMobile, boolean same, boolean open, int freq) {
        if(!permission)return "需要位置权限和系统定位";
        if(!hotspot)return "个人热点关闭或状态未知";
        if(!wifi)return "WLAN 已关闭";
        if(!noMobile)return "请关闭移动数据并退出飞行模式";
        if(!same)return "等待指定的 UCAS 网络";
        if(!open)return "安全类型不匹配，暂停操作";
        if(low(freq))return "已连到 2.4 GHz";
        if(!high(freq))return "等待无线连接稳定";
        return "";
    }
    static long delay(int errors){return errors==0?20000L:errors==1?35000L:errors==2?75000L:180000L;}
}
