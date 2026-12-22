package com.olgun.pcyakinlik;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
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
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.Comparator;

public class MainActivity extends Activity {
    private static final int BLUE=0xff0284c7, INK=0xff172334, GRAY=0xff667085,
        BG=0xfff8fafc, GREEN=0xff15803d, LINE=0xffdce4ed;
    private TextView status, selected, windowsStatus;
    private Button confirm;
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

        LinearLayout guide=panel();add(body,guide,-2,13);
        TextView guideHeading=label("Windows 10 / 11 kurulumu",16,INK,true);guideHeading.setGravity(Gravity.START);add(guide,guideHeading,-2,0);
        step(guide,"1","Telefonu eşleştirin","Windows Ayarları → Bluetooth ve cihazlar → Cihaz ekle → Bluetooth. Telefonu seçin.",13);
        step(guide,"2","Dinamik Kilit’i açın","Windows Ayarları → Hesaplar → Oturum açma seçenekleri → Dinamik kilit. Uzaklaştığınızda cihazın otomatik kilitlenmesine izin verin.",13);
        step(guide,"3","Kilitlemeyi deneyin","Windows oturumu boşta iken telefonla Bluetooth menzilinden uzaklaşın. Windows’un kilitlendiğini kontrol edin.",13);
        windowsStatus=label("",13,GRAY,false);add(guide,windowsStatus,-2,14);
        confirm=button("Windows'ta etkinleştirdim",0xffe0f2fe,0xff0369a1);add(guide,confirm,-2,8);
        confirm.setOnClickListener(v->confirmWindowsSetting());

        TextView note=label("Kilidi Windows yönetir. APK kapalıyken de Dinamik Kilit çalışabilir. Mesafe ve gecikme Windows’a bağlıdır; kesin 1 metre eşiği ve anlık kilit garanti edilemez. Uzaklaşırken Windows + L en güvenli yöntemdir.",13,GRAY,false);
        note.setGravity(Gravity.START);note.setPadding(dp(10),dp(4),dp(10),dp(4));add(body,note,-2,12);
        TextView sig=label("Muhammed Yusuf OLGUN",13,0xffa1a1aa,false);sig.setMinHeight(dp(30));add(root,sig,-2,0);
        setContentView(root);render();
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
                    save();render();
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
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
