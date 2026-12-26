package com.olgun.pcyakinlik;
public final class ProximityTrackerTest {
    static void check(boolean ok){if(!ok)throw new AssertionError("ProximityTracker check failed");}
    public static void main(String[] args){
        check(ProximityTracker.zone(0.5)==0 && ProximityTracker.zone(2)==0);
        check(ProximityTracker.zone(2.01)==1 && ProximityTracker.zone(2.5)==1);
        check(ProximityTracker.zone(2.51)==2 && ProximityTracker.zone(2.99)==2);
        check(ProximityTracker.zone(3)==3);
        ProximityTracker t=new ProximityTracker();
        check(!t.hasSignal(0));check(!t.observe(-70,0));check(!t.observe(-70,400));check(!t.observe(-70,900));
        check(t.isFar()); // initial red is not a verified departure
        t.reset();check(!t.observe(-59,0));check(!t.observe(-59,400));check(!t.observe(-59,900));
        check(t.bin()==0);
        int alarms=0;for(int i=0;i<12;i++)if(t.observe(-78,1200+i*500))alarms++;
        check(alarms==1&&t.isFar());
        for(int i=0;i<14;i++)t.observe(-50,7400+i*500);
        check(t.bin()==0&&!t.isFar());
        for(int i=0;i<14;i++)if(t.observe(-78,14600+i*500))alarms++;
        check(alarms==2);check(!t.hasSignal(30000));t.expire(30000);check(!t.isFar());
        check(!t.observe(127,31000));check(!t.hasSignal(31000));
        t.reset();t.setStaleMs(40000);
        check(!t.observe(-59,0));check(!t.observe(-59,12000));check(!t.observe(-59,24000));
        check(t.hasSignal(44000));int slowAlarms=0;
        for(int i=0;i<10;i++)if(t.observe(-80,36000+i*12000))slowAlarms++;
        check(slowAlarms==1&&t.isFar());t.expire(200000);check(!t.hasSignal(200000)&&!t.isFar());
        System.out.println("ProximityTracker tests passed");
    }
}
