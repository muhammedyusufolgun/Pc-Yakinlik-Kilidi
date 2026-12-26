package com.olgun.pcyakinlik;
public final class ProximityTrackerTest {
    static void check(boolean ok){if(!ok)throw new AssertionError("ProximityTracker check failed");}
    public static void main(String[] args){
        ProximityTracker t=new ProximityTracker();
        check(!t.hasSignal(0));
        check(!t.observe(-59,0));check(Math.abs(t.metres()-1.0)<0.01);
        check(t.bin()==2);check(!t.isFar());
        t.reset();check(!t.observe(-70,0));check(!t.observe(-70,400));check(t.observe(-70,900));
        check(t.isFar()&&t.bin()==3);check(!t.observe(-70,1800));
        for(int i=0;i<10;i++)t.observe(-50,2000+i*500);
        check(!t.isFar());check(!t.hasSignal(15000));t.expire(15000);check(!t.isFar());
        check(!t.observe(127,16000));check(!t.hasSignal(16000));
        System.out.println("ProximityTracker tests passed");
    }
}
