package com.olgun.pcyakinlik;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.SystemClock;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.util.TypedValue;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.Comparator;

public class MainActivity extends Activity {
    private static final int BLUE=0xff0284c7, INK=0xff172334, GRAY=0xff667085,
        BG=0xfff8fafc, GREEN=0xff15803d, LINE=0xffdce4ed;
    private TextView status, selected, setupHeading;
    private LinearLayout setupPanel, setupDetails;
    private Button lockButton;
    private HidLockController hidLock;
    private boolean setupExpanded=false, hidDiscoveryPending=false, resumeHidPairing=false;
    private long discoverableUntil=0;
    private TextView proximityStatus;
    private LinearLayout gaugeFrame;
    private final View[] bars=new View[4];
    private static final int[] BAR_COLORS={0xffa7e6a3,0xfff9dd4c,0xfffb923c,0xffef4444};
    private final ProximityTracker tracker=new ProximityTracker();
    private final Handler proximityHandler=new Handler(Looper.getMainLooper());
    private BluetoothLeScanner scanner;
    private ScanCallback scanCallback;
    private boolean foreground=false, scanning=false, scanAttempted=false;
    private boolean scanFailed=false, scanExpired=false;
    private long scanStarted=0, alarmEnd=0;
    private ToneGenerator tone;
    private final Runnable proximityTick=new Runnable(){
        public void run(){
            if(!foreground)return;
            if(scanning&&SystemClock.elapsedRealtime()-scanStarted>=180000L){
                stopScan();scanExpired=true;
            }
            refreshGauge();
            proximityHandler.postDelayed(this,250);
        }
    };
    private final Runnable alarmBeat=new Runnable(){
        public void run(){
            if(!foreground||tone==null||SystemClock.elapsedRealtime()>=alarmEnd){stopAlarm();return;}
            try{tone.startTone(ToneGenerator.TONE_PROP_BEEP,145);}catch(RuntimeException ignored){stopAlarm();return;}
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
    private void step(LinearLayout parent,String number,String title,String description,int margin){
        LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.TOP);
        TextView counter=label(number,14,BLUE,true);counter.setBackground(bg(0xffe0f2fe,10,0));
        LinearLayout.LayoutParams n=new LinearLayout.LayoutParams(dp(30),dp(30));n.rightMargin=dp(11);r.addView(counter,n);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        TextView heading=label(title,15,INK,true);heading.setGravity(Gravity.START);add(content,heading,-2,0);
        TextView desc=label(description,13,GRAY,false);desc.setGravity(Gravity.START);add(content,desc,-2,4);
        r.addView(content,new LinearLayout.LayoutParams(0,-2,1));add(parent,r,-2,margin);
    }

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        address=getPreferences(0).getString("address","");
        name=getPreferences(0).getString("name","");

        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(18),dp(10),dp(18),dp(8));root.setBackgroundColor(BG);
        TextView heading=label("PC Yakınlık Kilidi",22,Color.WHITE,true);heading.setBackground(bg(BLUE,16,0));
        heading.setMinHeight(dp(58));heading.setPadding(dp(10),dp(10),dp(10),dp(10));add(root,heading,-2,0);
        heading.setOnClickListener(v->setSetupExpanded(false));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(0,dp(16),0,dp(12));scroll.addView(body);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_lock);logo.setContentDescription(null);
        LinearLayout.LayoutParams image=new LinearLayout.LayoutParams(dp(60),dp(60));image.gravity=Gravity.CENTER_HORIZONTAL;body.addView(logo,image);
        add(body,label("Windows Dinamik Kilit",20,INK,true),-2,9);

        LinearLayout device=panel();add(body,device,-2,15);
        status=label("Bluetooth kontrol ediliyor",16,INK,true);add(device,status,-2,0);
        selected=label("Bilgisayar seçilmedi",14,GRAY,false);add(device,selected,-2,5);
        LinearLayout buttons=new LinearLayout(this);buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button pair=button("Bluetooth\nEşleştirme",0xffb7edb9,Color.BLACK);
        Button select=button("Eşleşmiş\nBilgisayarı Seç",0xfff8df53,Color.BLACK);
        lockButton=button("Bilgisayarı\nKilitle",0xffdc2626,Color.WHITE);
        Button[] actions={pair,select,lockButton};
        for(int i=0;i<actions.length;i++){
            Button b=actions[i];b.setGravity(Gravity.CENTER);b.setMaxLines(2);
            b.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,TypedValue.COMPLEX_UNIT_SP);
            b.setPadding(dp(2),dp(5),dp(2),dp(5));b.setMinHeight(dp(58));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(58),1);
            p.leftMargin=i==0?0:dp(8);buttons.addView(b,p);
        }
        add(device,buttons,-2,14);
        pair.setOnClickListener(v->openPairingOptions());
        select.setOnClickListener(v->chooseDevice());
        lockButton.setOnClickListener(v->requestPcLock());

        buildProximityPanel(body);

        setupPanel=panel();add(body,setupPanel,-2,13);
        setupHeading=label("Windows 10/11 kurulumu",16,INK,true);
        setupHeading.setSingleLine(true);setupHeading.setGravity(Gravity.CENTER);
        setupHeading.setPadding(dp(2),dp(7),dp(2),dp(7));setupHeading.setMinHeight(dp(42));
        setupHeading.setFocusable(true);setupHeading.setOnClickListener(v->setSetupExpanded(!setupExpanded));
        add(setupPanel,setupHeading,-2,0);
        setupDetails=new LinearLayout(this);setupDetails.setOrientation(LinearLayout.VERTICAL);
        step(setupDetails,"1","Telefonu eşleştirin","Windows Ayarları → Bluetooth ve cihazlar → Cihaz ekle → Bluetooth. Telefonu seçin.",10);
        step(setupDetails,"2","Dinamik Kilit’i açın","Windows Ayarları → Hesaplar → Oturum açma seçenekleri → Dinamik kilit. Uzaklaştığınızda cihazın otomatik kilitlenmesine izin verin.",13);
        step(setupDetails,"3","Kilit düğmesini kullanın","Android 9 ve üzeri HID destekli telefonlarda Bluetooth Eşleştirme → Klavye eşleştirmesi ile Windows'ta telefonu Bluetooth klavye olarak eşleştirin. Uygulamayı önde tutun; eşleşmiş bilgisayarı seçin ve Bilgisayarı Kilitle'ye dokunun.",13);
        step(setupDetails,"4","Kilitlemeyi deneyin","Dinamik Kilit için Windows oturumu boşta iken telefonla uzaklaşın. Kırmızı düğme yalnızca aktif HID bağlantısında Windows + L gönderir; kilidi Windows'ta kontrol edin.",13);
        add(setupPanel,setupDetails,-2,0);setSetupExpanded(false);

        TextView note=label("Otomatik kilitlemeyi Windows Dinamik Kilit yönetir. 2 m göstergesi yaklaşık BLE ölçümüdür. Kırmızı düğme, uyumlu aktif HID bağlantısında Windows + L gönderir. Oturumun kilitlendiğini bilgisayarda doğrulayın.",13,GRAY,false);
        note.setGravity(Gravity.START);note.setPadding(dp(10),dp(4),dp(10),dp(4));add(body,note,-2,12);
        TextView sig=label("Muhammed Yusuf OLGUN",13,0xffa1a1aa,false);sig.setMinHeight(dp(30));add(root,sig,-2,0);
        setContentView(root);render();
    }

    private void setSetupExpanded(boolean expanded){
        setupExpanded=expanded;
        if(setupDetails==null||setupPanel==null)return;
        if(setupPanel.isLaidOut())TransitionManager.beginDelayedTransition(setupPanel,new AutoTransition().setDuration(180));
        setupDetails.setVisibility(expanded?View.VISIBLE:View.GONE);
        setupHeading.setContentDescription("Windows 10/11 kurulumu. "+(expanded?"Kapat":"Aç"));
    }
    private void openPairingOptions(){
        new AlertDialog.Builder(this).setTitle("Bluetooth Eşleştirme")
            .setItems(new String[]{"Telefon eşleştirme (Dinamik Kilit)","Klavye eşleştirmesi (Bilgisayarı Kilitle)"},(d,i)->{
                if(i==0){closeHid();openBluetoothSettings();}else beginHidPairing();
            }).setNegativeButton("Kapat",null).show();
    }
    private boolean hidPairPermissions(){
        return permitted()&&(Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)==PackageManager.PERMISSION_GRANTED);
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void requestPcLock(){
        if(Build.VERSION.SDK_INT<28){toast("Bluetooth klavye kilidi Android 9 ve üzerini gerektirir.");return;}
        if(!isSelectedBonded()){toast("Önce eşleşmiş bilgisayarı seçin.");return;}
        try{
            BluetoothAdapter a=adapter();if(a==null||!a.isEnabled())return;
            BluetoothDevice target=a.getRemoteDevice(address);
            ensureHid().lock(target);
        }catch(RuntimeException e){toast("Bluetooth klavye bağlantısı başlatılamadı.");}
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void beginHidPairing(){
        if(Build.VERSION.SDK_INT<28){toast("Bluetooth klavye eşleştirmesi Android 9 ve üzerini gerektirir.");return;}
        if(!hidPairPermissions()){
            if(Build.VERSION.SDK_INT>=31)requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},9);
            return;
        }
        BluetoothAdapter a=adapter();
        if(a==null||!a.isEnabled()){openBluetoothSettings();return;}
        try{ensureHid().preparePairing();}
        catch(RuntimeException e){toast("Bluetooth klavye profili başlatılamadı.");}
    }
    @android.annotation.TargetApi(28)
    private HidLockController ensureHid(){
        if(hidLock==null||hidLock.isClosed()){
            hidLock=new HidLockController(this,new HidLockController.Listener(){
                public void busy(boolean busy){if(lockButton!=null){lockButton.setEnabled(!busy);lockButton.setAlpha(busy?.72f:1f);}}
                public void message(String s){if(!isFinishing()&&!isDestroyed())toast(s);}
                public void failure(String s){
                    if(isFinishing()||isDestroyed()||!foreground){return;}
                    new AlertDialog.Builder(MainActivity.this).setTitle("Bluetooth klavye bağlantısı")
                        .setMessage(s+" Windows kilidi doğrulanmadı. Bilgisayarda telefonu Bluetooth klavye olarak eşleştirip uygulamayı açık tutun.")
                        .setPositiveButton("Klavye eşleştir",(d,w)->beginHidPairing()).setNegativeButton("Kapat",null).show();
                }
                public void pairingReady(){requestHidDiscoverable();}
            });
        }
        return hidLock;
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void requestHidDiscoverable(){
        if(isFinishing()||isDestroyed()||!hidPairPermissions())return;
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
            }else{closeHid();toast("Klavye eşleştirmesi iptal edildi.");}
        }
    }
    private void closeHid(){
        if(Build.VERSION.SDK_INT>=28&&hidLock!=null){hidLock.close();hidLock=null;}
    }

    private void buildProximityPanel(LinearLayout body){
        LinearLayout card=panel();add(body,card,-2,13);
        TextView heading=label("Kilitleme Mesafesi",18,INK,true);add(card,heading,-2,0);
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER);
        TextView zero=label("0",15,Color.BLACK,true), two=label("2m",15,Color.BLACK,true);
        LinearLayout.LayoutParams zeroP=new LinearLayout.LayoutParams(-2,-2);zeroP.rightMargin=dp(8);row.addView(zero,zeroP);
        gaugeFrame=new LinearLayout(this);gaugeFrame.setOrientation(LinearLayout.HORIZONTAL);
        gaugeFrame.setGravity(Gravity.CENTER);gaugeFrame.setPadding(dp(3),dp(3),dp(3),dp(3));gaugeFrame.setBackground(bg(Color.WHITE,5,0xff334155));
        for(int i=0;i<4;i++){
            View box=new View(this);bars[i]=box;
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(28),dp(28));p.leftMargin=dp(i==0?0:3);gaugeFrame.addView(box,p);
        }
        row.addView(gaugeFrame,new LinearLayout.LayoutParams(-2,-2));
        LinearLayout.LayoutParams twoP=new LinearLayout.LayoutParams(-2,-2);twoP.leftMargin=dp(8);row.addView(two,twoP);
        add(card,row,-2,9);
        proximityStatus=label("Ölçüm bekleniyor",12,GRAY,false);add(card,proximityStatus,-2,7);
        row.setOnClickListener(v->retryScan());row.setContentDescription("2 metre hedef göstergesi. Yeniden ölçmek için dokunun.");
        refreshGauge();
    }
    private boolean scanPermitted(){
        return permitted()&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
            &&(Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED);
    }
    private void retryScan(){
        stopScan();stopAlarm();scanAttempted=false;scanFailed=false;scanExpired=false;
        if(!isSelectedBonded()){toast("Önce eşleşmiş bilgisayarı seçin.");refreshGauge();return;}
        startScanIfPossible(true);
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
            .setNegativeButton("Şimdi değil",null).show();
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void startScanIfPossible(boolean askPermission){
        if(!foreground||scanning||!isSelectedBonded()){refreshGauge();return;}
        if(!scanPermitted()){
            if(askPermission)requestScanPermission();
            refreshGauge();return;
        }
        if(scanAttempted)return;
        scanAttempted=true;scanFailed=false;scanExpired=false;tracker.reset();
        try{
            BluetoothAdapter a=adapter();if(a==null||!a.isEnabled())return;
            scanner=a.getBluetoothLeScanner();
            if(scanner==null||!BluetoothAdapter.checkBluetoothAddress(address)){scanFailed=true;refreshGauge();return;}
            final String target=address;
            final ScanCallback cb=new ScanCallback(){
                @Override public void onScanResult(int type,ScanResult result){
                    acceptScan(this,target,result);
                }
                @Override public void onBatchScanResults(List<ScanResult> results){
                    for(ScanResult result:results)acceptScan(this,target,result);
                }
                @Override public void onScanFailed(int error){
                    proximityHandler.post(()->{
                        if(scanCallback!=this)return;
                        stopScan();scanFailed=true;refreshGauge();
                    });
                }
            };
            scanCallback=cb;scanning=true;scanStarted=SystemClock.elapsedRealtime();
            ScanFilter filter=new ScanFilter.Builder().setDeviceAddress(target).build();
            ScanSettings settings=new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build();
            scanner.startScan(Collections.singletonList(filter),settings,cb);
        }catch(RuntimeException ex){stopScan();scanFailed=true;}
        refreshGauge();
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void acceptScan(ScanCallback source,String target,ScanResult result){
        try{if(result.getDevice()==null||!target.equalsIgnoreCase(result.getDevice().getAddress()))return;}
        catch(SecurityException e){return;}
        final int rssi=result.getRssi();
        proximityHandler.post(()->{
            if(!foreground||!scanning||scanCallback!=source||!address.equalsIgnoreCase(target))return;
            // Only the selected paired device's matching address is evaluated.
            if(tracker.observe(rssi,SystemClock.elapsedRealtime()))startAlarm();
            refreshGauge();
        });
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void stopScan(){
        BluetoothLeScanner old=scanner;ScanCallback cb=scanCallback;
        scanCallback=null;scanner=null;scanning=false;tracker.reset();
        if(old!=null&&cb!=null)try{old.stopScan(cb);}catch(RuntimeException ignored){}
    }
    private void startAlarm(){
        stopAlarm();
        try{tone=new ToneGenerator(AudioManager.STREAM_MUSIC,80);}
        catch(RuntimeException ignored){tone=null;return;}
        alarmEnd=SystemClock.elapsedRealtime()+2000;
        proximityHandler.post(alarmBeat);proximityHandler.postDelayed(alarmStop,2000);
    }
    private void stopAlarm(){
        proximityHandler.removeCallbacks(alarmBeat);proximityHandler.removeCallbacks(alarmStop);
        alarmEnd=0;
        ToneGenerator old=tone;tone=null;
        if(old!=null){try{old.stopTone();old.release();}catch(RuntimeException ignored){}}
    }
    private void refreshGauge(){
        if(proximityStatus==null)return;
        long now=SystemClock.elapsedRealtime();
        boolean live=tracker.hasSignal(now);
        if(!live)tracker.expire(now);
        int active=live?tracker.bin():-1;
        boolean blink=live&&tracker.isFar()&&((now/350)%2==0);
        for(int i=0;i<bars.length;i++){
            if(bars[i]==null)continue;
            int color=(i==3&&blink)?0xffffe4e6:BAR_COLORS[i];
            bars[i].setBackground(bg(color,2,i==active?0xff111827:0));
        }
        if(live){
            proximityStatus.setText(String.format(Locale.forLanguageTag("tr-TR"),"Yaklaşık sinyal mesafesi: %.1f m",tracker.metres()));
            proximityStatus.setTextColor(tracker.isFar()?0xffb91c1c:GRAY);
        }else{
            proximityStatus.setTextColor(GRAY);
            if(address.isEmpty())proximityStatus.setText("Bilgisayar seçilmedi");
            else if(!scanPermitted())proximityStatus.setText("Ölçüm izni için göstergeye dokunun");
            else if(scanExpired)proximityStatus.setText("Ölçüm sona erdi · tekrar ölçmek için dokunun");
            else if(scanFailed)proximityStatus.setText("BLE ölçümü kullanılamıyor · tekrar denemek için dokunun");
            else if(scanning)proximityStatus.setText("Bilgisayardan BLE sinyali bekleniyor");
            else proximityStatus.setText("Canlı ölçüm yok · Windows Dinamik Kilit bağımsız");
        }
    }

    @Override protected void onResume(){
        super.onResume();foreground=true;scanAttempted=false;scanExpired=false;scanFailed=false;
        if(resumeHidPairing){resumeHidPairing=false;beginHidPairing();}
        refresh.removeCallbacks(update);refresh.post(update);
        proximityHandler.removeCallbacks(proximityTick);proximityHandler.post(proximityTick);
        startScanIfPossible(false);
    }
    @Override protected void onPause(){
        foreground=false;refresh.removeCallbacks(update);proximityHandler.removeCallbacks(proximityTick);
        stopScan();stopAlarm();if(Build.VERSION.SDK_INT>=28&&hidLock!=null)hidLock.cancelPending();super.onPause();
    }
    @Override protected void onStop(){closeHid();super.onStop();}
    @Override protected void onDestroy(){stopScan();stopAlarm();closeHid();super.onDestroy();}
    private BluetoothAdapter adapter(){BluetoothManager m=getSystemService(BluetoothManager.class);return m==null?null:m.getAdapter();}
    private boolean permitted(){return Build.VERSION.SDK_INT<31||checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;}
    private void openBluetoothSettings(){
        try{startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));}
        catch(Exception e){toast("Telefonun Bluetooth ayarlarını elle açın.");}
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void chooseDevice(){
        if(!permitted()){
            if(Build.VERSION.SDK_INT>=31)requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},5);
            return;
        }
        BluetoothAdapter a=adapter();
        if(a==null){toast("Bu telefonda Bluetooth bulunamadı.");return;}
        try{
            if(!a.isEnabled()){openBluetoothSettings();return;}
            ArrayList<BluetoothDevice> devices=new ArrayList<>(a.getBondedDevices());
            devices.sort(Comparator.comparing(d->String.valueOf(d.getName())));
            if(devices.isEmpty()){
                new AlertDialog.Builder(this).setTitle("Önce eşleştirin")
                    .setMessage("Windows ve telefonun Bluetooth ayarlarından cihazları eşleştirin, sonra tekrar deneyin.")
                    .setPositiveButton("Bluetooth ayarları",(d,w)->openBluetoothSettings())
                    .setNegativeButton("Kapat",null).show();return;
            }
            String[] items=new String[devices.size()+1];
            for(int i=0;i<devices.size();i++){
                BluetoothDevice d=devices.get(i);String dn=d.getName();
                items[i]=(dn==null?"Bluetooth cihazı":dn)+"\n"+d.getAddress();
            }
            items[devices.size()]="Yeni cihaz eşleştir";
            new AlertDialog.Builder(this).setTitle("Eşleşmiş Windows bilgisayarını seçin").setItems(items,(dialog,i)->{
                if(i==devices.size()){openBluetoothSettings();return;}
                try{
                    BluetoothDevice device=devices.get(i);
                    if(!device.getAddress().equalsIgnoreCase(address))closeHid();
                    stopScan();stopAlarm();scanAttempted=false;scanFailed=false;scanExpired=false;
                    address=device.getAddress();String n=device.getName();name=n==null?address:n;
                    save();render();startScanIfPossible(true);
                }catch(SecurityException e){toast("Bluetooth izni gerekli.");}
            }).setNegativeButton("İptal",null).show();
        }catch(SecurityException e){toast("Bluetooth izni gerekli.");}
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==5){
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)chooseDevice();
            else toast("Eşleşmiş bilgisayarları görmek için Bluetooth izni gerekir.");
            render();
        }else if(requestCode==8){
            scanAttempted=false;scanFailed=false;scanExpired=false;
            startScanIfPossible(false);refreshGauge();
        }else if(requestCode==9){
            if(hidPairPermissions())beginHidPairing();else toast("Klavye eşleştirmesi için Bluetooth izni gerekir.");
        }
    }

    private void save(){
        getPreferences(0).edit().putString("address",address).putString("name",name).remove("native_lock_reported_enabled").apply();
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
        BluetoothAdapter a=adapter();boolean paired=false;
        if(a==null){status.setText("Bluetooth desteklenmiyor");status.setTextColor(INK);}
        else if(!permitted()){status.setText("Bluetooth izni gerekli");status.setTextColor(INK);}
        else {
            try{
                if(!a.isEnabled()){status.setText("Bluetooth kapalı");status.setTextColor(INK);}
                else {
                    paired=isSelectedBonded();
                    if(paired){status.setText("Bilgisayar eşleştirilmiş");status.setTextColor(GREEN);}
                    else {status.setText("Bluetooth açık • bilgisayar seçin");status.setTextColor(INK);}
                }
            }catch(SecurityException e){status.setText("Bluetooth izni gerekli");status.setTextColor(INK);}
        }
        selected.setText(name.isEmpty()?"Bilgisayar seçilmedi":name+(paired?" • eşleşmiş":" • eşleşme doğrulanmadı"));
        if(!paired&&scanning){stopScan();stopAlarm();}
        if(paired&&!scanning&&!scanAttempted)startScanIfPossible(false);
        refreshGauge();
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
