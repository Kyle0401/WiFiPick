package cn.local.hotspotguard;
public class TestPolicy {
    static int n;
    static void check(boolean test){if(!test)throw new AssertionError("test "+n);n++;}
    public static void main(String[] a){
        check(Policy.low(2412));check(Policy.low(2437));check(Policy.low(2484));check(!Policy.low(5765));
        check(Policy.high(5765));check(!Policy.high(0));check(!Policy.high(5955));
        for(int i=0;i<=6;i++)check(Policy.allowed(i!=0,i!=1,i!=2,i!=3,i!=4,i!=5,5765).isEmpty()==(i==6));
        check(!Policy.allowed(true,true,true,true,true,true,2412).isEmpty());
        check(!Policy.allowed(true,true,true,true,true,true,0).isEmpty());
        check(Policy.delay(0)<Policy.delay(1)&&Policy.delay(2)<Policy.delay(8));
        System.out.println("Guard checks passed: "+n);
    }
}
