# PC Yakınlık Kilidi 1.0.0

Eşleştirilmiş Android telefon Windows bilgisayardan yaklaşık 1 metre uzaklaştığında Windows oturumuna kilit isteği iletir. İnternet, bulut, IP bağlantısı veya harici sunucu gerekmez. Oturum kendiliğinden açılmaz.

## İndir
[GitHub Actions](https://github.com/muhammedyusufolgun/Pc-Yakinlik-Kilidi/actions) bölümünde başarılı **Android ve Windows derle** çalışmasını açın. Artifacts bölümünden:
- PC-Yakinlik-Kilidi-APK: APK'yı ZIP içinden çıkarıp Android'e yükleyin.
- PC-Yakinlik-Kilidi-Windows-x64: ZIP'in tamamını bir klasöre çıkarın ve PC-Yakinlik-Kilidi.exe dosyasını çalıştırın. Yardımcının diğer dosyaları aynı klasörde kalmalı.

APK ilk geliştirme sürümünde debug imzalıdır; üretim sürümü için yayın anahtarıyla imzalanması gerekir. Kurumunuzun uygulama yükleme kurallarına uyun.

## Kullanım
1. Windows 10/11 (x64; Bluetooth Classic ve BLE destekli) ayarlarından Android telefonu eşleştirin.
2. Android'de PC Yakınlık Kilidi'ni açın. Bluetooth izinlerini verin, Bilgisayar Eşleştir / Seç düğmesinden doğru bilgisayarı seçin ve Korumayı Başlat'a dokunun.
3. Windows yardımcısında telefonu seçip Telefona bağlan'a tıklayın.
4. Telefonu bilgisayarın Bluetooth antenine yaklaşık 1 metre uzaklıkta tutun ve **1 metre kalibrasyonu** düğmesine basın. Sekiz saniye boyunca telefonu hareket ettirmeyin.
5. Telefonu bilgisayara daha yakına alın ve Windows'ta **Korumayı etkinleştir** düğmesine tıklayın. Koruma etkin durumunu bekleyin.
6. Uzaklaşın. Ölçülen sinyal eşiğin altında yaklaşık üç saniye kalırsa veya sinyal/bağlantı kaybolursa Windows kilit isteği gönderir. Sinyal kaybı algılamasında ek gecikme olabilir.
7. Telefon geri geldiğinde koruma yeniden hazırlanabilir, ancak Windows oturumu yalnızca normal Windows kimlik doğrulaması ile açılır.

Windows yardımcısını küçülterek açık tutun; kapatmak veya korumayı durdurmak otomatik kilidi kapatır. Android'de bağlı cihaz önyüz hizmeti ve sistem bildirimi çalışır. Telefon uygulaması kapatılır/zorla durdurulursa, koruma kurulmuş Windows yardımcısı bağlantı kaybını uzaklaşma olarak değerlendirir.

## Ölçüm ve güvenlik
Bluetooth sinyal gücü (RSSI) metre cinsinden kesin ölçüm değildir. Telefonun yönü, cepte olması, engeller, diğer cihazlar ve anten kalitesi sonucu değiştirebilir. Bu özellik yaklaşık bir güvenlik yardımcısıdır; tek başına güvenlik kontrolü olarak kabul edilmemelidir. Bilgisayardan ayrılırken Windows + L ile manuel kilit kullanın. BLE destekli donanım gerekir. Yakınlık sinyali RF aktarımı / taklit saldırılarına karşı kesin güvence sağlamaz.

Android yalnızca seçilmiş, eşleştirilmiş bilgisayardan şifreli Bluetooth RFCOMM bağlantısı kabul eder. BLE yayınındaki rastgele oturum tanımlayıcı her bağlantıda değişir. Windows, eşik ve bağlantı kararını kendi tarafında verir ve etkileşimli Windows oturumunda LockWorkStation API'sini çağırır. Uzaktan kilit açma, kimlik bilgisi toplama ve internet izni yoktur.

## Derleme
GitHub Actions otomatik olarak Android SDK 35 / Gradle 8.9 ile APK, .NET 8 ile Windows x64 yardımcısı oluşturur. Uygulama Android 8.1+ hedeflenerek geliştirilmiştir; telefon/PC üzerinde gerçek donanım testleri ayrıca gereklidir.

Muhammed Yusuf OLGUN
