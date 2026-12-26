package com.olgun.pcyakinlik;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;

/** Per-host, per-radio calibration and conservative departure confirmation. */
public final class ProximityTracker {
    public static final long STALE_MS=5000L;
    public static final int MIN_RSSI=-126;
    public static final double GREEN_MAX=1.0,YELLOW_MAX=1.5,ORANGE_MAX=1.8;
    public static final class Calibration {
        public final double one,two,noise;
        public final boolean relative;
        public Calibration(double one,double two,double noise){this(one,two,noise,false);}
        private Calibration(double one,double two,double noise,boolean relative){
            this.one=one;this.two=two;this.noise=noise;this.relative=relative;
        }
        /** Near-only mode has a signal threshold, deliberately NOT an estimated distance. */
        public static Calibration relative(double near,double noise){
            double drop=Math.max(8.0,2.0*noise+4.0);
            return new Calibration(near,near-drop,noise,true);
        }
        public boolean valid(){
            if(!Double.isFinite(one)||!Double.isFinite(two)||!Double.isFinite(noise))return false;
            if(relative)return one<0&&one>=MIN_RSSI&&noise>=0&&noise<=10&&two>=MIN_RSSI&&one-two>=8;
            return one<0&&two>=MIN_RSSI&&noise>=0&&noise<=6&&one-two>=Math.max(4.0,noise+2.0)&&one-two<=25;
        }
        double threshold(double metres){return one-(one-two)*(Math.log(metres)/Math.log(2.0));}
        int zone(double rssi){
            if(relative){
                double drop=one-rssi,limit=one-two;
                if(drop<limit*.30)return 0;
                if(drop<limit*.60)return 1;
                if(drop<limit)return 2;
                return 3;
            }
            // A 1 dB dead band avoids flicker at the calibration points.
            if(rssi>=threshold(1.0)-1.0)return 0;
            if(rssi>=threshold(1.5))return 1;
            if(rssi>=threshold(1.8))return 2;
            return 3;
        }
        double lockThreshold(){return relative?two:two-Math.max(1.0,noise*.5);}
    }
    public static final class Collector {
        private final boolean slow;
        private final ArrayList<Integer> values=new ArrayList<>();
        private long first=-1,last=-1;
        public Collector(boolean slow){this.slow=slow;}
        public int target(){return slow?4:9;}
        public int count(){return values.size();}
        public boolean add(int rssi,long now){
            if(rssi>=0||rssi<MIN_RSSI||(last>=0&&now-last<(slow?1000:220)))return false;
            if(first<0)first=now;
            last=now;
            if(values.size()<25)values.add(rssi);
            return true;
        }
        public boolean ready(){return values.size()>=target()&&last-first>=(slow?5000:1800);}
        public double median(){return ProximityTracker.median(values);}
        public double spread(){
            if(values.size()<2)return Double.POSITIVE_INFINITY;
            ArrayList<Integer> sorted=new ArrayList<>(values);Collections.sort(sorted);
            return sorted.get(3*(sorted.size()-1)/4)-sorted.get((sorted.size()-1)/4);
        }
    }
    private final ArrayDeque<Integer> window=new ArrayDeque<>();
    private Calibration calibration;
    private long staleMs=STALE_MS,lastSeen=-1,lastAccepted=-1,farSince=-1;
    private int nearCount,farCount,stableZone=-1;
    private boolean slow,armed,latched,lost,lockRecommended;
    private double filteredRssi;
    public static double median(java.util.Collection<Integer> values){
        if(values.isEmpty())return Double.NaN;
        ArrayList<Integer> sorted=new ArrayList<>(values);Collections.sort(sorted);
        int n=sorted.size();return n%2==0?(sorted.get(n/2-1)+sorted.get(n/2))/2.0:sorted.get(n/2);
    }
    public void reset(){window.clear();lastSeen=-1;lastAccepted=-1;farSince=-1;nearCount=farCount=0;stableZone=-1;armed=latched=lost=lockRecommended=false;filteredRssi=0;}
    public void changeSource(long millis){reset();calibration=null;staleMs=Math.max(STALE_MS,millis);slow=staleMs>STALE_MS;}
    public void setCalibration(Calibration c){reset();calibration=c!=null&&c.valid()?c:null;}
    public boolean isCalibrated(){return calibration!=null;}
    public boolean isRelative(){return calibration!=null&&calibration.relative;}
    public boolean hasMeasurement(){return lastSeen>=0;}
    public boolean hasSignal(long now){return lastSeen>=0&&now-lastSeen<=staleMs;}
    public boolean isReady(long now){return isCalibrated()&&hasSignal(now)&&stableZone>=0;}
    public int bin(){return stableZone;}
    public boolean isFar(){return stableZone==3;}
    public boolean isLost(){return lost;}
    public boolean hasAlarm(){return latched;}
    public boolean isArmed(){return armed;}
    public boolean lockRecommended(){return lockRecommended;}
    private boolean alarm(boolean eligible){
        lost=true;lockRecommended=eligible;
        if(latched)return false;
        latched=true;return true;
    }
    public boolean markLinkLoss(){
        // Still warn on an actual link loss, but a sudden loss while near is not evidence of distance.
        return alarm(isCalibrated()&&armed&&(isRelative()?stableZone==3&&farCount>=2:stableZone>=2));
    }
    public boolean checkSignalLoss(long now){
        if(!isCalibrated()||lastSeen<0||hasSignal(now)||lost||stableZone<0)return false;
        return alarm(armed&&(isRelative()?stableZone==3&&farCount>=2:stableZone>=2));
    }
    public static int zone(double metres){
        if(metres<=GREEN_MAX)return 0;if(metres<=YELLOW_MAX)return 1;if(metres<=ORANGE_MAX)return 2;return 3;
    }
    public boolean observe(int rssi,long now){
        if(rssi>=0||rssi<MIN_RSSI||!isCalibrated())return false;
        if(lastAccepted>=0&&now-lastAccepted<(slow?1000:180))return false;
        if(lastSeen>=0&&now-lastSeen>staleMs){
            window.clear();nearCount=farCount=0;farSince=-1;stableZone=-1;armed=false;lockRecommended=false;
        }
        lastSeen=lastAccepted=now;lost=false;
        int size=slow?3:5;
        window.add(rssi);while(window.size()>size)window.removeFirst();
        // A source must actually deliver several independent samples before any colour or lock.
        if(window.size()<3)return false;
        filteredRssi=median(window);stableZone=calibration.zone(filteredRssi);
        if(stableZone<=1){
            farSince=-1;farCount=0;lockRecommended=false;
            if(!isRelative()||stableZone==0){if(++nearCount>=2){armed=true;latched=false;}}
            else nearCount=0;
            return false;
        }
        nearCount=0;
        boolean weak=filteredRssi<=calibration.lockThreshold()&&rssi<=calibration.lockThreshold();
        if(!weak){farCount=0;farSince=-1;lockRecommended=false;return false;}
        if(farSince<0)farSince=now;
        farCount++;
        // 3 confirmed fast samples / 2 distinct classic inquiries; never act on one bad sample.
        if(armed&&!latched&&farCount>=(slow?2:3)&&now-farSince>=(slow?1500:900)){
            latched=true;lockRecommended=true;return true;
        }
        return false;
    }
}
