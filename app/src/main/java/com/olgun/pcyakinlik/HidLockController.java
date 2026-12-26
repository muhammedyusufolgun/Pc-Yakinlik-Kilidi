package com.olgun.pcyakinlik;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.os.Handler;
import android.os.Looper;

/** Foreground-only HID connection. Sends only the lock shortcut after an explicit click or an authorized red-zone event. */
@TargetApi(28)
@SuppressLint("MissingPermission")
public final class HidLockController {
    public interface Listener {
        void busy(boolean busy);
        void message(String message);
        void failure(String message);
        void pairingReady();
        void pairingEnded();
        void hostCandidate(BluetoothDevice device);
        void linkStateChanged(BluetoothDevice device,int state);
        void automaticResult(boolean sent);
    }
    private final Activity activity;
    private final Listener listener;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final BluetoothAdapter adapter;
    private BluetoothHidDevice proxy;
    private BluetoothDevice target, pressedDevice;
    private boolean opening, registering, registered, pairing, pending, connecting, closed, monitoring, automatic;
    private int epoch;
    private final Runnable timeout=this::onTimeout;
    private void onTimeout(){
        if(pending||pairing||monitoring){
            boolean wantsLock=pending;
            pending=false;connecting=false;
            if(wantsLock){listener.busy(false);listener.failure("Klavye bağlantısı zaman aşımına uğradı.");}
            else if(pairing){pairing=false;listener.message("Klavye eşleştirmesi sona erdi.");close();listener.pairingEnded();}
            else if(monitoring&&!isConnected(target)){monitoring=false;listener.message("Klavye bağlantısı hazır değil.");}
        }
    }
    private final Runnable releaseTask=()->finishRelease();

    public HidLockController(Activity activity,Listener listener){
        this.activity=activity;this.listener=listener;
        BluetoothManager manager=activity.getSystemService(BluetoothManager.class);
        adapter=manager==null?null:manager.getAdapter();
    }

    public boolean isClosed(){return closed;}
    public void lock(BluetoothDevice device){
        if(closed||pending||pressedDevice!=null)return;
        if(!available()||!bonded(device)){listener.failure("Seçilen bilgisayar Bluetooth ile eşleşmiş değil.");return;}
        target=device;pairing=false;pending=true;connecting=false;automatic=false;
        handler.removeCallbacks(timeout);handler.postDelayed(timeout,15000);
        listener.busy(true);listener.message("Windows klavye bağlantısı hazırlanıyor…");
        ensureReady();
    }
    public void preparePairing(){
        if(closed)return;
        cancelPending();
        if(!available()){listener.failure("Bluetooth açık değil veya HID profili desteklenmiyor.");return;}
        target=null;pairing=true;monitoring=false;connecting=false;automatic=false;
        handler.removeCallbacks(timeout);handler.postDelayed(timeout,150000);
        listener.message("Bluetooth klavye profili hazırlanıyor…");
        ensureReady();
    }
    /** Initialize the already authorized host without sending any keystrokes. */
    public void monitor(BluetoothDevice device){
        if(closed||pending||pairing||pressedDevice!=null||!available()||!bonded(device))return;
        target=device;monitoring=true;connecting=false;automatic=false;
        handler.removeCallbacks(timeout);handler.postDelayed(timeout,15000);
        ensureReady();
    }
    public boolean isConnected(BluetoothDevice device){
        try{return !closed&&registered&&proxy!=null&&same(target,device)&&bonded(device)
            &&proxy.getConnectionState(device)==BluetoothProfile.STATE_CONNECTED;}
        catch(RuntimeException e){return false;}
    }
    public void adoptHost(BluetoothDevice device){
        if(closed||!pairing||!bonded(device))return;
        pairing=false;target=device;monitoring=true;connecting=false;automatic=false;
        handler.removeCallbacks(timeout);handler.postDelayed(timeout,15000);
        ensureReady();
    }
    public void rejectHost(BluetoothDevice device){
        if(proxy!=null&&device!=null)try{proxy.disconnect(device);}catch(RuntimeException ignored){}
    }
    /** Auto requests are never queued or reconnected after a distance event. */
    public boolean lockIfConnected(BluetoothDevice device){
        if(closed||pairing||pending||pressedDevice!=null||!isConnected(device))return false;
        target=device;pending=true;automatic=true;connecting=false;
        listener.busy(true);sendLock();
        if(pressedDevice==null&&pending){pending=false;automatic=false;connecting=false;listener.busy(false);}
        return pressedDevice!=null;
    }
    private void offerHost(BluetoothDevice device,int attempt){
        if(closed||!pairing||proxy==null||device==null)return;
        try{
            if(proxy.getConnectionState(device)!=BluetoothProfile.STATE_CONNECTED)return;
            if(bonded(device)){listener.hostCandidate(device);return;}
            if(attempt<5)handler.postDelayed(()->offerHost(device,attempt+1),500);
        }catch(RuntimeException ignored){}
    }
    private boolean available(){
        try{return adapter!=null&&adapter.isEnabled();}catch(RuntimeException e){return false;}
    }
    private boolean bonded(BluetoothDevice d){
        try{return d!=null&&d.getBondState()==BluetoothDevice.BOND_BONDED;}catch(RuntimeException e){return false;}
    }
    private boolean same(BluetoothDevice a,BluetoothDevice b){
        try{return a!=null&&b!=null&&a.getAddress().equalsIgnoreCase(b.getAddress());}catch(RuntimeException e){return false;}
    }

    private void ensureReady(){
        if(closed||(!pending&&!pairing&&!monitoring))return;
        if(proxy!=null){if(registered)ready();else if(!registering)register();return;}
        if(opening)return;
        opening=true;final int generation=epoch;
        try{
            boolean ok=adapter.getProfileProxy(activity,new BluetoothProfile.ServiceListener(){
                @Override public void onServiceConnected(int profile,BluetoothProfile service){
                    handler.post(()->{
                        if(profile!=BluetoothProfile.HID_DEVICE)return;
                        if(closed||generation!=epoch){try{adapter.closeProfileProxy(profile,service);}catch(RuntimeException ignored){}return;}
                        opening=false;
                        if(!(service instanceof BluetoothHidDevice)){fail("Telefon Bluetooth HID Device profilini sunmuyor.");return;}
                        proxy=(BluetoothHidDevice)service;
                        if(pending||pairing||monitoring)register();
                    });
                }
                @Override public void onServiceDisconnected(int profile){
                    handler.post(()->{
                        if(closed||generation!=epoch||profile!=BluetoothProfile.HID_DEVICE)return;
                        proxy=null;registered=registering=opening=connecting=false;
                        if(target!=null)listener.linkStateChanged(target,BluetoothProfile.STATE_DISCONNECTED);
                        if(pending||pressedDevice!=null)fail("Bluetooth klavye bağlantısı kesildi.");
                        else if(pairing||monitoring){if(pairing)listener.pairingEnded();pairing=false;monitoring=false;listener.message("Klavye profili bağlantısı kesildi.");}
                    });
                }
            },BluetoothProfile.HID_DEVICE);
            if(!ok){opening=false;fail("Telefonun Bluetooth HID Device profili başlatılamadı.");}
        }catch(RuntimeException e){opening=false;fail("Bluetooth HID profili kullanılamıyor.");}
    }
    private void register(){
        if(proxy==null||registering||registered||closed)return;
        registering=true;final int generation=epoch;final BluetoothHidDevice instance=proxy;
        try{
            BluetoothHidDeviceAppSdpSettings sdp=new BluetoothHidDeviceAppSdpSettings(
                "PC Yakinlik Kilidi","Windows kilitleme tusu","Muhammed Yusuf OLGUN",
                BluetoothHidDevice.SUBCLASS1_KEYBOARD,HidReports.descriptor());
            boolean ok=instance.registerApp(sdp,null,null,activity.getMainExecutor(),new BluetoothHidDevice.Callback(){
                private boolean current(){return !closed&&generation==epoch&&proxy==instance;}
                @Override public void onAppStatusChanged(BluetoothDevice pluggedDevice,boolean success){
                    if(!current())return;
                    registering=false;registered=success;connecting=false;
                    if(success){if(pending||pairing||monitoring)ready();}
                    else if(pending||pairing||monitoring)fail("Bluetooth klavye kaydı işletim sistemi tarafından kapatıldı.");
                }
                @Override public void onConnectionStateChanged(BluetoothDevice device,int state){
                    if(!current())return;
                    if(!pairing&&same(device,target))listener.linkStateChanged(device,state);
                    if(state==BluetoothProfile.STATE_CONNECTED){
                        if(pairing){offerHost(device,0);return;}
                        if(!same(device,target)){try{instance.disconnect(device);}catch(RuntimeException ignored){}return;}
                        connecting=false;
                        if(pending)sendLock();else if(monitoring)handler.removeCallbacks(timeout);
                    }else if(state==BluetoothProfile.STATE_DISCONNECTED&&same(device,target)){
                        connecting=false;if(pending)fail("Seçilen bilgisayarla klavye bağlantısı kesildi.");
                    }
                }
                @Override public void onGetReport(BluetoothDevice device,byte type,byte id,int bufferSize){
                    if(!current()||!bonded(device)||(!pairing&&!same(device,target)))return;
                    try{
                        if(id!=0)instance.reportError(device,BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ);
                        else if(type==BluetoothHidDevice.REPORT_TYPE_INPUT)
                            instance.replyReport(device,type,id,same(device,pressedDevice)?HidReports.lockPress():HidReports.release());
                        else if(type==BluetoothHidDevice.REPORT_TYPE_OUTPUT)instance.replyReport(device,type,id,new byte[]{0});
                        else instance.reportError(device,BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ);
                    }catch(RuntimeException ignored){}
                }
                @Override public void onSetReport(BluetoothDevice device,byte type,byte id,byte[] data){
                    if(!current()||!bonded(device)||(!pairing&&!same(device,target)))return;
                    try{instance.reportError(device,type==BluetoothHidDevice.REPORT_TYPE_OUTPUT&&id==0?
                        BluetoothHidDevice.ERROR_RSP_SUCCESS:BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ);}
                    catch(RuntimeException ignored){}
                }
                @Override public void onVirtualCableUnplug(BluetoothDevice device){
                    if(current()&&same(device,target)&&pending)fail("Windows klavye eşleştirmesini kaldırdı.");
                }
            });
            if(!ok){registering=false;fail("Bluetooth klavye kaydı reddedildi. Telefonunuz HID Device özelliğini desteklemeyebilir.");}
        }catch(RuntimeException e){registering=false;fail("Bluetooth klavye kaydı yapılamadı.");}
    }
    private void ready(){
        if(closed||proxy==null||!registered)return;
        if(pairing){
            try{for(BluetoothDevice d:proxy.getConnectedDevices()){offerHost(d,0);if(!pairing)return;}}
            catch(RuntimeException ignored){}
            if(pairing)listener.pairingReady();return;
        }
        if(!pending&&!monitoring)return;
        if(!bonded(target)){fail("Seçilen bilgisayar artık eşleşmiş değil.");return;}
        try{
            int state=proxy.getConnectionState(target);
            if(state==BluetoothProfile.STATE_CONNECTED){if(pending)sendLock();else handler.removeCallbacks(timeout);return;}
            if(state==BluetoothProfile.STATE_CONNECTING||connecting)return;
            connecting=true;
            if(!proxy.connect(target)){connecting=false;fail("Bilgisayar Bluetooth klavye bağlantısını kabul etmedi.");}
        }catch(RuntimeException e){connecting=false;fail("Bilgisayarın Bluetooth klavye bağlantısı açılamadı.");}
    }
    private void sendLock(){
        if(closed||!pending||pairing||pressedDevice!=null||!registered||proxy==null||!bonded(target))return;
        try{
            if(proxy.getConnectionState(target)!=BluetoothProfile.STATE_CONNECTED)return;
            // Clear the single user-authorized request before sending. No auto-repeat or retry of key-down.
            pending=false;connecting=false;handler.removeCallbacks(timeout);
            BluetoothDevice chosen=target;
            if(!proxy.sendReport(chosen,0,HidReports.lockPress())){
                try{proxy.sendReport(chosen,0,HidReports.release());}catch(RuntimeException ignored){}
                fail("Windows + L tuş raporu gönderilemedi.");return;
            }
            pressedDevice=chosen;
            handler.postDelayed(releaseTask,120);
        }catch(RuntimeException e){fail("Windows + L tuş raporu gönderilemedi.");}
    }
    private void finishRelease(){
        BluetoothDevice d=pressedDevice;
        if(d==null)return;
        boolean released=false;
        try{
            if(proxy!=null){
                released=proxy.sendReport(d,0,HidReports.release());
                if(!released)released=proxy.sendReport(d,0,HidReports.release());
                if(!released)proxy.disconnect(d);
            }
        }catch(RuntimeException ignored){}
        pressedDevice=null;listener.busy(false);
        if(automatic)listener.automaticResult(released);
        if(released)listener.message(automatic?"Otomatik Windows + L gönderildi.":"Windows + L gönderildi.");
        else if(automatic)listener.message("Otomatik kilit bırakma raporu doğrulanamadı.");
        else listener.failure("Tuş bırakma raporu doğrulanamadı.");
        automatic=false;
    }
    private void fail(String message){
        boolean autoRequest=automatic;
        boolean quiet=automatic||(!pending&&monitoring&&!pairing&&pressedDevice==null);
        pending=false;pairing=false;monitoring=false;connecting=false;automatic=false;handler.removeCallbacks(timeout);
        handler.removeCallbacks(releaseTask);
        releaseQuietly();listener.busy(false);if(autoRequest)listener.automaticResult(false);if(quiet)listener.message(message);else listener.failure(message);
    }
    private void releaseQuietly(){
        BluetoothDevice d=pressedDevice;pressedDevice=null;
        if(d!=null&&proxy!=null)try{if(!proxy.sendReport(d,0,HidReports.release()))proxy.disconnect(d);}catch(RuntimeException ignored){try{proxy.disconnect(d);}catch(RuntimeException ignoredAgain){}}
    }
    public void cancelPending(){
        pending=false;connecting=false;handler.removeCallbacks(releaseTask);releaseQuietly();
        if(!pairing)handler.removeCallbacks(timeout);listener.busy(false);
    }
    public void close(){
        if(closed)return;
        closed=true;epoch++;pending=false;pairing=false;monitoring=false;automatic=false;
        handler.removeCallbacksAndMessages(null);releaseQuietly();
        BluetoothHidDevice old=proxy;proxy=null;
        if(old!=null){
            try{old.unregisterApp();}catch(RuntimeException ignored){}
            try{adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE,old);}catch(RuntimeException ignored){}
        }
        listener.busy(false);
    }
}
