package com.olgun.pcyakinlik;
public final class ProximityTrackerTest {
    static void check(boolean ok){if(!ok)throw new AssertionError("ProximityTracker check failed");}
    public static void main(String[] args){
        check(ProximityTracker.zone(1)==0&&ProximityTracker.zone(1.5)==1&&ProximityTracker.zone(1.8)==2&&ProximityTracker.zone(2)==3);
        ProximityTracker.Calibration c=new ProximityTracker.Calibration(-78,-86,2);
        check(c.valid());
        check(!new ProximityTracker.Calibration(-80,-82,2).valid());
        ProximityTracker t=new ProximityTracker();
        check(!t.observe(-100,0)&&!t.isReady(0));
        t.setCalibration(c);
        for(int i=0;i<5;i++) check(!t.observe(-77,i*500));
        check(t.isArmed()&&t.bin()==0);
        check(!t.observe(-108,2500)&&t.bin()==0); // single bogus 87 m sample
        check(!t.observe(-77,3000)&&t.bin()==0);
        int alarms=0;for(int i=0;i<10;i++)if(t.observe(-91,3500+i*500))alarms++;
        check(alarms==1&&t.lockRecommended());
        for(int i=0;i<8;i++)t.observe(-77,9000+i*500);
        check(t.isArmed()&&!t.hasAlarm()&&t.bin()==0);
        check(t.checkSignalLoss(17501)&&!t.lockRecommended());
        t.changeSource(30000);check(!t.isCalibrated()&&!t.isReady(18000));
        t.setCalibration(c);
        for(int i=0;i<5;i++)t.observe(-77,i*4000);
        check(!t.observe(-105,20000)&&t.bin()==0);
        alarms=0;for(int i=0;i<6;i++)if(t.observe(-91,24000+i*4000))alarms++;
        check(alarms==1);
        ProximityTracker.Collector col=new ProximityTracker.Collector(false);
        for(int i=0;i<10;i++)col.add(i==2?-105:-79,i*250);
        check(col.ready()&&col.median()==-79&&col.spread()==0);
        // Same signal at 1 and 2 metres must not block the near-only alternative.
        check(!new ProximityTracker.Calibration(-82,-82,1).valid());
        ProximityTracker.Calibration relative=ProximityTracker.Calibration.relative(-82,1);
        check(relative.valid()&&relative.relative);
        t.changeSource(ProximityTracker.STALE_MS);t.setCalibration(relative);
        for(int i=0;i<6;i++)check(!t.observe(-82,i*500));
        check(t.isRelative()&&t.isArmed()&&t.bin()==0);
        check(!t.observe(-116,3000));check(!t.observe(-82,3500)&&t.bin()==0);
        int fallbackAlarms=0;for(int i=0;i<12;i++)if(t.observe(-93,4000+i*500))fallbackAlarms++;
        check(fallbackAlarms==1&&t.lockRecommended()&&t.bin()==3);
        t.setCalibration(relative);
        for(int i=0;i<6;i++)t.observe(-82,i*500);
        check(t.checkSignalLoss(7501)&&!t.lockRecommended()); // sudden close-range drop is not distance
        check(!ProximityTracker.Calibration.relative(-124,6).valid());
        // Calibration itself arms the departure detector on classic BT.
        t.changeSource(30000);t.setCalibration(relative);t.armFromNearReference(0);
        check(t.isArmed()&&t.displayBin()==0);
        check(!t.observe(-93,2000));check(t.displayBin()!=3);
        check(t.observe(-93,4000)&&t.displayBin()==3&&t.lockRecommended());
        check(!t.observe(-93,6000));
        // A temporary close-range outage may warn but must not consume the next departure.
        t.changeSource(30000);t.setCalibration(relative);t.armFromNearReference(0);
        check(t.checkSignalLoss(30001)&&!t.lockRecommended()&&!t.hasAlarm());
        check(!t.observe(-93,32000));check(t.observe(-93,34000)&&t.displayBin()==3);
        // Stored reference: yellow near-ish readings also make the detector ready.
        t.changeSource(30000);t.setCalibration(relative);
        for(int i=0;i<5;i++)check(!t.observe(-86,i*2000));
        check(t.isArmed()&&t.bin()==1);
        check(!t.observe(-93,12000));check(t.observe(-93,14000));
        System.out.println("ProximityTracker tests passed");
    }
}
