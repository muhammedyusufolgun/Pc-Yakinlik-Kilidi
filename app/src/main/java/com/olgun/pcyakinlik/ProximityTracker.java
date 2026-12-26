package com.olgun.pcyakinlik;

/** Fast approximate RSSI zones. A missing signal is a loss event, never a fictitious distance. */
public final class ProximityTracker {
    public static final double GREEN_MAX=1.0;
    public static final double YELLOW_MAX=1.5;
    public static final double ORANGE_MAX=1.8;
    public static final long STALE_MS=3000L;
    private long staleMs=STALE_MS;
    private double filteredRssi;
    private long lastSeen=-1;
    private int samples,nearSamples;
    private boolean latched,lost;

    public void reset(){lastSeen=-1;samples=0;nearSamples=0;latched=false;lost=false;filteredRssi=0;}
    public void setStaleMs(long millis){staleMs=Math.max(STALE_MS,millis);}
    /** A new radio method has its own calibration; retain the existing departure latch. */
    public void changeSource(long millis){setStaleMs(millis);lastSeen=-1;samples=0;nearSamples=0;filteredRssi=0;}
    public boolean hasMeasurement(){return lastSeen>=0;}
    public boolean hasSignal(long now){return lastSeen>=0&&now-lastSeen<=staleMs;}
    public double metres(){return Math.pow(10.0,(-59.0-filteredRssi)/20.0);}
    public static int zone(double metres){
        if(metres<=GREEN_MAX)return 0;
        if(metres<=YELLOW_MAX)return 1;
        if(metres<=ORANGE_MAX)return 2;
        return 3;
    }
    public int bin(){return zone(metres());}
    public boolean isFar(){return lastSeen>=0&&bin()==3;}
    public boolean isLost(){return lost;}
    public boolean hasAlarm(){return latched;}
    private boolean trigger(){if(latched)return false;latched=true;return true;}
    public boolean markLinkLoss(){nearSamples=0;lost=true;return trigger();}
    public boolean checkSignalLoss(long now){
        if(lastSeen<0||hasSignal(now)||lost)return false;
        nearSamples=0;lost=true;return trigger();
    }
    public boolean observe(int rssi,long now){
        if(rssi>=0||rssi<-110)return false;
        if(lastSeen>=0&&now-lastSeen>staleMs){samples=0;nearSamples=0;}
        // Activate each colour from the newest measurement without a multi-second hold.
        filteredRssi=samples==0?rssi:(filteredRssi*0.20+rssi*0.80);
        samples++;lastSeen=now;lost=false;
        int zone=bin();
        if(zone==3){
            nearSamples=0;
            return trigger();
        }
        // Hysteresis prevents an alarm storm from RSSI jitter at the red boundary.
        if(zone<=1){if(++nearSamples>=2)latched=false;}
        else nearSamples=0;
        return false;
    }
}
