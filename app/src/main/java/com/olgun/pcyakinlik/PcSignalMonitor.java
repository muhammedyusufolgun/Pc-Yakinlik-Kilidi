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
    public static final long CLASSIC_STALE=40000;
    private final Context context;
    private final BluetoothAdapter adapter;
    private final BluetoothDevice device;
    private final Listener listener;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean running,receiverRegistered,ownDiscovery,gattConnected,readPending;
    private int phase=-1,epoch,misses;
    private long started,lastSample=-1,lastRead=0,nextDiscovery=0,pauseDiscoveryUntil=0;
    private BluetoothLeScanner scanner;
    private ScanCallback scanCallback;
    private BluetoothGatt gatt;
    private final Runnable tick=this::tick;
    public PcSignalMonitor(Context context,BluetoothAdapter adapter,BluetoothDevice device,Listener listener){
        this.context=context;this.adapter=adapter;this.device=device;this.listener=listener;
    }
    public boolean isRunning(){return running;}
    private long now(){return SystemClock.elapsedRealtime();}
    public void start(){
        if(running)return;
        running=true;enter(BLE);handler.postDelayed(tick,1000);
    }
    private boolean matches(BluetoothDevice candidate){
        try{return candidate!=null&&device.getAddress().equalsIgnoreCase(candidate.getAddress())&&device.getBondState()==BluetoothDevice.BOND_BONDED;}
        catch(RuntimeException e){return false;}
    }
    private void emit(int rssi,int source){
        if(!running||phase!=source||rssi>=0||rssi<-110||!matches(device))return;
        lastSample=now();misses=0;
        listener.sample(rssi,source);
    }
    private void enter(int next){
        if(!running)return;
        clearTransport();phase=next;epoch++;started=now();lastSample=-1;lastRead=0;misses=0;
        listener.sourceChanged(phase);
        if(phase==BLE){
            listener.statusChanged("BLE yayını aranıyor…");
            try{
                scanner=adapter.getBluetoothLeScanner();
                if(scanner==null){enter(GATT_CLASSIC);return;}
                final int token=epoch;
                ScanCallback cb=new ScanCallback(){
                    @Override public void onScanResult(int type,ScanResult result){accept(this,token,result);}
                    @Override public void onBatchScanResults(List<ScanResult> results){for(ScanResult r:results)accept(this,token,r);}
                    @Override public void onScanFailed(int error){handler.post(()->{if(running&&epoch==token)enter(GATT_CLASSIC);});}
                };
                scanCallback=cb;
                scanner.startScan(Collections.singletonList(new ScanFilter.Builder().setDeviceAddress(device.getAddress()).build()),
                    new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),cb);
            }catch(RuntimeException ex){enter(GATT_CLASSIC);}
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
                            }else if(status!=BluetoothGatt.GATT_SUCCESS||state==BluetoothProfile.STATE_DISCONNECTED)enter(source+1);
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
                if(gatt==null)enter(phase+1);
            }catch(RuntimeException ex){enter(phase+1);}
        }else{
            listener.statusChanged("Klasik Bluetooth aranıyor… Windows bulunabilirliği gerekli olabilir.");
            try{
                IntentFilter filter=new IntentFilter(BluetoothDevice.ACTION_FOUND);
                filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
                // System Bluetooth sender only; nearby unrelated devices are ignored.
                if(Build.VERSION.SDK_INT>=33)context.registerReceiver(discoveryReceiver,filter,"android.permission.BLUETOOTH_PRIVILEGED",null,Context.RECEIVER_EXPORTED);
                else context.registerReceiver(discoveryReceiver,filter,"android.permission.BLUETOOTH_PRIVILEGED",null);
                receiverRegistered=true;nextDiscovery=now();
                beginDiscovery();
            }catch(RuntimeException e){
                listener.statusChanged("Klasik ölçüm açılamadı · tekrar deneniyor");
                nextDiscovery=now()+12000;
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
            if(!running||phase!=CLASSIC||!ownDiscovery)return;
            if(BluetoothDevice.ACTION_FOUND.equals(i.getAction())){
                BluetoothDevice found=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if(!matches(found))return;
                int rssi=i.getShortExtra(BluetoothDevice.EXTRA_RSSI,Short.MIN_VALUE);
                if(rssi>=0||rssi<-110)return;
                emit(rssi,CLASSIC);
                // Minimize discovery impact on the keyboard connection.
                finishDiscovery(true);
            }else if(BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(i.getAction())){
                ownDiscovery=false;nextDiscovery=now()+3500;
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
            if(adapter.isDiscovering()){nextDiscovery=now()+3000;return;}
            ownDiscovery=adapter.startDiscovery();
        }catch(RuntimeException ex){ownDiscovery=false;}
        nextDiscovery=now()+(ownDiscovery?25000:5000);
        if(!ownDiscovery)listener.statusChanged("Bluetooth taraması başlatılamadı · izinleri kontrol edin");
    }
    private void finishDiscovery(boolean cancel){
        boolean wasOwn=ownDiscovery;ownDiscovery=false;
        if(cancel&&wasOwn)try{adapter.cancelDiscovery();}catch(RuntimeException ignored){}
        nextDiscovery=now()+3500;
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
                if(time-(lastSample<0?started:lastSample)>9000)enter(GATT_CLASSIC);
            }else if(phase==GATT_CLASSIC||phase==GATT_LE){
                if(time-(lastSample<0?started:lastSample)>10000)enter(phase+1);
                else if(readPending&&time-lastRead>4000)enter(phase+1);
                else if(gattConnected&&!readPending&&time-lastRead>=950)readRssi();
            }else if(phase==CLASSIC){
                if(ownDiscovery&&time>=nextDiscovery){finishDiscovery(true);misses++;}
                if(!receiverRegistered||((lastSample<0||time-lastSample>CLASSIC_STALE)&&misses>=3)){enter(BLE);}
                else if(!ownDiscovery&&time>=nextDiscovery&&time>=pauseDiscoveryUntil)beginDiscovery();
            }
        }catch(RuntimeException e){stop();}
        if(running)handler.postDelayed(tick,1000);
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
