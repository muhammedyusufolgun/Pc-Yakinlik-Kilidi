package com.olgun.pcyakinlik;

/** Filtered, approximate BLE signal distance. Missing samples are not distance. */
public final class ProximityTracker {
    public static final double GREEN_MAX=2.0;
    public static final double YELLOW_MAX=2.5;
    public static final double RED_MIN=3.0;
    public static final long STALE_MS=8000L;
    private double filteredRssi;
    private long staleMs=STALE_MS;
    public void setStaleMs(long millis){staleMs=Math.max(STALE_MS,millis);}
    private long lastSeen=-1, redSince=-1, greenSince=-1;
    private int samples;
    private boolean red, armed, alarmed;

    public void reset(){lastSeen=-1;redSince=-1;greenSince=-1;samples=0;red=false;armed=false;alarmed=false;filteredRssi=0;}
    public boolean hasSignal(long now){return lastSeen>=0&&now-lastSeen<=staleMs;}
    public void expire(long now){if(lastSeen>=0&&!hasSignal(now))reset();}
    public double metres(){return Math.pow(10.0,(-59.0-filteredRssi)/20.0);}
    public static int zone(double metres){
        if(metres<=GREEN_MAX)return 0;
        if(metres<=YELLOW_MAX)return 1;
        if(metres<RED_MIN)return 2;
        return 3;
    }
    public int bin(){return zone(metres());}
    public boolean isFar(){return red;}
    public boolean observe(int rssi,long now){
        if(rssi>=0||rssi<-110)return false;
        expire(now);
        filteredRssi=samples==0?rssi:(filteredRssi*0.70+rssi*0.30);
        samples++;lastSeen=now;
        int zone=bin();
        if(zone==3){
            greenSince=-1;
            if(redSince<0)redSince=now;
            if(samples>=3&&now-redSince>=800){
                red=true;
                if(armed&&!alarmed){alarmed=true;return true;}
            }
        }else {
            redSince=-1;red=false;
            if(zone==0){
                if(greenSince<0)greenSince=now;
                if(samples>=3&&now-greenSince>=800){armed=true;alarmed=false;}
            }else greenSince=-1;
        }
        return false;
    }
}
