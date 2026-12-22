using System.Runtime.InteropServices;
using Windows.Devices.Bluetooth;
using Windows.Devices.Bluetooth.Advertisement;
using Windows.Devices.Bluetooth.Rfcomm;
using Windows.Devices.Enumeration;
using Windows.Networking.Sockets;
using Windows.Storage.Streams;

namespace PcYakinlikKilidi;
internal static class Program
{
    [STAThread] static void Main()
    {
        ApplicationConfiguration.Initialize();
        Application.Run(new GuardForm());
    }
}
internal sealed class GuardForm : Form
{
    private static readonly RfcommServiceId ServiceId = RfcommServiceId.FromUuid(Guid.Parse("28371db4-6ea8-4cdd-a87e-82b39382bfb7"));
    private static readonly byte[] AdvUuid = Convert.FromHexString("903BFBFB464E28B1714E4CC5771E2682");
    private readonly ComboBox phones=new(){DropDownStyle=ComboBoxStyle.DropDownList,Dock=DockStyle.Fill};
    private readonly Button scan = new(){Text="Eşleşmiş cihazları yenile",Dock=DockStyle.Fill};
    private readonly Button connect=new(){Text="Telefona bağlan",Dock=DockStyle.Fill};
    private readonly Button calibrate=new(){Text="1 metre kalibrasyonu",Dock=DockStyle.Fill,Enabled=false};
    private readonly Button enable=new(){Text="Korumayı etkinleştir",Dock=DockStyle.Fill,Enabled=false};
    private readonly Label status=new(){Text="Telefon seçin",Dock=DockStyle.Fill,TextAlign=ContentAlignment.MiddleCenter,Font=new Font("Segoe UI",12,FontStyle.Bold)};
    private readonly Label rssi=new(){Text="Sinyal: —",Dock=DockStyle.Fill,TextAlign=ContentAlignment.MiddleCenter};
    private readonly Label message=new(){Text="Telefonu Windows Bluetooth ayarlarından eşleştirin. Android uygulamasında bu bilgisayarı seçerek korumayı başlatın.",Dock=DockStyle.Fill,TextAlign=ContentAlignment.MiddleCenter};
    private readonly System.Windows.Forms.Timer timer=new(){Interval=400};
    private readonly BluetoothLEAdvertisementWatcher watcher=new(){ScanningMode=BluetoothLEScanningMode.Active};
    private readonly object gate=new();
    private readonly List<(DateTime Time,short Db)> samples=new();
    private byte[]? token;
    private CancellationTokenSource? cancellation;
    private bool phoneConnected, protection, armed, closing;
    private DateTime? nearSince, farSince, calibrationStart;
    private int? threshold;
    private string connectionStatus="Telefon seçin";
    private DateTime lastLock=DateTime.MinValue;
    private bool lockError;
    private sealed record Phone(string Name,string Id){public override string ToString()=>Name;}
    [DllImport("user32.dll",SetLastError=true)] [return:MarshalAs(UnmanagedType.Bool)] private static extern bool LockWorkStation();

    public GuardForm()
    {
        Text="PC Yakınlık Kilidi";ClientSize=new Size(460,490);MinimumSize=new Size(420,520);
        BackColor=Color.FromArgb(248,250,252);Font=new Font("Segoe UI",10);
        var p=new TableLayoutPanel{Dock=DockStyle.Fill,Padding=new Padding(18),ColumnCount=1,RowCount=10};
        var title=new Label{Text="PC Yakınlık Kilidi",Font=new Font("Segoe UI",20,FontStyle.Bold),ForeColor=Color.White,BackColor=Color.FromArgb(2,132,199),Dock=DockStyle.Fill,TextAlign=ContentAlignment.MiddleCenter};
        var sig=new Label{Text="Muhammed Yusuf OLGUN",ForeColor=Color.FromArgb(161,161,170),Dock=DockStyle.Fill,TextAlign=ContentAlignment.MiddleCenter};
        Control[] rows={title,status,rssi,phones,scan,connect,calibrate,enable,message,sig};
        int[] heights={56,42,32,35,38,40,40,40,0,24};
        for(int i=0;i<rows.Length;i++){p.RowStyles.Add(heights[i]==0?new RowStyle(SizeType.Percent,100):new RowStyle(SizeType.Absolute,heights[i]));p.Controls.Add(rows[i],0,i);}
        Controls.Add(p);
        watcher.Received+=OnAdvertisement;
        watcher.Stopped+=(_,_)=>{lock(gate){samples.Clear();}};
        scan.Click+=async (_,_)=>await ScanPhones();
        connect.Click+=(_,_)=>{if(cancellation!=null)StopConnection();else if(phones.SelectedItem is Phone phone)StartConnection(phone);};
        calibrate.Click+=(_,_)=>{if(protection||!phoneConnected)return; calibrationStart=DateTime.UtcNow;lock(gate)samples.Clear();message.Text="Telefonu bilgisayardan tam 1 metre uzakta tutun. 8 saniye ölçüm yapılıyor…";calibrate.Enabled=false;};
        enable.Click+=(_,_)=>{if(protection){protection=false;armed=false;nearSince=farSince=null;message.Text="Koruma kapalı.";}
            else if(threshold.HasValue&&phoneConnected){protection=true;armed=false;nearSince=farSince=null;lockError=false;message.Text="Telefon eşikten daha yakında olunca koruma hazır olur. Uzaklaşırsa Windows kilitlenir.";}}; 
        timer.Tick+=(_,_)=>Tick();timer.Start();
        Shown+=async (_,_)=>await ScanPhones();
        FormClosing+=(_,e)=>{if(!closing&&protection&&MessageBox.Show("Kapatırsanız otomatik kilitleme devre dışı kalacak. Kapatılsın mı?","PC Yakınlık Kilidi",MessageBoxButtons.YesNo,MessageBoxIcon.Warning)!=DialogResult.Yes){e.Cancel=true;return;}closing=true;StopConnection();timer.Stop();};
    }

    private async Task ScanPhones()
    {
        scan.Enabled=false;
        try{
            var list=await DeviceInformation.FindAllAsync(BluetoothDevice.GetDeviceSelectorFromPairingState(true));
            phones.Items.Clear();
            foreach(var d in list)phones.Items.Add(new Phone(string.IsNullOrWhiteSpace(d.Name)?d.Id:d.Name,d.Id));
            if(phones.Items.Count>0)phones.SelectedIndex=0;
            message.Text=phones.Items.Count==0?"Windows ayarlarından telefonu Bluetooth ile eşleştirin.":"Android uygulamasını başlatın ve eşleşmiş telefonunuzu seçin.";
        }catch(Exception ex){message.Text="Bluetooth cihazları okunamadı: "+ex.Message;}
        finally{scan.Enabled=cancellation==null;}
    }
    private void StartConnection(Phone phone)
    {
        threshold=null; calibrationStart=null; protection=armed=false;nearSince=farSince=null;
        try{watcher.Start();}catch(Exception ex){message.Text="BLE tarama başlatılamadı: "+ex.Message;return;}
        cancellation=new CancellationTokenSource();phones.Enabled=scan.Enabled=false;connect.Text="Bağlantıyı kes";_ = ConnectionLoop(phone,cancellation.Token);
    }
    private void StopConnection()
    {
        protection=armed=phoneConnected=false;threshold=null;calibrationStart=nearSince=farSince=null;
        cancellation?.Cancel();cancellation?.Dispose();cancellation=null;
        try{watcher.Stop();}catch{}
        lock(gate){token=null;samples.Clear();}
        if(!closing){connectionStatus="Bağlantı kapalı";connect.Text="Telefona bağlan";phones.Enabled=scan.Enabled=true;message.Text="Koruma kapalı.";}
    }
    private async Task ConnectionLoop(Phone phone,CancellationToken ct)
    {
        while(!ct.IsCancellationRequested){
            try{
                connectionStatus="Telefona bağlanıyor…";
                using var attempt=CancellationTokenSource.CreateLinkedTokenSource(ct);attempt.CancelAfter(TimeSpan.FromSeconds(18));
                using var device=await BluetoothDevice.FromIdAsync(phone.Id).AsTask(attempt.Token);
                if(device==null||!device.DeviceInformation.Pairing.IsPaired)throw new IOException("Telefon eşleşmiş değil");
                var services=await device.GetRfcommServicesForIdAsync(ServiceId,BluetoothCacheMode.Uncached).AsTask(attempt.Token);
                if(services.Error!=BluetoothError.Success||services.Services.Count==0)throw new IOException("Android koruması başlatılmamış");
                using var service=services.Services[0];
                using var socket=new StreamSocket();
                await socket.ConnectAsync(service.ConnectionHostName,service.ConnectionServiceName,SocketProtectionLevel.BluetoothEncryptionWithAuthentication).AsTask(attempt.Token);
                using var reader=new DataReader(socket.InputStream);
                using var writer=new DataWriter(socket.OutputStream);
                if(await reader.LoadAsync(8).AsTask(attempt.Token)!=8)throw new IOException("Geçersiz oturum");
                var key=new byte[8];reader.ReadBytes(key);ct.ThrowIfCancellationRequested();
                lock(gate){token=key;samples.Clear();}
                phoneConnected=true;connectionStatus="Telefon bağlı";
                while(!ct.IsCancellationRequested){
                    using var ping=CancellationTokenSource.CreateLinkedTokenSource(ct);ping.CancelAfter(TimeSpan.FromSeconds(4));
                    byte code=(byte)(DateTime.UtcNow-lastLock<TimeSpan.FromSeconds(5)?76:protection&&armed?65:80);
                    writer.WriteByte(code);
                    await writer.StoreAsync().AsTask(ping.Token);
                    if(await reader.LoadAsync(1).AsTask(ping.Token)!=1||reader.ReadByte()!=code)throw new IOException("Telefon bağlantısı kesildi");
                    await Task.Delay(900,ct);
                }
            }catch(OperationCanceledException) when(ct.IsCancellationRequested){break;}
             catch(Exception ex){if(!ct.IsCancellationRequested)connectionStatus="Yeniden bağlanıyor: "+ex.Message;}
            finally{if(!ct.IsCancellationRequested){phoneConnected=false;lock(gate){token=null;samples.Clear();}}}
            if(ct.IsCancellationRequested)break;
            try{await Task.Delay(2000,ct);}catch(OperationCanceledException){break;}
        }
    }

    private void OnAdvertisement(BluetoothLEAdvertisementWatcher sender,BluetoothLEAdvertisementReceivedEventArgs e)
    {
        lock(gate){
            if(token==null)return;
            foreach(var section in e.Advertisement.DataSections){
                if(section.DataType!=0x21||section.Data.Length!=24)continue;
                using var reader=DataReader.FromBuffer(section.Data);
                var bytes=new byte[24];reader.ReadBytes(bytes);
                if(!bytes.AsSpan(0,16).SequenceEqual(AdvUuid)||!bytes.AsSpan(16,8).SequenceEqual(token))continue;
                DateTime now=DateTime.UtcNow;samples.Add((now,e.RawSignalStrengthInDBm));
                samples.RemoveAll(x=>now-x.Time>TimeSpan.FromSeconds(12));
                break;
            }
        }
    }
    private (int? db,int count) Signal(DateTime now,double seconds)
    {
        lock(gate){
            var values=samples.Where(x=>now-x.Time<=TimeSpan.FromSeconds(seconds)).Select(x=>(int)x.Db).OrderBy(x=>x).ToArray();
            return values.Length==0?(null,0):(values[values.Length/2],values.Length);
        }
    }
    private void Tick()
    {
        var now=DateTime.UtcNow;
        var (db,_)=Signal(now,2.5);
        rssi.Text=db.HasValue?$"Sinyal: {db} dBm": "Sinyal: alınamıyor";
        if(threshold.HasValue)rssi.Text+=$"   |   1 m eşiği: {threshold} dBm";
        if(calibrationStart.HasValue&&now-calibrationStart.Value>=TimeSpan.FromSeconds(8)){
            var (median,count)=Signal(now,8);
            calibrationStart=null;
            if(phoneConnected&&median.HasValue&&count>=8&&db.HasValue){threshold=median;message.Text="1 metre kalibrasyonu hazır. Telefonu daha yakına alın ve korumayı etkinleştirin.";}
            else {threshold=null;message.Text="Yetersiz BLE ölçümü. Telefon bağlantısını kontrol edip kalibrasyonu tekrar deneyin.";}
        }
        if(protection&&threshold.HasValue){
            bool near=phoneConnected&&db.HasValue&&db.Value>=threshold.Value;
            bool far=!phoneConnected||!db.HasValue||db.Value<threshold.Value;
            if(!armed){
                if(near){nearSince??=now;if(now-nearSince.Value>=TimeSpan.FromSeconds(2)){armed=true;nearSince=null;farSince=null;lockError=false;}}
                else nearSince=null;
            }else{
                if(far){farSince??=now;if(now-farSince.Value>=TimeSpan.FromSeconds(3)){
                    bool requested=LockWorkStation();lastLock=now;armed=false;farSince=null;nearSince=null;
                    lockError=!requested;message.Text=requested?"Windows kilit isteği gönderildi. Yakınlaşınca koruma tekrar hazır olur; oturum otomatik açılmaz.":"Windows kilitleme isteğini reddetti. Windows + L ile oturumu kilitleyin ve korumayı kontrol edin.";
                }}else farSince=null;
            }
        }
        status.Text=lockError?"Kilit isteği başarısız":armed?(farSince.HasValue?"Uzaklık algılandı • kilit hazırlanıyor":"Koruma etkin • yaklaşık 1 m"):protection?"Koruma beklemede • telefonu yaklaştırın":connectionStatus;
        status.ForeColor=armed?Color.SeaGreen:Color.FromArgb(43,57,75);
        calibrate.Enabled=phoneConnected&&!protection&&!calibrationStart.HasValue&&db.HasValue;
        enable.Enabled=protection||(phoneConnected&&threshold.HasValue&&!calibrationStart.HasValue);
        enable.Text=protection?"Korumayı durdur":"Korumayı etkinleştir";
        connect.Enabled=cancellation!=null||phones.Items.Count>0;
    }
}
