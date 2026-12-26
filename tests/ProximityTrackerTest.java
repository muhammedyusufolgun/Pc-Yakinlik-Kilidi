package com.olgun.pcyakinlik;
public final class ProximityTrackerTest {
    static void check(boolean ok){if(!ok)throw new AssertionError("ProximityTracker check failed");}
    public static void main(String[] args){
        check(ProximityTracker.zone(0.5)==0 && ProximityTracker.zone(1)==0);
        check(ProximityTracker.zone(1.01)==1 && ProximityTracker.zone(1.5)==1);
        check(ProximityTracker.zone(1.51)==2 && ProximityTracker.zone(1.8)==2);
        check(ProximityTracker.zone(1.801)==3 && ProximityTracker.zone(2)==3 && ProximityTracker.zone(10)==3);
        ProximityTracker t=new ProximityTracker();
        check(!t.hasSignal(0)&&!t.checkSignalLoss(10000));
        check(!t.observe(-59,0)&&t.bin()==0);
        check(!t.observe(-62,100)&&t.bin()==1);
        check(!t.observe(-64,200)&&t.bin()==2);
        check(t.observe(-67,300)&&t.bin()==3&&t.isFar());
        check(!t.observe(-75,400)); // one alarm on departure
        check(!t.observe(-50,500));check(!t.observe(-50,600));check(!t.hasAlarm());
        check(t.observe(-75,700));check(!t.observe(-75,800));
        t.reset();check(!t.observe(-59,0));check(!t.checkSignalLoss(3000));
        check(t.checkSignalLoss(3001)&&t.isLost()&&!t.hasSignal(3001));
        check(!t.checkSignalLoss(5000));t.changeSource(20000);
        check(t.isLost()&&!t.hasSignal(6000)&&t.hasAlarm());
        check(!t.observe(-59,6000));check(!t.observe(-59,7000));check(!t.isLost()&&!t.hasAlarm());
        check(!t.checkSignalLoss(27000));check(t.checkSignalLoss(27001));
        t.reset();check(t.observe(-80,0));check(!t.markLinkLoss());
        t.reset();check(t.markLinkLoss()&&t.isLost());check(!t.markLinkLoss());
        t.reset();check(!t.observe(127,0));check(!t.hasSignal(0));
        System.out.println("ProximityTracker tests passed");
    }
}
