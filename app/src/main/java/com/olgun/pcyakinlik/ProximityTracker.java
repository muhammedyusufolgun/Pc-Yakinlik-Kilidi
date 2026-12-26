package com.olgun.pcyakinlik;

/** Approximation only. No radio calibration or Windows lock confirmation. */
public final class ProximityTracker {
    public static final double TARGET_METRES=2.0;
    public static final long STALE_MS=8000L;
    private static final double RETURN_METRES=1.65;
    private double filteredRssi;
    private long lastSeen=-1, farSince=-1, nearSince=-1;
    private int samples;
    private boolean far, alarmed;

    public void reset(){lastSeen=-1;farSince=-1;nearSince=-1;samples=0;far=false;alarmed=false;filteredRssi=0;}
    public boolean hasSignal(long now){return lastSeen>=0&&now-lastSeen<=STALE_MS;}
    public void expire(long now){if(lastSeen>=0&&!hasSignal(now))reset();}
    public double metres(){return Math.pow(10.0,(-59.0-filteredRssi)/20.0);}
    public int bin(){return Math.min(3,Math.max(0,(int)(metres()/0.5)));}
    public boolean isFar(){return far;}
    public boolean observe(int rssi,long now){
        if(rssi>=0||rssi<-110)return false;
        expire(now);
        filteredRssi=samples==0?rssi:(filteredRssi*0.70+rssi*0.30);
        samples++;lastSeen=now;
        double distance=metres();
        if(distance>=TARGET_METRES){
            nearSince=-1;
            if(farSince<0)farSince=now;
            if(samples>=3&&now-farSince>=800){
                far=true;
                if(!alarmed){alarmed=true;return true;}
            }
        }else if(distance<=RETURN_METRES){
            farSince=-1;
            if(nearSince<0)nearSince=now;
            if(now-nearSince>=800){far=false;alarmed=false;}
        }else{farSince=-1;nearSince=-1;}
        return false;
    }
}
