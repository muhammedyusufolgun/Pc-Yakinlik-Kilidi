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
    /** A successful near-point collection is real evidence; do not require the user to repeat it. */
    public void armFromNearReference(long now){
        if(!isCalibrated()||now<0)return;
        reset();armed=true;stableZone=0;filteredRssi=calibration.one;lastSeen=lastAccepted=now;nearCount=2;
    }
    public int bin(){return stableZone;}
    /** Orange means red is still being verified; red means the departure event was emitted. */
    public int displayBin(){return stableZone==3&&!(latched&&lockRecommended)?2:stableZone;}
    public double signalDrop(){return calibration==null?0:Math.max(0,calibration.one-filteredRssi);}
    public double requiredDrop(){return calibration==null?0:calibration.one-calibration.lockThreshold();}
    public boolean isFar(){return stableZone==3;}
    public boolean isLost(){return lost;}
    public boolean hasAlarm(){return latched;}
    public boolean isArmed(){return armed;}
    public boolean lockRecommended(){return lockRecommended;}
    private boolean alarm(boolean eligible){
        boolean wasLost=lost;lost=true;
        if(latched)return false;
        // Loss without a confirmed departure must not consume the next distance event.
        lockRecommended=eligible;
        if(eligible){latched=true;return true;}
        return !wasLost;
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
            window.clear();nearCount=farCount=0;farSince=-1;stableZone=-1;
            // Preserve a verified near reference over a short interruption on the same source.
            // New samples are still required; no command can be sent from the old data.
            if(!latched)lockRecommended=false;
        }
        lastSeen=lastAccepted=now;lost=false;
        int size=slow?3:5;
        window.add(rssi);while(window.size()>size)window.removeFirst();
        boolean rawWeak=rssi<=calibration.lockThreshold();
        if(rawWeak){if(farSince<0)farSince=now;farCount++;}
        else{farCount=0;farSince=-1;}
        // Median suppresses isolated deep fades. A calibrated, armed classic link needs
        // two *independent* weak inquiry samples, rather than two more after a red median.
        if(window.size()<(slow&&armed?2:3))return false;
        filteredRssi=median(window);stableZone=calibration.zone(filteredRssi);
        if(stableZone<=1){
            if(!rawWeak){
                lockRecommended=false;
                if(++nearCount>=2){armed=true;latched=false;}
            }else nearCount=0;
            return false;
        }
        nearCount=0;
        boolean verified=stableZone==3&&filteredRssi<=calibration.lockThreshold()&&rawWeak&&
            farCount>=(slow?2:3)&&farSince>=0&&now-farSince>=(slow?1500:900);
        if(armed&&!latched&&verified){latched=true;lockRecommended=true;return true;}
        if(!latched)lockRecommended=false;
        return false;
    }
}
