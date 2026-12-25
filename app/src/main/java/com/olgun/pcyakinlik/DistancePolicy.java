package com.olgun.pcyakinlik;

/** Native Windows Dynamic Lock uses relative signal rules, not a distance in metres. */
public final class DistancePolicy {
    public static final int DEFAULT_DELTA=-10;
    public static final int MIN_DELTA=-30, MAX_DELTA=-2;
    private DistancePolicy(){}
    public static int target(int metres){return metres==1||metres==3||metres==5?metres:1;}
    public static int clamp(int delta){return Math.max(MIN_DELTA,Math.min(MAX_DELTA,delta));}
    public static int earlier(int delta){return clamp(clamp(delta)+2);}
    public static int later(int delta){return clamp(clamp(delta)-2);}
    public static String xml(int delta){
        return "<rule schemaVersion=\"1.0\">\n"
            +"  <signal type=\"bluetooth\" scenario=\"Dynamic Lock\" classOfDevice=\"512\" rssiMin=\"-10\" rssiMaxDelta=\""+clamp(delta)+"\"/>\n"
            +"</rule>";
    }
}
