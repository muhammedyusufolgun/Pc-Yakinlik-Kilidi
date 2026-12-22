package com.olgun.pcyakinlik;

import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private static final int BLUE=0xff0284c7, INK=0xff172334, GRAY=0xff667085, BG=0xfff8fafc;
    private TextView status, selected, toggleLabel;
    private Button start;
    private final Handler refresh=new Handler(Looper.getMainLooper());
    private String address="", name="";
    private final Runnable update=new Runnable(){public void run(){render(); refresh.postDelayed(this,500);}};
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color,int radius,int line){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));
        if(line!=0)g.setStroke(dp(1),line);return g;
    }
    private TextView label(String value,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(sp);t.setTextColor(color);
        t.setGravity(Gravity.CENTER);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private void add(LinearLayout l,View v,int h,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,h<0?h:dp(h));p.topMargin=dp(margin);l.addView(v,p);}
    private Button button(String s,int color,int fg){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(fg);b.setTextSize(15);b.setBackground(bg(color,12,0));return b;}
    @Override public void onCreate(Bundle state){super.onCreate(state);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        address=getPreferences(0).getString("address","");name=getPreferences(0).getString("name","");
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(18),dp(10),dp(18),dp(10));root.setBackgroundColor(BG);
        TextView heading=label("PC Yakınlık Kilidi",22,Color.WHITE,true);heading.setBackground(bg(BLUE,16,0));add(root,heading,58,0);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout.LayoutParams sc=new LinearLayout.LayoutParams(-1,0,1);root.addView(scroll,sc);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(0,dp(22),0,dp(16));scroll.addView(body);
        ImageView icon=new ImageView(this);icon.setImageResource(com.olgun.pcyakinlik.R.drawable.ic_lock);
        LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(78),dp(78));ip.gravity=Gravity.CENTER_HORIZONTAL;body.addView(icon,ip);
        status=label("Koruma kapalı",17,INK,true);add(body,status,-2,14);
        selected=label("Bilgisayar seçilmedi",14,GRAY,false);add(body,selected,-2,8);
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(18),dp(15),dp(18),dp(15));card.setBackground(bg(Color.WHITE,14,0xffdce4ed));add(body,card,-2,22);
        TextView range=label("1 metre",36,BLUE,true);add(card,range,-2,0);
        add(card,label("Yaklaşık kilitleme eşiği",14,GRAY,false),-2,2);
        TextView detail=label("Windows yardımcısında telefonu 1 metre uzakta tutarak kalibre edin. Sinyal engellerden etkilenebilir.",14,GRAY,false);detail.setPadding(dp(4),0,dp(4),0);add(card,detail,-2,13);
        View line=new View(this);line.setBackgroundColor(0xffe5e7eb);add(card,line,1,15);
        toggleLabel=label("Bluetooth koruması kapalı",15,INK,true);add(card,toggleLabel,-2,14);
        Button choose=button("Bilgisayar Eşleştir / Seç",0xffe0f2fe,0xff0369a1);add(body,choose,50,18);choose.setOnClickListener(v->chooseDevice());
        start=button("Korumayı Başlat",BLUE,Color.WHITE);add(body,start,52,10);start.setOnClickListener(v->toggle());
        add(body,label("Windows yardımcısı açık ve kalibre edilmiş olmalıdır. Oturum yalnızca kilitlenir; otomatik açılmaz.",13,GRAY,false),-2,15);
        add(root,label("Muhammed Yusuf OLGUN",13,0xffa1a1aa,false),30,0);setContentView(root);render();
    }
    @Override protected void onResume(){super.onResume();refresh.removeCallbacks(update);refresh.post(update);}
    @Override protected void onPause(){super.onPause();refresh.removeCallbacks(update);}
    private boolean permissions(){if(Build.VERSION.SDK_INT>=31 && (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED || checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)!=PackageManager.PERMISSION_GRANTED)){
        requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},5);return false;}return true;}
    private BluetoothAdapter adapter(){BluetoothManager m=getSystemService(BluetoothManager.class);return m==null?null:m.getAdapter();}
    @android.annotation.SuppressLint("MissingPermission")
    private void chooseDevice(){
        if(MonitorService.running){toast("Bilgisayar değiştirmek için önce korumayı durdurun.");return;}
        if(!permissions())return;
        BluetoothAdapter a=adapter();if(a==null){toast("Bluetooth bulunamadı.");return;}
        if(!a.isEnabled()){startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));return;}
        ArrayList<BluetoothDevice> devices=new ArrayList<>(a.getBondedDevices());
        devices.sort(Comparator.comparing(d->String.valueOf(d.getName())));
        String[] items=new String[devices.size()+1];
        for(int i=0;i<devices.size();i++)items[i]=(devices.get(i).getName()==null?"Bluetooth cihazı":devices.get(i).getName())+"\n"+devices.get(i).getAddress();
        items[devices.size()]="Bluetooth eşleştirme ayarlarını aç";
        new AlertDialog.Builder(this).setTitle("Eşleştirilmiş Windows bilgisayarı").setItems(items,(d,i)->{
            if(i==devices.size()){startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));return;}
            BluetoothDevice device=devices.get(i);address=device.getAddress();name=device.getName()==null?address:device.getName();
            getPreferences(0).edit().putString("address",address).putString("name",name).apply();render();
        }).setNegativeButton("İptal",null).show();
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void toggle(){
        if(MonitorService.running){stopService(new Intent(this,MonitorService.class));return;}
        if(!permissions())return;
        if(address.isEmpty()){chooseDevice();return;}
        BluetoothAdapter a=adapter();if(a==null||!a.isEnabled()){toast("Bluetooth'u açın.");return;}
        if(!a.isMultipleAdvertisementSupported()){toast("Telefon BLE reklam yayınını desteklemiyor.");return;}
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},6);
        try{startForegroundService(new Intent(this,MonitorService.class).putExtra("address",address));}
        catch(Exception e){toast("Koruma başlatılamadı: "+e.getClass().getSimpleName());}
    }
    private void render(){
        if(status==null)return;
        selected.setText(name.isEmpty()?"Bilgisayar seçilmedi":name);
        status.setText(MonitorService.status);
        status.setTextColor(MonitorService.connected?0xff15803d:INK);
        start.setText(MonitorService.running?"Korumayı Durdur":"Korumayı Başlat");
        start.setBackground(bg(MonitorService.running?0xff475569:BLUE,12,0));
        toggleLabel.setText(MonitorService.running?"Bluetooth hizmeti etkin":"Bluetooth koruması kapalı");
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
