package com.olgun.pcyakinlik;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
 import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.SystemClock;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.util.TypedValue;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private static final int BLUE=0xff0284c7, INK=0xff172334, GRAY=0xff667085,
        BG=0xfff8fafc, GREEN=0xff15803d, LINE=0xffdce4ed;
    private TextView status, selected;
    private Button pairButton,lockButton;
    private HidLockController hidLock;
    private boolean hidDiscoveryPending=false, resumeHidPairing=false;
    private boolean hidWasConnected=false, hidLost=false, disconnectReceiverRegistered=false, alarmLockSent=false;
    private String alertStatus="";
    private boolean pairingRequested=false, enablePending=false;
    private long nextHidAttempt=0;
    private BluetoothDevice pendingHost;
    private AlertDialog hostDialog;
    private String authorizedAddress="";
    private long discoverableUntil=0;
    private TextView proximityStatus,gaugeStart,gaugeEnd;
    private LinearLayout gaugeFrame;
    private final View[] bars=new View[4];
    private final int[] renderedBars=new int[4];
    private static final int[] BAR_COLORS={0xffa7e6a3,0xfff9dd4c,0xfffb923c,0xffef4444};
    private final ProximityTracker tracker=new ProximityTracker();
    private final Handler proximityHandler=new Handler(Looper.getMainLooper());
    private PcSignalMonitor signalMonitor;
    private boolean foreground=false;
    private long nextScanAttempt=0, alarmEnd=0, lastManualScan=0;
    private long autoUntil=0,nextAutoTry=0;
    private boolean autoReconnectTried=false;
    private String measurementStatus="Ölçüm bekleniyor";
    private int measurementSource=-1;
    private long lastRawAt=-1,calDeadline=0;
    private boolean calibrating=false,calTwoPoint=false;
    private int calSource=-1,calPhase=0;
    private double calNear,calNoise;
    private ProximityTracker.Collector calCollector;
    private AlertDialog calDialog;
    private ToneGenerator tone;
    private final Runnable proximityTick=new Runnable(){
        public void run(){
            if(!foreground)return;
            long now=SystemClock.elapsedRealtime();
            if(calibrating&&calCollector!=null&&now>=calDeadline){
                if(calTwoPoint&&calPhase==2&&calSource==measurementSource)
                    saveCalibration(ProximityTracker.Calibration.relative(calNear,calNoise),calSource,"2 m ölçümü alınamadı; yakın referans kaydedildi.");
                else finishCalibration(false,"Yeterli kararlı yakın sinyal alınamadı. Tekrar deneyin.");
            }
            if(!calibrating&&scanPermitted()&&locationEnabled()&&tracker.checkSignalLoss(now)){
                triggerAlert("Bluetooth ölçüm sinyali kesildi");
            }
            if(autoUntil>0&&now>=nextAutoTry)tryAlertLock(now);
            refreshGauge();
            proximityHandler.postDelayed(this,100);
        }
    };
    private final Runnable alarmBeat=new Runnable(){
        public void run(){
            if(!foreground||tone==null||SystemClock.elapsedRealtime()>=alarmEnd){stopAlarm();return;}
            try{tone.startTone(ToneGenerator.TONE_PROP_BEEP,145);}catch(RuntimeException ignored){return;}
            proximityHandler.postDelayed(this,330);
        }
    };
    private final Runnable alarmStop=()->stopAlarm();
    private String address="", name="";
    private final Handler refresh=new Handler(Looper.getMainLooper());
    private final Runnable update=new Runnable(){
        public void run(){render();refresh.postDelayed(this,1200);}
    };

    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color,int radius,int line){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);g.setCornerRadius(dp(radius));
        if(line!=0)g.setStroke(dp(1),line);
        return g;
    }
    private TextView label(String value,int sp,int color,boolean bold){
        TextView t=new TextView(this);
        t.setText(value);t.setTextSize(sp);t.setTextColor(color);t.setGravity(Gravity.CENTER);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private void add(LinearLayout l,View v,int h,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,h<0?h:dp(h));
        p.topMargin=dp(margin);l.addView(v,p);
    }
    private Button button(String s,int color,int fg){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(fg);
        b.setTextSize(15);b.setMinHeight(dp(49));b.setBackground(bg(color,12,0));return b;
    }
    private LinearLayout panel(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16),dp(15),dp(16),dp(15));l.setBackground(bg(Color.WHITE,14,LINE));return l;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        address=getPreferences(0).getString("address","");
        name=getPreferences(0).getString("name","");
        authorizedAddress=getPreferences(0).getString("hid_authorized_address","");

        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(18),dp(10),dp(18),dp(8));root.setBackgroundColor(BG);
        TextView heading=label("PC Yakınlık Kilidi",22,Color.WHITE,true);heading.setBackground(bg(BLUE,16,0));
        heading.setMinHeight(dp(58));heading.setPadding(dp(10),dp(10),dp(10),dp(10));add(root,heading,-2,0);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(0,dp(16),0,dp(12));scroll.addView(body);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_lock);logo.setContentDescription(null);
        LinearLayout.LayoutParams image=new LinearLayout.LayoutParams(dp(60),dp(60));image.gravity=Gravity.CENTER_HORIZONTAL;body.addView(logo,image);
        add(body,label("Bluetooth Klavye Kilidi",20,INK,true),-2,9);

        LinearLayout device=panel();add(body,device,-2,15);
        status=label("Bluetooth kontrol ediliyor",16,INK,true);add(device,status,-2,0);
        selected=label("Bilgisayar seçilmedi",14,GRAY,false);add(device,selected,-2,5);
        LinearLayout buttons=new LinearLayout(this);buttons.setOrientation(LinearLayout.HORIZONTAL);
        pairButton=button("Bluetooth\nEşleştirme",0xffbae6fd,Color.BLACK);
        StateListDrawable pairColors=new StateListDrawable();
        pairColors.addState(new int[]{-android.R.attr.state_enabled},bg(0xffe0f2fe,12,0));
        pairColors.addState(new int[]{},bg(0xffbae6fd,12,0));
        pairButton.setBackgroundTintList(null);pairButton.setBackground(pairColors);
        lockButton=button("Bilgisayarı\nKilitle",0xffb7edb9,Color.BLACK);
        Button[] actions={pairButton,lockButton};
        for(int i=0;i<actions.length;i++){
            Button b=actions[i];b.setGravity(Gravity.CENTER);b.setMaxLines(2);
            b.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,TypedValue.COMPLEX_UNIT_SP);
            b.setPadding(dp(2),dp(5),dp(2),dp(5));b.setMinHeight(dp(58));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(58),1);
            p.leftMargin=i==0?0:dp(8);buttons.addView(b,p);
        }
        add(device,buttons,-2,14);
        pairButton.setOnClickListener(v->{if(authorized()&&isSelectedBonded()){render();return;}tapHaptic(v);pairingRequested=true;beginHidPairing();});
        lockButton.setOnClickListener(v->{tapHaptic(v);requestPcLock();});

        buildProximityPanel(body);

        TextView instruction=label("Bilgisayardan, (Cihaz Ekle, Klavye)\nTüm İzin ve Eşleştirmeleri Onayla",13,INK,false);
        instruction.setGravity(Gravity.CENTER);instruction.setMaxLines(2);
        instruction.setIncludeFontPadding(false);instruction.setLineSpacing(0,1f);
        add(body,instruction,-2,12);

        TextView sig=label("Muhammed Yusuf OLGUN",13,0xffa1a1aa,false);sig.setMinHeight(dp(30));add(root,sig,-2,0);
        setContentView(root);render();
    }

    private void tapHaptic(View view){
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }
    private boolean authorized(){
        return !address.isEmpty()&&address.equalsIgnoreCase(authorizedAddress);
    }
    @android.annotation.SuppressLint("MissingPermission")
    private BluetoothDevice selectedDevice(){
        if(!isSelectedBonded())return null;
        try{BluetoothAdapter a=adapter();return a==null?null:a.getRemoteDevice(address);}
        catch(RuntimeException e){return null;}
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void handleHostCandidate(BluetoothDevice device){
        if(!pairingRequested||device==null||!permitted())return;
        if(!foreground){pendingHost=device;return;}
        try{
            if(device.getBondState()!=BluetoothDevice.BOND_BONDED)return;
            String candidate=device.getAddress();String dn=device.getName();String display=dn==null?candidate:dn;
            if(candidate.equalsIgnoreCase(authorizedAddress)){
                adoptHost(device);return;
            }
            if(hostDialog!=null&&hostDialog.isShowing())return;
            hostDialog=new AlertDialog.Builder(this).setTitle("Bilgisayar eşleşti")
                .setMessage(display+" bilgisayarı manuel ve mesafeye bağlı otomatik kilitleme için kullanılacak. Onaylıyor musunuz?")
                .setPositiveButton("Onayla",(d,w)->adoptHost(device))
                .setNegativeButton("İptal",(d,w)->{if(Build.VERSION.SDK_INT>=28&&hidLock!=null)hidLock.rejectHost(device);})
                .setOnCancelListener(d->{if(Build.VERSION.SDK_INT>=28&&hidLock!=null)hidLock.rejectHost(device);}).create();
            hostDialog.show();
        }catch(RuntimeException e){toast("Bilgisayar eşleşmesi doğrulanamadı.");}
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void adoptHost(BluetoothDevice device){
        if(Build.VERSION.SDK_INT<28||hidLock==null||hidLock.isClosed()||device==null){pairingRequested=false;toast("Klavye bağlantısı kapandı. Eşleştirmeyi yeniden başlatın.");return;}
        try{
            if(device.getBondState()!=BluetoothDevice.BOND_BONDED)return;
            stopScan();stopAlarm();hidWasConnected=false;hidLost=false;alertStatus="";nextScanAttempt=0;nextHidAttempt=SystemClock.elapsedRealtime()+15000;
            address=device.getAddress();String dn=device.getName();name=dn==null?address:dn;
            authorizedAddress=address;save();
            pairingRequested=false;pendingHost=null;
            hidLock.adoptHost(device);
            toast("Bilgisayar eşleştirildi.");
            render();startScanIfPossible(true);
        }catch(RuntimeException e){toast("Bilgisayar kaydedilemedi.");}
    }
    private void connectAuthorizedHost(){
        if(Build.VERSION.SDK_INT<28||!foreground||pairingRequested||!authorized())return;
        BluetoothDevice target=selectedDevice();if(target==null)return;
        long now=SystemClock.elapsedRealtime();
        HidLockController h=ensureHid();
        if(h.isConnected(target))return;
        if(now<nextHidAttempt)return;
        nextHidAttempt=now+18000;
        if(signalMonitor!=null)signalMonitor.leaveRadioForKeyboard();
        h.monitor(target);
    }
    private boolean automaticLock(){
        if(Build.VERSION.SDK_INT<28||!foreground||pairingRequested||!authorized()||calibrating||!tracker.lockRecommended())return false;
        BluetoothDevice target=selectedDevice();
        if(target==null||hidLock==null||!hidLock.isConnected(target))return false;
        if(signalMonitor!=null)signalMonitor.leaveRadioForKeyboard();
        return hidLock.lockIfConnected(target);
    }
    private void triggerAlert(String reason){
        if(!foreground||pairingRequested||!authorized()||calibrating)return;
        boolean eligible=tracker.lockRecommended();
        if(!eligible&&!hidLost&&!reason.contains("kesilmek üzere")){
            alertStatus="Sinyal kesildi · otomatik kilit askıda";
            refreshGauge();return;
        }
        startAlarm();alarmLockSent=false;autoUntil=0;autoReconnectTried=false;
        alertStatus=reason+(eligible?" · Windows+L hazırlanıyor":" · mesafe doğrulanmadı");
        if(eligible){
            long now=SystemClock.elapsedRealtime();
            autoUntil=now+1800;nextAutoTry=now;tryAlertLock(now);
        }
        refreshGauge();
    }
    private void tryAlertLock(long now){
        if(autoUntil<=0)return;
        if(!foreground||pairingRequested||calibrating||!authorized()||!tracker.lockRecommended()){
            autoUntil=0;return;
        }
        if(now>=autoUntil){
            autoUntil=0;alertStatus="Windows+L iletilemedi · klavye bağlantısını kontrol edin";return;
        }
        nextAutoTry=now+250;
        if(automaticLock()){
            alarmLockSent=true;autoUntil=0;
            alertStatus="Windows+L gönderiliyor";
        }else if(!autoReconnectTried&&Build.VERSION.SDK_INT>=28){
            BluetoothDevice target=selectedDevice();
            if(target!=null&&(hidLock==null||!hidLock.isConnected(target))){
                // A short retry only; never retain a stale key command after the alert.
                autoReconnectTried=true;
                if(signalMonitor!=null)signalMonitor.leaveRadioForKeyboard();
                ensureHid().monitor(target);
            }
        }
    }
    private void handleHidLink(boolean connected){
        if(!foreground||pairingRequested||!authorized())return;
        if(connected){
            boolean newlyConnected=!hidWasConnected;
            hidWasConnected=true;
            boolean wasLost=hidLost;hidLost=false;
            if(newlyConnected&&autoUntil>0)tryAlertLock(SystemClock.elapsedRealtime());
            if(wasLost&&!tracker.isLost()&&!tracker.isFar())alertStatus="";
        }else if(hidWasConnected){
            hidWasConnected=false;hidLost=true;
            if(calibrating){finishCalibration(false,"Klavye bağlantısı kesildi, kalibrasyon iptal edildi.");return;}
            if(tracker.markLinkLoss())triggerAlert("Bluetooth klavye bağlantısı kesildi");
            else if(!alarmLockSent)alertStatus="Bluetooth bağlantısı kesildi · Windows+L iletilemedi";
            refreshGauge();
        }
    }
    @android.annotation.SuppressLint("MissingPermission")
    private boolean sameAuthorizedHost(BluetoothDevice d){
        try{return d!=null&&authorized()&&d.getAddress().equalsIgnoreCase(address);}
        catch(RuntimeException e){return false;}
    }
    private final BroadcastReceiver disconnectReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(!foreground||pairingRequested||calibrating||!hidWasConnected||!BluetoothDevice.ACTION_ACL_DISCONNECT_REQUESTED.equals(intent.getAction()))return;
            BluetoothDevice d=intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if(!sameAuthorizedHost(d))return;
            // A LE-only GATT disconnect must not be mistaken for loss of the keyboard's classic ACL link.
            if(Build.VERSION.SDK_INT>=33&&intent.getIntExtra(BluetoothDevice.EXTRA_TRANSPORT,-1)!=BluetoothDevice.TRANSPORT_BREDR)return;
            if(Build.VERSION.SDK_INT<33)return; // cannot distinguish transport on older releases
            if(tracker.markLinkLoss())triggerAlert("Bluetooth bağlantısı kesilmek üzere");
        }
    };
    private void registerDisconnectReceiver(){
        if(disconnectReceiverRegistered)return;
        try{
            IntentFilter filter=new IntentFilter(BluetoothDevice.ACTION_ACL_DISCONNECT_REQUESTED);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(disconnectReceiver,filter,Context.RECEIVER_EXPORTED);
            else registerReceiver(disconnectReceiver,filter);
            disconnectReceiverRegistered=true;
        }catch(RuntimeException ignored){}
    }
    private void unregisterDisconnectReceiver(){
        if(!disconnectReceiverRegistered)return;
        try{unregisterReceiver(disconnectReceiver);}catch(RuntimeException ignored){}
        disconnectReceiverRegistered=false;
    }
    private boolean hidPairPermissions(){
        return permitted()&&(Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)==PackageManager.PERMISSION_GRANTED);
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void requestPcLock(){
        if(Build.VERSION.SDK_INT<28){toast("Bluetooth klavye kilidi Android 9 ve üzerini gerektirir.");return;}
        if(!isSelectedBonded()){toast("Önce Bluetooth Eşleştirme düğmesiyle bilgisayarı bağlayın.");return;}
        try{
            BluetoothAdapter a=adapter();if(a==null||!a.isEnabled())return;
            BluetoothDevice target=a.getRemoteDevice(address);
            if(signalMonitor!=null)signalMonitor.leaveRadioForKeyboard();
            ensureHid().lock(target);
        }catch(RuntimeException e){toast("Bluetooth klavye bağlantısı başlatılamadı.");}
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void beginHidPairing(){
        pairingRequested=true;stopScan();stopAlarm();hidWasConnected=false;hidLost=false;alertStatus="";
        if(Build.VERSION.SDK_INT<28){pairingRequested=false;toast("Bluetooth klavye eşleştirmesi Android 9 ve üzerini gerektirir.");openBluetoothSettings();return;}
        if(!hidPairPermissions()){
            if(Build.VERSION.SDK_INT>=31)requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},9);
            return;
        }
        BluetoothAdapter a=adapter();
        if(a==null){pairingRequested=false;toast("Bluetooth bulunamadı.");return;}
        try{
            if(!a.isEnabled()){
                if(!enablePending){enablePending=true;startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),12);}
                return;
            }
            ensureHid().preparePairing();
        }
        catch(RuntimeException e){enablePending=false;pairingRequested=false;toast("Bluetooth klavye profili başlatılamadı.");}
    }
    @android.annotation.TargetApi(28)
    private HidLockController ensureHid(){
        if(hidLock==null||hidLock.isClosed()){
            hidLock=new HidLockController(this,new HidLockController.Listener(){
                public void busy(boolean busy){if(lockButton!=null){lockButton.setEnabled(!busy);lockButton.setAlpha(busy?.72f:1f);}}
                public void message(String s){if(!isFinishing()&&!isDestroyed())toast(s);}
                public void pairingEnded(){pairingRequested=false;nextScanAttempt=0;nextHidAttempt=0;}
                public void failure(String s){
                    pairingRequested=false;
                    if(isFinishing()||isDestroyed()||!foreground){return;}
                    new AlertDialog.Builder(MainActivity.this).setTitle("Bluetooth klavye bağlantısı")
                        .setMessage(s+" Windows kilidi doğrulanmadı. Bilgisayarda telefonu Bluetooth klavye olarak eşleştirip uygulamayı açık tutun.")
                        .setPositiveButton("Klavye eşleştir",(d,w)->beginHidPairing()).setNegativeButton("Kapat",null).show();
                }
                public void pairingReady(){if(pairingRequested&&pendingHost==null&&(hostDialog==null||!hostDialog.isShowing()))requestHidDiscoverable();}
                public void hostCandidate(BluetoothDevice device){handleHostCandidate(device);}
                public void automaticResult(boolean sent){
                    if(!foreground)return;
                    alarmLockSent=sent;
                    if(sent)autoUntil=0;
                    alertStatus=sent?"Windows+L gönderildi":"Windows+L doğrulanamadı · Dinamik Kilit yedeği";
                    refreshGauge();
                }
                public void linkStateChanged(BluetoothDevice device,int state){
                    if(!sameAuthorizedHost(device))return;
                    if(state==BluetoothProfile.STATE_CONNECTED)handleHidLink(true);
                    else if(state==BluetoothProfile.STATE_DISCONNECTED)handleHidLink(false);
                    else if(state==BluetoothProfile.STATE_DISCONNECTING&&foreground&&!pairingRequested&&!calibrating&&hidWasConnected&&tracker.markLinkLoss())triggerAlert("Bluetooth bağlantısı kesilmek üzere");
                }
            });
        }
        return hidLock;
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void requestHidDiscoverable(){
        if(isFinishing()||isDestroyed()||!hidPairPermissions()||!pairingRequested)return;
        if(SystemClock.elapsedRealtime()<discoverableUntil){
            toast("Windows Bluetooth ayarından telefonu klavye olarak ekleyin.");return;
        }
        if(hidDiscoveryPending)return;
        hidDiscoveryPending=true;
        try{
            Intent discover=new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
            discover.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120);
            startActivityForResult(discover,11);
        }catch(RuntimeException e){hidDiscoveryPending=false;toast("Bluetooth bulunabilirlik ayarı açılamadı.");closeHid();}
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==11){
            hidDiscoveryPending=false;
            if(resultCode>0){
                discoverableUntil=SystemClock.elapsedRealtime()+resultCode*1000L;
                toast("Windows Bluetooth ayarlarında Cihaz ekle ile telefonu klavye olarak eşleştirin. Uygulamayı açık tutun.");
                if(Build.VERSION.SDK_INT>=28&&(hidLock==null||hidLock.isClosed())){
                    resumeHidPairing=true;if(foreground){resumeHidPairing=false;beginHidPairing();}
                }
            }else{pairingRequested=false;closeHid();toast("Klavye eşleştirmesi iptal edildi.");}
        }else if(requestCode==12){
            enablePending=false;
            if(resultCode==RESULT_OK){resumeHidPairing=true;if(foreground){resumeHidPairing=false;beginHidPairing();}}
            else{pairingRequested=false;toast("Bluetooth açılmadı.");}
        }
    }
    private void closeHid(){
        if(Build.VERSION.SDK_INT>=28&&hidLock!=null){hidLock.close();hidLock=null;}
    }

    private void buildProximityPanel(LinearLayout body){
        LinearLayout card=panel();add(body,card,-2,13);
        TextView heading=label("Kilitleme Mesafesi",18,INK,true);add(card,heading,-2,0);
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER);
        TextView zero=label("0",15,Color.BLACK,true), two=label("2m+",15,Color.BLACK,true);
        gaugeStart=zero;gaugeEnd=two;
        LinearLayout.LayoutParams zeroP=new LinearLayout.LayoutParams(-2,-2);zeroP.rightMargin=dp(8);row.addView(zero,zeroP);
        gaugeFrame=new LinearLayout(this);gaugeFrame.setOrientation(LinearLayout.HORIZONTAL);
        gaugeFrame.setGravity(Gravity.CENTER);gaugeFrame.setPadding(dp(3),dp(3),dp(3),dp(3));gaugeFrame.setBackground(bg(Color.WHITE,5,0xff334155));
        for(int i=0;i<4;i++){
            View box=new View(this);bars[i]=box;
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(25),1);p.leftMargin=dp(i==0?0:2);gaugeFrame.addView(box,p);
        }
        row.addView(gaugeFrame,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams twoP=new LinearLayout.LayoutParams(-2,-2);twoP.leftMargin=dp(8);row.addView(two,twoP);
        add(card,row,-2,9);
        proximityStatus=label("Ölçüm bekleniyor",12,GRAY,false);add(card,proximityStatus,-2,7);
        row.setOnClickListener(v->retryScan());proximityStatus.setOnClickListener(v->retryScan());row.setContentDescription("Yakınlık göstergesi. Sinyal zayıfladıkça yeşilden kırmızıya doğru dolan gösterge. Kalibrasyon için dokunun.");
        refreshGauge();
    }
    private boolean scanPermitted(){
        return permitted()&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
            &&(Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED);
    }
    private boolean locationEnabled(){
        try{
            if(Build.VERSION.SDK_INT>=28){
                LocationManager lm=getSystemService(LocationManager.class);
                return lm!=null&&lm.isLocationEnabled();
            }
            return Settings.Secure.getInt(getContentResolver(),Settings.Secure.LOCATION_MODE,Settings.Secure.LOCATION_MODE_OFF)!=Settings.Secure.LOCATION_MODE_OFF;
        }catch(RuntimeException e){return false;}
    }
    private void openSettings(String action){
        try{startActivity(new Intent(action));}catch(RuntimeException e){toast("Telefon ayarlarını elle açın.");}
    }
    private void askLocationEnabled(){
        new AlertDialog.Builder(this).setTitle("Konum kapalı")
            .setMessage("Bluetooth ile fiziksel yakınlık ölçebilmek için Android'in sistem Konum anahtarını açın. Bu, uygulama izinlerinden ayrıdır. Uygulama GPS konumu okumaz ve konum verisi göndermez.")
            .setPositiveButton("Konum ayarını aç",(d,w)->openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            .setNegativeButton("Şimdi değil",null).show();
    }
    private void retryScan(){
        if(!permitted()){requestScanPermission();return;}
        if(!isSelectedBonded()){toast("Önce Bluetooth eşleştirmesi yapın.");refreshGauge();return;}
        if(!scanPermitted()){requestScanPermission();return;}
        if(!locationEnabled()){askLocationEnabled();return;}
        if(calibrating){toast("Kalibrasyon sürüyor.");return;}
        long now=SystemClock.elapsedRealtime();
        if(lastRawAt>=0&&now-lastRawAt<=(measurementSource==PcSignalMonitor.CLASSIC?PcSignalMonitor.CLASSIC_STALE:ProximityTracker.STALE_MS)){
            if(!tracker.isCalibrated()){beginCalibration(false);return;}
            new AlertDialog.Builder(this).setTitle("Yakınlık ölçümü")
                .setItems(new String[]{"Yakın referans (önerilen)","1 ve 2 m kalibrasyonu","Yeniden ölç"},(d,w)->{
                    if(w==0)beginCalibration(false);else if(w==1)beginCalibration(true);else restartScan();
                })
                .setNegativeButton("Kapat",null).show();return;
        }
        if(signalMonitor!=null&&signalMonitor.isRunning()&&now-lastManualScan<15000){
            toast("Bilgisayardan gerçek ölçüm bekleniyor.");return;
        }
        restartScan();
    }
    private void restartScan(){
        lastManualScan=SystemClock.elapsedRealtime();stopScan();stopAlarm();alertStatus="";nextScanAttempt=0;
        startScanIfPossible(true);
    }
    private String calKey(int source){return "rssi_cal_v2_"+address+"_"+source+"_";}
    private ProximityTracker.Calibration savedCalibration(int source){
        if(source<0||source>PcSignalMonitor.CLASSIC||address.isEmpty())return null;
        String key=calKey(source);
        android.content.SharedPreferences prefs=getPreferences(0);
        if(!prefs.contains(key+"one")||!prefs.contains(key+"two")||!prefs.contains(key+"noise"))return null;
        boolean relative=prefs.getBoolean(key+"relative",false);
        ProximityTracker.Calibration c=relative?ProximityTracker.Calibration.relative(prefs.getFloat(key+"one",0),prefs.getFloat(key+"noise",0)):
            new ProximityTracker.Calibration(prefs.getFloat(key+"one",0),prefs.getFloat(key+"two",0),prefs.getFloat(key+"noise",0));
        return c.valid()?c:null;
    }
    private int preferredSource(){
        int source=getPreferences(0).getInt("rssi_cal_source_"+address,-1);
        return savedCalibration(source)!=null?source:-1;
    }
    private void beginCalibration(boolean twoPoint){
        if(!foreground||pairingRequested||!authorized()||!scanPermitted()||!locationEnabled())return;
        if(measurementSource<0||measurementSource>PcSignalMonitor.CLASSIC||lastRawAt<0){
            toast("Önce bilgisayardan sinyal alınması gerekiyor.");return;
        }
        calibrating=true;calTwoPoint=twoPoint;calSource=measurementSource;calPhase=1;calCollector=null;
        stopAlarm();alertStatus="";alarmLockSent=false;tracker.setCalibration(null);
        promptCalibration(1);
    }
    private void promptCalibration(int phase){
        calPhase=phase;calCollector=null;calDeadline=0;
        if(!foreground||!calibrating)return;
        String metres=phase==1?"1":"2";
        calDialog=new AlertDialog.Builder(this).setTitle(calTwoPoint?metres+" metre kalibrasyonu":"Yakın referans")
            .setMessage(calTwoPoint?("Telefonu bilgisayardan "+metres+" metre uzakta ve sabit tutun. Ölç'e dokunun."):
                "Telefonu bilgisayarın yaklaşık 1 metre yakınında, normal kullanım yönünde sabit tutun. Ölç'e dokunun. Tek ölçüm aşamasıyla sinyal bazlı kilit hazırlanacak; kesin 2 m olarak ölçülmez.")
            .setPositiveButton("Ölç",(d,w)->{
                calDialog=null;
                if(!calibrating||calSource!=measurementSource)return;
                calCollector=new ProximityTracker.Collector(calSource==PcSignalMonitor.CLASSIC);
                calDeadline=SystemClock.elapsedRealtime()+(calSource==PcSignalMonitor.CLASSIC?90000:22000);
                refreshGauge();
            })
            .setNegativeButton("İptal",(d,w)->finishCalibration(false,null))
            .setOnCancelListener(d->finishCalibration(false,null)).create();
        calDialog.show();
        refreshGauge();
    }
    private void calibrationSample(int rssi,int source,long now){
        if(!calibrating||source!=calSource||calCollector==null)return;
        if(!calCollector.add(rssi,now)||!calCollector.ready())return;
        double median=calCollector.median(),spread=calCollector.spread();
        calCollector=null;
        if(calPhase==1){
            calNear=median;calNoise=spread;
            // A single robust near reference is enough for the signal-based mode.
            ProximityTracker.Calibration relative=ProximityTracker.Calibration.relative(calNear,calNoise);
            if(!relative.valid()){
                finishCalibration(false,"Yakın sinyal çok zayıf veya dalgalı. Telefonu sabit ve biraz daha yakın tutup tekrar deneyin.");return;
            }
            if(!calTwoPoint||spread>6){
                saveCalibration(relative,source,calTwoPoint?"Mesafe ayrımı güvenilir değil. Sinyal bazlı yakın referans kaydedildi.":"Yakın referans kaydedildi. Sinyal bazlı kilit hazır.");
                return;
            }
            promptCalibration(2);return;
        }
        ProximityTracker.Calibration c=new ProximityTracker.Calibration(calNear,median,Math.max(calNoise,spread));
        if(!c.valid()){
            // Do not send the user back into an impossible two-point calibration loop.
            ProximityTracker.Calibration relative=ProximityTracker.Calibration.relative(calNear,calNoise);
            saveCalibration(relative,source,"1–2 m ayrımı yapılamadı; sinyal bazlı mod kaydedildi. Tekrar bilgisayarın yakınına dönün.");
            return;
        }
        saveCalibration(c,source,"Mesafe kalibrasyonu hazır. Bilgisayarın 1 m yakınına dönün.");
    }
    private void saveCalibration(ProximityTracker.Calibration c,int source,String message){
        if(!c.valid()){finishCalibration(false,"Sinyal güvenilir değil. Otomatik kilit etkinleştirilemedi.");return;}
        String key=calKey(source);
        getPreferences(0).edit().putFloat(key+"one",(float)c.one).putFloat(key+"two",(float)c.two)
            .putFloat(key+"noise",(float)c.noise).putBoolean(key+"relative",c.relative)
            .putInt("rssi_cal_source_"+address,source).apply();
        finishCalibration(true,message);
    }
    private void finishCalibration(boolean success,String message){
        if(!calibrating)return;
        int oldSource=calSource;
        boolean atNearPoint=success&&calPhase==1&&oldSource==measurementSource&&lastRawAt>=0;
        calibrating=false;calTwoPoint=false;calCollector=null;calSource=-1;calPhase=0;calDeadline=0;
        AlertDialog old=calDialog;calDialog=null;if(old!=null&&old.isShowing())old.dismiss();
        if(!success&&message!=null){
            // A failed recalibration must not fall back to a known questionable calibration.
            String key=calKey(oldSource);
            getPreferences(0).edit().remove(key+"one").remove(key+"two").remove(key+"noise").remove(key+"relative").apply();
        }
        tracker.setCalibration(savedCalibration(measurementSource));alertStatus="";alarmLockSent=false;
        if(atNearPoint)tracker.armFromNearReference(lastRawAt);
        if(message!=null&&foreground)toast(message);
        refreshGauge();
    }
    private void requestScanPermission(){
        ArrayList<String> missing=new ArrayList<>();
        if(Build.VERSION.SDK_INT>=31){
            if(checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)missing.add(Manifest.permission.BLUETOOTH_CONNECT);
            if(checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)!=PackageManager.PERMISSION_GRANTED)missing.add(Manifest.permission.BLUETOOTH_SCAN);
        }
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
            missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if(missing.isEmpty())return;
        new AlertDialog.Builder(this).setTitle("Yakınlık ölçümü")
            .setMessage("Android, Bluetooth sinyalinden yaklaşık mesafe hesaplamak için yakındaki cihaz ve konum izni isteyebilir. GPS kullanılmaz. Yalnızca seçilmiş bilgisayarın Bluetooth yayını değerlendirilir. İzin olmadan Windows Dinamik Kilit bağımsız çalışır.")
            .setPositiveButton("İzin ver",(d,w)->requestPermissions(missing.toArray(new String[0]),8))
            .setNeutralButton("Uygulama ayarları",(d,w)->{try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(RuntimeException ignored){}})
            .setNegativeButton("Şimdi değil",null).show();
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void startScanIfPossible(boolean askPermission){
        if(!foreground||pairingRequested||!isSelectedBonded()||(signalMonitor!=null&&signalMonitor.isRunning())){refreshGauge();return;}
        if(!scanPermitted()){
            if(askPermission)requestScanPermission();
            refreshGauge();return;
        }
        if(!locationEnabled()){
            if(askPermission)askLocationEnabled();
            refreshGauge();return;
        }
        long now=SystemClock.elapsedRealtime();if(now<nextScanAttempt)return;
        nextScanAttempt=now+8000;
        stopScan();
        try{
            BluetoothAdapter a=adapter();BluetoothDevice target=selectedDevice();
            if(a==null||target==null||!a.isEnabled())return;
            signalMonitor=new PcSignalMonitor(this,a,target,new PcSignalMonitor.Listener(){
                public void sourceChanged(int source){
                    if(calibrating&&calSource!=source){
                        if(calTwoPoint&&calPhase==2)saveCalibration(ProximityTracker.Calibration.relative(calNear,calNoise),calSource,"Ölçüm kaynağı değişti; önceki kaynak için yakın referans kaydedildi.");
                        else finishCalibration(false,"Ölçüm kaynağı değişti. Yeni sinyal geldiğinde yakın referansı ölçün.");
                    }
                    if(tracker.checkSignalLoss(SystemClock.elapsedRealtime()))triggerAlert("Bluetooth ölçüm sinyali kesildi");
                    tracker.changeSource(source==PcSignalMonitor.CLASSIC?PcSignalMonitor.CLASSIC_STALE:ProximityTracker.STALE_MS);
                    measurementSource=source;lastRawAt=-1;tracker.setCalibration(savedCalibration(source));refreshGauge();
                }
                public void sample(int rssi,int source){
                    if(!foreground||pairingRequested||source!=measurementSource||!scanPermitted()||!locationEnabled())return;
                    long now=SystemClock.elapsedRealtime();lastRawAt=now;
                    if(calibrating){calibrationSample(rssi,source,now);refreshGauge();return;}
                    if(tracker.observe(rssi,now))triggerAlert("Doğrulanmış uzaklaşma");
                    if(!hidLost&&!tracker.hasAlarm()&&!tracker.isLost()&&!tracker.isFar()){alertStatus="";alarmLockSent=false;}
                    refreshGauge();
                }
                public void statusChanged(String message){measurementStatus=message;refreshGauge();}
            });
            signalMonitor.start(preferredSource());
        }catch(RuntimeException e){stopScan();measurementStatus="Bluetooth ölçümü açılamadı · tekrar deneniyor";}
        refreshGauge();
    }
    private void stopScan(){
        PcSignalMonitor old=signalMonitor;signalMonitor=null;
        if(old!=null)old.stop();
        if(calibrating)finishCalibration(false,null);
        tracker.reset();tracker.setCalibration(null);measurementSource=-1;lastRawAt=-1;measurementStatus="Ölçüm bekleniyor";
    }
    private void startAlarm(){
        stopAlarm();
        alarmEnd=SystemClock.elapsedRealtime()+2000;
        try{tone=new ToneGenerator(AudioManager.STREAM_ALARM,85);}
        catch(RuntimeException ignored){tone=null;}
        if(tone!=null)proximityHandler.post(alarmBeat);
        proximityHandler.postDelayed(alarmStop,2000);
    }
    private void stopAlarm(){
        proximityHandler.removeCallbacks(alarmBeat);proximityHandler.removeCallbacks(alarmStop);
        alarmEnd=0;autoUntil=0;
        ToneGenerator old=tone;tone=null;
        if(old!=null){try{old.stopTone();old.release();}catch(RuntimeException ignored){}}
    }
    private void refreshGauge(){
        if(proximityStatus==null)return;
        long now=SystemClock.elapsedRealtime();
        boolean live=tracker.isReady(now)&&scanPermitted()&&locationEnabled()&&!calibrating;
        boolean relative=tracker.isRelative()||(!tracker.isCalibrated()&&!calTwoPoint);
        if(gaugeStart!=null){String left=relative?"Yakın":"0",right=relative?"Uzak":"2m+";
            if(!gaugeStart.getText().toString().equals(left))gaugeStart.setText(left);
            if(!gaugeEnd.getText().toString().equals(right))gaugeEnd.setText(right);
        }
        boolean loss=hidLost||tracker.isLost();
        int active=calibrating?-1:((hidLost||(tracker.isLost()&&tracker.lockRecommended())||now<alarmEnd)?3:(live?tracker.displayBin():-1));
        boolean blink=active==3&&now<alarmEnd&&(((alarmEnd-now)/180)%2==0);
        for(int i=0;i<bars.length;i++){
            if(bars[i]==null)continue;
            int color=i<=active?((i==3&&blink)?0xffffe4e6:BAR_COLORS[i]):0xffe2e8f0;
            if(renderedBars[i]!=color){renderedBars[i]=color;bars[i].setBackground(bg(color,2,i<=active?0xff334155:0));}
        }
        if(calibrating){
            proximityStatus.setTextColor(INK);
            proximityStatus.setText((calTwoPoint?calPhase+" m kalibrasyonu":"Yakın referans")+(calCollector==null?" · hazır olduğunuzda Ölç":(" · "+calCollector.count()+"/"+calCollector.target()+" ölçüm")));
        }else if(loss){
            proximityStatus.setTextColor(0xffb91c1c);
            proximityStatus.setText(!alertStatus.isEmpty()?alertStatus:(hidLost?"Bluetooth klavye bağlantısı kesildi":"Bluetooth ölçüm sinyali kesildi"));
        }else if(live){
            String source=measurementSource==PcSignalMonitor.CLASSIC?"Klasik BT":(measurementSource==PcSignalMonitor.BLE?"BLE":"Bağlantı RSSI");
            String[] bands=tracker.isRelative()?new String[]{"Yakın","Sinyal azalıyor","Sinyal zayıf","Sinyal çok zayıf"}:new String[]{"1 m ve altı","1–1,5 m","1,5–1,8 m","1,8 m üzeri"};
            int bin=tracker.displayBin();
            String distance=(tracker.isRelative()?"Sinyal bazlı: ":"Tahmini ")+bands[bin]+" · "+source;
            if(tracker.isRelative())distance+=" · "+Math.round(tracker.signalDrop())+"/"+Math.round(tracker.requiredDrop())+" dB";
            if(tracker.isFar()&&!alertStatus.isEmpty())distance+=" · "+alertStatus;
            else if(!tracker.isArmed())distance+=" · bilgisayara yaklaşın";
            else if(tracker.isFar()&&!tracker.lockRecommended())distance+=" · doğrulanıyor";
            else if(tracker.isArmed()&&!tracker.hasAlarm())distance+=" · Kilit hazır";
            proximityStatus.setText(distance);
            proximityStatus.setTextColor(tracker.displayBin()==3?0xffb91c1c:GRAY);
        }else{
            proximityStatus.setTextColor(GRAY);
            if(address.isEmpty())proximityStatus.setText("Bilgisayar eşleştirilmedi");
            else if(!scanPermitted())proximityStatus.setText("Ölçüm izni için göstergeye dokunun");
            else if(!locationEnabled())proximityStatus.setText("Konum kapalı · açmak için göstergeye dokunun");
            else if(pairingRequested)proximityStatus.setText("Klavye eşleştirmesi bekleniyor");
            else if(lastRawAt>=0&&!tracker.isCalibrated())proximityStatus.setText("Yakın referans için göstergeye dokunun");
            else if(lastRawAt>=0&&tracker.isCalibrated())proximityStatus.setText("Kararlı ölçüm bekleniyor…");
            else proximityStatus.setText(measurementStatus);
        }
    }

    @Override protected void onResume(){
        super.onResume();foreground=true;nextScanAttempt=0;nextHidAttempt=0;registerDisconnectReceiver();
        if(resumeHidPairing){resumeHidPairing=false;beginHidPairing();}
        if(pendingHost!=null){BluetoothDevice d=pendingHost;pendingHost=null;handleHostCandidate(d);}
        connectAuthorizedHost();
        refresh.removeCallbacks(update);refresh.post(update);
        proximityHandler.removeCallbacks(proximityTick);proximityHandler.post(proximityTick);
        startScanIfPossible(false);
    }
    @Override protected void onPause(){
        foreground=false;unregisterDisconnectReceiver();hidWasConnected=false;hidLost=false;alertStatus="";refresh.removeCallbacks(update);proximityHandler.removeCallbacks(proximityTick);
        stopScan();stopAlarm();if(Build.VERSION.SDK_INT>=28&&hidLock!=null)hidLock.cancelPending();super.onPause();
    }
    @Override protected void onStop(){if(!hidDiscoveryPending&&!enablePending){pairingRequested=false;pendingHost=null;}closeHid();super.onStop();}
    @Override protected void onDestroy(){stopScan();stopAlarm();closeHid();super.onDestroy();}
    private BluetoothAdapter adapter(){BluetoothManager m=getSystemService(BluetoothManager.class);return m==null?null:m.getAdapter();}
    private boolean permitted(){return Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;}
    private void openBluetoothSettings(){
        try{startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));}
        catch(Exception e){toast("Telefonun Bluetooth ayarlarını elle açın.");}
    }

    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==8){
            nextScanAttempt=0;
            startScanIfPossible(false);refreshGauge();
            if(scanPermitted()&&!locationEnabled()&&foreground)askLocationEnabled();
        }else if(requestCode==9){
            if(hidPairPermissions())beginHidPairing();else{pairingRequested=false;toast("Klavye eşleştirmesi için Bluetooth izni gerekir.");}
        }
    }

    private void save(){
        getPreferences(0).edit().putString("address",address).putString("name",name).putString("hid_authorized_address",authorizedAddress).remove("native_lock_reported_enabled").apply();
    }

    @android.annotation.SuppressLint("MissingPermission")
    private boolean isSelectedBonded(){
        if(address.isEmpty()||!permitted())return false;
        try{
            BluetoothAdapter a=adapter();if(a==null||!a.isEnabled())return false;
            for(BluetoothDevice d:a.getBondedDevices())if(address.equalsIgnoreCase(d.getAddress()))return true;
        }catch(SecurityException ignored){}
        return false;
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void render(){
        if(status==null)return;
        BluetoothAdapter a=adapter();boolean paired=false, linked=false;
        if(a==null){status.setText("Bluetooth desteklenmiyor");status.setTextColor(INK);}
        else if(!permitted()){status.setText("Bluetooth izni gerekli");status.setTextColor(INK);}
        else {
            try{
                if(!a.isEnabled()){status.setText("Bluetooth kapalı");status.setTextColor(INK);}
                else {
                    paired=isSelectedBonded();
                    if(paired){
                        BluetoothDevice target=selectedDevice();
                        linked=Build.VERSION.SDK_INT>=28&&hidLock!=null&&hidLock.isConnected(target);
                        status.setText(linked?"Bluetooth klavye bağlı":(pairingRequested?"Klavye eşleştirmesi bekleniyor":"Eşleşmiş · klavye bağlantısı yok"));status.setTextColor(linked?GREEN:INK);
                    }else{status.setText(pairingRequested?"Klavye eşleştirmesi bekleniyor":"Bluetooth açık • eşleştirme bekleniyor");status.setTextColor(INK);}
                }
            }catch(SecurityException e){status.setText("Bluetooth izni gerekli");status.setTextColor(INK);}
        }
        boolean approvedPair=paired&&authorized();
        if(pairButton!=null){
            pairButton.setEnabled(!approvedPair);
            pairButton.setContentDescription(approvedPair?"Bluetooth eşleştirme tamamlandı":"Bluetooth Eşleştirme");
        }
        selected.setText(name.isEmpty()?"Bilgisayar eşleştirilmedi":name+(paired?" • eşleşmiş":" • eşleşme doğrulanmadı"));
        handleHidLink(linked);
        if(paired)connectAuthorizedHost();
        if((!paired||!scanPermitted()||!locationEnabled())&&signalMonitor!=null){stopScan();if(!hidLost)stopAlarm();}
        if(paired&&!pairingRequested&&(signalMonitor==null||!signalMonitor.isRunning()))startScanIfPossible(false);
        refreshGauge();
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
