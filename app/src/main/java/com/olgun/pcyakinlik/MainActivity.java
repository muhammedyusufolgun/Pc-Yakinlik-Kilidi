package com.olgun.pcyakinlik;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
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
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.Comparator;

public class MainActivity extends Activity {
    private static final int BLUE=0xff0284c7, INK=0xff172334, GRAY=0xff667085,
        BG=0xfff8fafc, GREEN=0xff15803d, LINE=0xffdce4ed;
    private TextView status, selected, windowsStatus;
    private Button confirm;
    private final Button[] distanceButtons=new Button[3];
    private static final int[] DISTANCES={1,3,5};
    private TextView deltaLabel, distanceStatus;
    private Button confirmDistance;
    private int targetMeters=1, signalDelta=DistancePolicy.DEFAULT_DELTA;
    private String address="", name="";
    private boolean reportedEnabled;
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
        reportedEnabled=getPreferences(0).getBoolean("native_lock_reported_enabled",false);
        loadDistanceProfile();

        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(18),dp(10),dp(18),dp(8));root.setBackgroundColor(BG);
        TextView heading=label("PC Yakınlık Kilidi",22,Color.WHITE,true);heading.setBackground(bg(BLUE,16,0));
        heading.setMinHeight(dp(58));heading.setPadding(dp(10),dp(10),dp(10),dp(10));add(root,heading,-2,0);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(0,dp(16),0,dp(12));scroll.addView(body);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_lock);logo.setContentDescription(null);
        LinearLayout.LayoutParams image=new LinearLayout.LayoutParams(dp(60),dp(60));image.gravity=Gravity.CENTER_HORIZONTAL;body.addView(logo,image);
        add(body,label("Windows Dinamik Kilit",20,INK,true),-2,9);
        add(body,label("Bilgisayara ek yazılım kurulmaz",13,GREEN,true),-2,4);

        LinearLayout device=panel();add(body,device,-2,15);
        status=label("Bluetooth kontrol ediliyor",16,INK,true);add(device,status,-2,0);
        selected=label("Bilgisayar seçilmedi",14,GRAY,false);add(device,selected,-2,5);
        Button pair=button("Bluetooth Eşleştirme",0xffe0f2fe,0xff0369a1);add(device,pair,-2,14);
        pair.setOnClickListener(v->openBluetoothSettings());
        Button select=button("Eşleşmiş Bilgisayarı Seç",BLUE,Color.WHITE);add(device,select,-2,8);
        select.setOnClickListener(v->chooseDevice());

        buildDistancePanel(body);

        LinearLayout guide=panel();add(body,guide,-2,13);
        TextView guideHeading=label("Windows 10 / 11 kurulumu",16,INK,true);guideHeading.setGravity(Gravity.START);add(guide,guideHeading,-2,0);
        step(guide,"1","Telefonu eşleştirin","Windows Ayarları → Bluetooth ve cihazlar → Cihaz ekle → Bluetooth. Telefonu seçin.",13);
        step(guide,"2","Dinamik Kilit’i açın","Windows Ayarları → Hesaplar → Oturum açma seçenekleri → Dinamik kilit. Uzaklaştığınızda cihazın otomatik kilitlenmesine izin verin.",13);
        step(guide,"3","Kilitlemeyi deneyin","Windows oturumu boşta iken telefonla Bluetooth menzilinden uzaklaşın. Windows’un kilitlendiğini kontrol edin.",13);
        windowsStatus=label("",13,GRAY,false);add(guide,windowsStatus,-2,14);
        confirm=button("Windows'ta etkinleştirdim",0xffe0f2fe,0xff0369a1);add(guide,confirm,-2,8);
        confirm.setOnClickListener(v->confirmWindowsSetting());

        TextView note=label("Kilidi Windows yönetir. APK kapalıyken de Dinamik Kilit çalışabilir. Mesafe ve gecikme Windows’a bağlıdır. 1, 3 ve 5 m seçimleri kalibrasyon hedefleridir; kesin metre veya anlık kilit garanti edilemez. Uzaklaşırken Windows + L en güvenli yöntemdir.",13,GRAY,false);
        note.setGravity(Gravity.START);note.setPadding(dp(10),dp(4),dp(10),dp(4));add(body,note,-2,12);
        TextView sig=label("Muhammed Yusuf OLGUN",13,0xffa1a1aa,false);sig.setMinHeight(dp(30));add(root,sig,-2,0);
        setContentView(root);render();
    }

    private String profileKey(String suffix){
        return "distance_"+(address.isEmpty()?"unselected":address)+"_"+suffix;
    }
    private SharedPreferences prefs(){return getPreferences(0);}
    private void loadDistanceProfile(){
        targetMeters=DistancePolicy.target(prefs().getInt(profileKey("target"),1));
        signalDelta=DistancePolicy.clamp(prefs().getInt(profileKey("delta_"+targetMeters),DistancePolicy.DEFAULT_DELTA));
    }
    private void selectDistance(int meters){
        targetMeters=DistancePolicy.target(meters);
        prefs().edit().putInt(profileKey("target"),targetMeters).apply();
        signalDelta=DistancePolicy.clamp(prefs().getInt(profileKey("delta_"+targetMeters),DistancePolicy.DEFAULT_DELTA));
        refreshDistancePanel();
    }
    private void setDelta(int delta){
        signalDelta=DistancePolicy.clamp(delta);
        prefs().edit().putInt(profileKey("delta_"+targetMeters),signalDelta).apply();
        refreshDistancePanel();
    }
    private LinearLayout buttonRow(){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);return row;
    }
    private void rowButton(LinearLayout row,Button b,int leftMargin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(leftMargin);
        b.setMinHeight(dp(52));b.setPadding(dp(6),dp(7),dp(6),dp(7));b.setTextSize(13);row.addView(b,p);
    }
    private void buildDistancePanel(LinearLayout body){
        LinearLayout card=panel();add(body,card,-2,13);
        TextView h=label("Kilitleme Mesafesi",18,INK,true);h.setGravity(Gravity.START);add(card,h,-2,0);
        TextView sub=label("Yaklaşık kalibrasyon hedefi • Windows Grup İlkesi",13,GRAY,false);sub.setGravity(Gravity.START);add(card,sub,-2,4);

        LinearLayout choices=buttonRow();
        for(int i=0;i<DISTANCES.length;i++){
            final int meters=DISTANCES[i];
            Button b=button(meters+" m",0xffe0f2fe,0xff0369a1);
            distanceButtons[i]=b;rowButton(choices,b,i==0?0:8);b.setOnClickListener(v->selectDistance(meters));
        }
        add(card,choices,-2,12);
        deltaLabel=label("",14,INK,true);add(card,deltaLabel,-2,13);

        LinearLayout adjusts=buttonRow();
        Button early=button("Daha erken kilitle",0xffe0f2fe,0xff0369a1);
        Button late=button("Daha geç kilitle",0xffe0f2fe,0xff0369a1);
        rowButton(adjusts,early,0);rowButton(adjusts,late,8);add(card,adjusts,-2,8);
        early.setOnClickListener(v->setDelta(DistancePolicy.earlier(signalDelta)));
        late.setOnClickListener(v->setDelta(DistancePolicy.later(signalDelta)));

        Button reset=button("Varsayılan hassasiyet (-10)",0xfff1f5f9,INK);add(card,reset,-2,7);
        reset.setOnClickListener(v->setDelta(DistancePolicy.DEFAULT_DELTA));

        TextView calibration=label("Her mesafe için Windows varsayılanından başlayın. Hedef mesafede test edin; çok erken kilitleniyorsa daha geç, geç kilitleniyorsa daha erken seçin. Her değişiklikten sonra kuralı Windows'a uygulayın.",13,GRAY,false);
        calibration.setGravity(Gravity.START);add(card,calibration,-2,10);

        Button guide=button("Windows'ta mesafe kuralını uygula",BLUE,Color.WHITE);add(card,guide,-2,12);
        guide.setOnClickListener(v->showDistanceInstructions());
        LinearLayout export=buttonRow();
        Button copy=button("XML kopyala",0xffe0f2fe,0xff0369a1);
        Button share=button("Kuralı paylaş",0xffe0f2fe,0xff0369a1);
        rowButton(export,copy,0);rowButton(export,share,8);add(card,export,-2,8);
        copy.setOnClickListener(v->copyRule());share.setOnClickListener(v->shareRule());

        distanceStatus=label("",13,GRAY,false);add(card,distanceStatus,-2,12);
        confirmDistance=button("Windows'ta uyguladım ve test ettim",0xfff1f5f9,INK);add(card,confirmDistance,-2,8);
        confirmDistance.setOnClickListener(v->recordDistanceTest());
        refreshDistancePanel();
    }

    private void refreshDistancePanel(){
        if(deltaLabel==null)return;
        for(int i=0;i<DISTANCES.length;i++){
            Button b=distanceButtons[i];boolean active=DISTANCES[i]==targetMeters;
            b.setBackground(bg(active?BLUE:0xffe0f2fe,12,0));
            b.setTextColor(active?Color.WHITE:0xff0369a1);
            b.setSelected(active);
        }
        deltaLabel.setText("Hedef: "+targetMeters+" m  •  RSSI değişim eşiği: "+signalDelta);
        int appliedTarget=prefs().getInt(profileKey("tested_target"),0);
        int appliedDelta=prefs().getInt(profileKey("tested_delta"),DistancePolicy.DEFAULT_DELTA);
        if(appliedTarget==targetMeters && appliedDelta==signalDelta){
            distanceStatus.setText("Bu hedef için kullanıcı test onayı var. Windows'tan doğrulanmadı.");
        }else if(appliedTarget!=0){
            distanceStatus.setText("Son kullanıcı test onayı: "+appliedTarget+" m / RSSI "+appliedDelta+". Bu seçimi Windows'ta ayrıca uygulayın.");
        }else{
            distanceStatus.setText("Henüz test onayı yok. Telefon seçimi Windows ayarını otomatik değiştirmez.");
        }
    }
    private String rule(){return DistancePolicy.xml(signalDelta);}
    private String windowsInstructions(){
        return "Hedef: "+targetMeters+" m (yaklaşık)\nRSSI değişim eşiği: "+signalDelta+"\n\n"
            +"1. Grup İlkesi düzenleyicisini destekleyen Windows sürümünde yönetici yetkisiyle gpedit.msc açın. Kurumsal bilgisayarda BT yöneticinize başvurun.\n\n"
            +"2. Bilgisayar Yapılandırması → Yönetim Şablonları → Windows Bileşenleri → İş için Windows Hello (Windows Hello for Business) → Configure dynamic lock factors (Dinamik kilit faktörlerini yapılandır) ilkesini açın.\n\n"
            +"3. İlkeyi etkinleştirin ve sinyal kuralı alanına aşağıdaki XML'i girin. Kaydedin, Windows ilkesinin uygulanmasını sağlayın ve Dinamik Kilit'i açın.\n\n"
            +rule()+"\n\n"
            +"4. Eşleştirilmiş telefonla oturum boşta iken hedef mesafede ve biraz ilerisinde test edin. Çok yakınken kilitlenirse daha geç, geç kilitlenirse daha erken ayarlayın. Yeni kuralı tekrar uygulayın.\n\n"
            +"Windows Home'da Grup İlkesi düzenleyicisi bulunmayabilir. Kurum ilkelerini değiştirmeyin. Kesin metre ve anlık kilit garantisi yoktur. Ayrılırken Windows + L kullanın.\n\n"
            +"Microsoft: https://learn.microsoft.com/windows/security/identity-protection/hello-for-business/hello-feature-dynamic-lock";
    }
    private void showDistanceInstructions(){
        new AlertDialog.Builder(this).setTitle(targetMeters+" m hedefi: Windows ayarı")
            .setMessage(windowsInstructions())
            .setPositiveButton("XML kopyala",(d,w)->copyRule())
            .setNeutralButton("Paylaş",(d,w)->shareRule())
            .setNegativeButton("Kapat",null).show();
    }
    private void copyRule(){
        ClipboardManager manager=getSystemService(ClipboardManager.class);
        if(manager==null){toast("Pano açılamadı.");return;}
        manager.setPrimaryClip(ClipData.newPlainText("Dinamik Kilit XML",rule()));
        toast("XML kuralı kopyalandı. Windows Grup İlkesi'ne elle uygulayın.");
    }
    private void shareRule(){
        Intent send=new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");send.putExtra(Intent.EXTRA_SUBJECT,"PC Yakınlık Kilidi - "+targetMeters+" m");
        send.putExtra(Intent.EXTRA_TEXT,windowsInstructions());
        try{startActivity(Intent.createChooser(send,"Windows kuralını paylaş"));}
        catch(Exception e){toast("Paylaşım uygulaması bulunamadı.");}
    }
    private void recordDistanceTest(){
        if(!isSelectedBonded()){toast("Önce eşleşmiş bilgisayarı seçin.");return;}
        final int meters=targetMeters, delta=signalDelta;
        new AlertDialog.Builder(this).setTitle("Mesafe test onayı")
            .setMessage("Windows'ta "+meters+" m hedefinin RSSI "+delta+" kuralını elle uyguladınız ve gerçek mesafe testini yaptınız mı? Bu yalnızca sizin test beyanınızdır.")
            .setPositiveButton("Uyguladım ve test ettim",(d,w)->{
                prefs().edit().putInt(profileKey("tested_target"),meters)
                    .putInt(profileKey("tested_delta"),delta).apply();
                refreshDistancePanel();
            }).setNegativeButton("İptal",null).show();
    }

    @Override protected void onResume(){super.onResume();refresh.removeCallbacks(update);refresh.post(update);}
    @Override protected void onPause(){refresh.removeCallbacks(update);super.onPause();}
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
                    if(!device.getAddress().equalsIgnoreCase(address))reportedEnabled=false;
                    address=device.getAddress();String n=device.getName();name=n==null?address:n;
                    save();loadDistanceProfile();refreshDistancePanel();render();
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
        }
    }

    private void save(){
        getPreferences(0).edit().putString("address",address).putString("name",name)
            .putBoolean("native_lock_reported_enabled",reportedEnabled).apply();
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
    private void confirmWindowsSetting(){
        if(reportedEnabled){
            reportedEnabled=false;save();render();return;
        }
        if(!isSelectedBonded()){toast("Önce eşleşmiş bilgisayarı seçin.");return;}
        new AlertDialog.Builder(this).setTitle("Windows Dinamik Kilit")
            .setMessage("Bu onay Windows ayarını değiştirmez. Bilgisayarda Dinamik Kilit'i etkinleştirdiğinizi bildirir. Ayarı Windows üzerinden kontrol ettiniz mi?")
            .setPositiveButton("Evet, etkinleştirdim",(d,w)->{reportedEnabled=true;save();render();})
            .setNegativeButton("İptal",null).show();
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
        windowsStatus.setText(reportedEnabled?"Dinamik Kilit: kullanıcı onayı var (Windows'tan doğrulanmadı)":"Dinamik Kilit: Windows ayarı henüz onaylanmadı");
        windowsStatus.setTextColor(GRAY);
        confirm.setText(reportedEnabled?"Kurulum onayını kaldır":"Windows'ta etkinleştirdim");
        confirm.setEnabled(paired||reportedEnabled);
        confirm.setAlpha(confirm.isEnabled()?1f:.55f);
        if(confirmDistance!=null){confirmDistance.setEnabled(paired);confirmDistance.setAlpha(paired?1f:.55f);}
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
