package com.olgun.pcyakinlik;
public final class HidReportsTest {
    public static void main(String[] args){
        byte[] p=HidReports.lockPress(), r=HidReports.release();
        if(p.length!=8||p[0]!=8||p[1]!=0||p[2]!=15||r.length!=8)throw new AssertionError("wrong keyboard report");
        for(int i=3;i<p.length;i++)if(p[i]!=0)throw new AssertionError("extra key");
        for(byte b:r)if(b!=0)throw new AssertionError("missing key release");
        byte[] d=HidReports.descriptor();
        if(d.length!=63||d[0]!=5||d[d.length-1]!=(byte)0xc0)throw new AssertionError("invalid keyboard descriptor");
        System.out.println("HidReports tests passed");
    }
}
