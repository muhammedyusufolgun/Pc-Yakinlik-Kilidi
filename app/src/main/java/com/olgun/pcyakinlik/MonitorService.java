package com.olgun.pcyakinlik;

import android.app.*;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.security.SecureRandom;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class MonitorService extends Service {
    static final UUID SERVICE=UUID.fromString("28371db4-6ea8-4cdd-a87e-82b39382bfb7");
    static final ParcelUuid AD_UUID=ParcelUuid.fromString("82261e77-c54c-4e71-b128-4e46fbfb3b90");
    static volatile boolean running=false,connected=false;
    static volatile String status="Koruma kapalı";
    private volatile boolean stop=false;
    private volatile BluetoothServerSocket server;
    private volatile BluetoothSocket peer;
    private volatile BluetoothLeAdvertiser advertiser;
    private volatile AdvertiseCallback callback;
    private Thread worker;
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(worker!=null)return START_NOT_STICKY;
        String allowed=i==null?null:i.getStringExtra("address");
        if(allowed==null || (Build.VERSION.SDK_INT>=31 && (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)!=android.content.pm.PackageManager.PERMISSION_GRANTED || checkSelfPermission(android.Manifest.permission.BLUETOOTH_ADVERTISE)!=android.content.pm.PackageManager.PERMISSION_GRANTED))){stopSelf();return START_NOT_STICKY;}
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("guard","PC Yakınlık Kilidi",NotificationManager.IMPORTANCE_LOW));
        PendingIntent pi=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"guard").setSmallIcon(R.drawable.ic_lock).setContentTitle("PC Yakınlık Kilidi").setContentText("Windows yardımcısı bağlantısı bekleniyor").setOngoing(true).setContentIntent(pi).build();
        startForeground(10,n);running=true;status="Bilgisayar bağlantısı bekleniyor";
        worker=new Thread(()->runGuard(allowed),"BluetoothGuard");worker.start();return START_NOT_STICKY;
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void runGuard(String allowed){
        try{
            BluetoothAdapter a=getSystemService(BluetoothManager.class).getAdapter();
            if(a==null||!a.isEnabled())throw new IOException("Bluetooth kapalı");
            advertiser=a.getBluetoothLeAdvertiser();if(advertiser==null)throw new IOException("BLE reklam desteği yok");
            server=a.listenUsingRfcommWithServiceRecord("PC Yakinlik Kilidi",SERVICE);
            while(!stop){
                BluetoothSocket s=server.accept();
                if(stop||!allowed.equalsIgnoreCase(s.getRemoteDevice().getAddress())){s.close();continue;}
                peer=s;
                try{
                    byte[] token=new byte[8];new SecureRandom().nextBytes(token);
                    startAd(token);
                    OutputStream out=s.getOutputStream();InputStream in=s.getInputStream();
                    out.write(token);out.flush();connected=true;status="Bilgisayar bağlı • kalibrasyon bekleniyor";
                    int b;
                    while(!stop&&(b=in.read())!=-1){
                        if(b==65)status="Koruma etkin • eşik yaklaşık 1 m";
                        else if(b==80)status="Bilgisayar bağlı • koruma beklemede";
                        else if(b==76)status="Uzaklık algılandı • kilit istendi";
                        out.write(b);out.flush();
                    }
                }catch(Exception ignored){} finally{stopAd();closePeer();connected=false;if(!stop)status="Bilgisayar bağlantısı bekleniyor";}
            }
        }catch(Exception e){if(!stop)status="Bluetooth hatası: korumayı yeniden başlatın";}
        finally{stopAd();closePeer();closeServer();connected=false;running=false;if(!stop)stopSelf();}
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void startAd(byte[] token)throws IOException,InterruptedException{
        CountDownLatch done=new CountDownLatch(1);int[] result={-1};
        callback=new AdvertiseCallback(){@Override public void onStartSuccess(AdvertiseSettings s){result[0]=0;done.countDown();}
            @Override public void onStartFailure(int code){result[0]=code;done.countDown();}};
        AdvertiseSettings cfg=new AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY).setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).setConnectable(false).setTimeout(0).build();
        AdvertiseData data=new AdvertiseData.Builder().setIncludeDeviceName(false).setIncludeTxPowerLevel(false).addServiceData(AD_UUID,token).build();
        advertiser.startAdvertising(cfg,data,callback);
        if(!done.await(8,TimeUnit.SECONDS)||result[0]!=0)throw new IOException("BLE yayın başlatılamadı");
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void stopAd(){AdvertiseCallback c=callback;callback=null;if(c!=null&&advertiser!=null)try{advertiser.stopAdvertising(c);}catch(Exception ignored){}}
    private void closePeer(){BluetoothSocket s=peer;peer=null;if(s!=null)try{s.close();}catch(IOException ignored){}}
    private void closeServer(){BluetoothServerSocket s=server;server=null;if(s!=null)try{s.close();}catch(IOException ignored){}}
    @Override public void onDestroy(){stop=true;closePeer();closeServer();stopAd();if(worker!=null)worker.interrupt();running=false;connected=false;status="Koruma kapalı";super.onDestroy();}
}
