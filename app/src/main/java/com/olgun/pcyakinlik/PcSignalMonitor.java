package com.olgun.pcyakinlik;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.Collections;
import java.util.List;

/** Foreground-only measurements from the one bonded host. No synthetic or cached RSSI. */
@SuppressLint("MissingPermission")
public final class PcSignalMonitor {
    public interface Listener {
        void sourceChanged(int source);
        void sample(int rssi,int source);
        void statusChanged(String status);
    }
    public static final int BLE=0,GATT_CLASSIC=1,GATT_LE=2,CLASSIC=3;
    public static final long CLASSIC_STALE=30000;
    private final Context context;
    private final BluetoothAdapter adapter;
    private final BluetoothDevice device;
    private final Listener listener;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean running,receiverRegistered,ownDiscovery,observingDiscovery,gattConnected,readPending;
    private static final int COOLDOWN=4;
    private int phase=-1,epoch,misses,orderIndex;
    private final int[] order={BLE,GATT_CLASSIC,GATT_LE,CLASSIC};
    private String lastFailure="";
    private long started,lastSample=-1,lastRead=0,nextDiscovery=0,pauseDiscoveryUntil=0;
    private BluetoothLeScanner scanner;
    private ScanCallback scanCallback;
    private BluetoothGatt gatt;
    private static final long TICK_MS=200L, RSSI_INTERVAL_MS=350L;
    private final Runnable tick=this::tick;
    public PcSignalMonitor(Context context,BluetoothAdapter adapter,BluetoothDevice device,Listener listener){
        this.context=context;this.adapter=adapter;this.device=device;this.listener=listener;
    }
    public boolean isRunning(){return running;}
    private long now(){return SystemClock.elapsedRealtime();}
    public void start(int preferred){
        if(running)return;
        if(preferred>=BLE&&preferred<=CLASSIC){int index=1;order[0]=preferred;for(int s:new int[]{BLE,GATT_CLASSIC,GATT_LE,CLASSIC})if(s!=preferred)order[index++]=s;}
        orderIndex=0;running=true;enter(order[0]);handler.postDelayed(tick,TICK_MS);
    }
    private boolean matches(BluetoothDevice candidate){
        try{return candidate!=null&&device.getAddress().equalsIgnoreCase(candidate.getAddress())&&device.getBondState()==BluetoothDevice.BOND_BONDED;}
        catch(RuntimeException e){return false;}
    }
    private void emit(int rssi,int source){
        if(!running||phase!=source||rssi>=0||rssi<ProximityTracker.MIN_RSSI||!matches(device))return;
        lastSample=now();misses=0;
        listener.sample(rssi,source);
    }
    private void advance(String reason){
        lastFailure=reason;
        if(++orderIndex<order.length)enter(order[orderIndex]);else enter(COOLDOWN);
    }
    private void enter(int next){
        if(!running)return;
        clearTransport();phase=next;epoch++;started=now();lastSample=-1;lastRead=0;misses=0;
        listener.sourceChanged(phase);
        if(phase==COOLDOWN){
            listener.statusChanged("PC sinyali yok ("+lastFailure+") · 30 sn sonra yeniden denenecek.");
        }else if(phase==BLE){
            listener.statusChanged("BLE yayını aranıyor…");
            try{
                scanner=adapter.getBluetoothLeScanner();
                if(scanner==null){advance("BLE tarayıcı kullanılamıyor");return;}
                final int token=epoch;
                ScanCallback cb=new ScanCallback(){
                    @Override public void onScanResult(int type,ScanResult result){accept(this,token,result);}
                    @Override public void onBatchScanResults(List<ScanResult> results){for(ScanResult r:results)accept(this,token,r);}
                    @Override public void onScanFailed(int error){handler.post(()->{if(running&&epoch==token)advance("BLE tarama hatası "+error);});}
                };
                scanCallback=cb;
                scanner.startScan(Collections.singletonList(new ScanFilter.Builder().setDeviceAddress(device.getAddress()).build()),
                    new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).setReportDelay(0).build(),cb);
            }catch(RuntimeException ex){advance("BLE taraması başlatılamadı");}
        }else if(phase==GATT_CLASSIC||phase==GATT_LE){
            listener.statusChanged(phase==GATT_CLASSIC?"Bluetooth bağlantı sinyali deneniyor…":"BLE bağlantı sinyali deneniyor…");
            final int token=epoch;
            final int source=phase;
            try{
                gatt=device.connectGatt(context,false,new BluetoothGattCallback(){
                    @Override public void onConnectionStateChange(BluetoothGatt client,int status,int state){
                        handler.post(()->{
                            if(!running||epoch!=token||gatt!=client)return;
                            if(status==BluetoothGatt.GATT_SUCCESS&&state==BluetoothProfile.STATE_CONNECTED){
                                gattConnected=true;readPending=false;readRssi();
                            }else if(status!=BluetoothGatt.GATT_SUCCESS||state==BluetoothProfile.STATE_DISCONNECTED)advance("GATT bağlantısı yok ("+status+")");
                        });
                    }
                    @Override public void onReadRemoteRssi(BluetoothGatt client,int rssi,int status){
                        handler.post(()->{
                            if(!running||epoch!=token||gatt!=client||!readPending)return;
                            readPending=false;
                            if(status==BluetoothGatt.GATT_SUCCESS)emit(rssi,source);
                        });
                    }
                },phase==GATT_CLASSIC?BluetoothDevice.TRANSPORT_BREDR:BluetoothDevice.TRANSPORT_LE);
                if(gatt==null)advance("GATT bağlantısı kurulamadı");
            }catch(RuntimeException ex){advance("GATT desteklenmiyor");}
        }else{
            listener.statusChanged("Klasik Bluetooth aranıyor… Windows bulunabilirliği gerekli olabilir.");
            try{
                IntentFilter filter=new IntentFilter(BluetoothDevice.ACTION_FOUND);
                filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
                // These are protected Android Bluetooth broadcasts. Do not require an OEM-specific sender permission.
                if(Build.VERSION.SDK_INT>=33)context.registerReceiver(discoveryReceiver,filter,Context.RECEIVER_EXPORTED);
                else context.registerReceiver(discoveryReceiver,filter);
                receiverRegistered=true;nextDiscovery=now()+1800;
            }catch(RuntimeException e){
                advance("Klasik ölçüm alıcısı açılamadı");
            }
        }
    }
    private void accept(ScanCallback cb,int token,ScanResult result){
        handler.post(()->{
            if(running&&epoch==token&&scanCallback==cb&&result!=null&&matches(result.getDevice()))emit(result.getRssi(),BLE);
        });
    }
    private void readRssi(){
        if(gatt==null||!gattConnected||readPending)return;
        lastRead=now();
        try{readPending=gatt.readRemoteRssi();}catch(RuntimeException e){readPending=false;}
    }
    private final BroadcastReceiver discoveryReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(!running||phase!=CLASSIC||!observingDiscovery)return;
            if(BluetoothDevice.ACTION_FOUND.equals(i.getAction())){
                BluetoothDevice found=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if(!matches(found))return;
                int rssi=i.getShortExtra(BluetoothDevice.EXTRA_RSSI,Short.MIN_VALUE);
                if(rssi>=0||rssi<ProximityTracker.MIN_RSSI)return;
                emit(rssi,CLASSIC);
                // Minimize discovery impact on the keyboard connection.
                finishDiscovery(true);
            }else if(BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(i.getAction())){
                ownDiscovery=false;observingDiscovery=false;nextDiscovery=now()+1000;
                if(lastSample<0||now()-lastSample>CLASSIC_STALE){
                    misses++;
                    listener.statusChanged("PC sinyali yok · Windows Bluetooth bulunabilirliğini kontrol edin");
                }
            }
        }
    };
    private void beginDiscovery(){
        if(!running||phase!=CLASSIC||!receiverRegistered||now()<pauseDiscoveryUntil)return;
        try{
            if(adapter.isDiscovering()){
                // Accept protected results during a system-initiated inquiry too; never cancel someone else's scan.
                observingDiscovery=true;ownDiscovery=false;nextDiscovery=now()+25000;return;
            }
            ownDiscovery=adapter.startDiscovery();
            observingDiscovery=ownDiscovery;
            nextDiscovery=now()+(ownDiscovery?25000:6000);
            if(!ownDiscovery){
                misses++;
                listener.statusChanged("Android klasik taramayı reddetti · başka ölçüm deneniyor");
            }
        }catch(SecurityException ex){
            observingDiscovery=false;ownDiscovery=false;misses++;
            nextDiscovery=now()+6000;listener.statusChanged("Bluetooth taramasına sistem izin vermedi");
        }catch(RuntimeException ex){
            observingDiscovery=false;ownDiscovery=false;misses++;
            nextDiscovery=now()+6000;listener.statusChanged("Bluetooth radyosu taramaya hazır değil");
        }
    }
    private void finishDiscovery(boolean cancel){
        boolean wasOwn=ownDiscovery;ownDiscovery=false;observingDiscovery=false;
        if(cancel&&wasOwn)try{adapter.cancelDiscovery();}catch(RuntimeException ignored){}
        nextDiscovery=now()+1200;
    }
    /** Leave the radio available while Windows+L or a HID connection is being sent. */
    public void leaveRadioForKeyboard(){
        if(phase!=CLASSIC)return;
        pauseDiscoveryUntil=now()+5000;finishDiscovery(true);
    }
    private void tick(){
        if(!running)return;
        long time=now();
        try{
            if(!adapter.isEnabled()||!matches(device)){stop();return;}
            if(phase==BLE){
                if(time-(lastSample<0?started:lastSample)>12000)advance("PC BLE yayını yok");
            }else if(phase==GATT_CLASSIC||phase==GATT_LE){
                if(time-(lastSample<0?started:lastSample)>10000)advance("GATT RSSI alınamadı");
                else if(readPending&&time-lastRead>4000)advance("GATT RSSI zaman aşımı");
                else if(gattConnected&&!readPending&&time-lastRead>=RSSI_INTERVAL_MS)readRssi();
            }else if(phase==CLASSIC){
                if(observingDiscovery&&time>=nextDiscovery){finishDiscovery(true);misses++;}
                if(!receiverRegistered||((lastSample<0||time-lastSample>CLASSIC_STALE)&&misses>=2)){
                    advance("Klasik PC sinyali alınamadı");
                }else if(!observingDiscovery&&time>=nextDiscovery&&time>=pauseDiscoveryUntil)beginDiscovery();
            }else if(phase==COOLDOWN&&time-started>=30000){orderIndex=0;enter(order[0]);}
        }catch(RuntimeException e){stop();}
        if(running)handler.postDelayed(tick,TICK_MS);
    }
    private void clearTransport(){
        if(receiverRegistered){
            finishDiscovery(true);
            try{context.unregisterReceiver(discoveryReceiver);}catch(RuntimeException ignored){}
            receiverRegistered=false;
        }
        BluetoothLeScanner oldScanner=scanner;ScanCallback oldCallback=scanCallback;
        scanner=null;scanCallback=null;
        if(oldScanner!=null&&oldCallback!=null)try{oldScanner.stopScan(oldCallback);}catch(RuntimeException ignored){}
        BluetoothGatt oldGatt=gatt;gatt=null;gattConnected=false;readPending=false;
        if(oldGatt!=null){try{oldGatt.disconnect();}catch(RuntimeException ignored){}try{oldGatt.close();}catch(RuntimeException ignored){}}
    }
    public void stop(){
        running=false;epoch++;handler.removeCallbacksAndMessages(null);clearTransport();phase=-1;
    }
}
