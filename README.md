# PC Yakınlık Kilidi 1.7.3 — Windows Dinamik Kilit

**Windows yardımcı uygulaması ve sürekli arka plan hizmeti gerekmez.** Windows 10/11 ile Bluetooth üzerinden yerleşik Dinamik Kilit kullanılır. Telefon uygulaması eşleşmiş cihaz seçimini, Bluetooth durumunu, kurulum yönergelerini ve kullanıcı kurulum onayını gösterir; Windows'un kilit ayarını telefondan değiştirmez veya doğrulamaz.

## Android APK
[GitHub Actions](https://github.com/muhammedyusufolgun/Pc-Yakinlik-Kilidi/actions) bölümüne gidin, başarılı **Android APK derle** çalışmasını açın ve PC-Yakinlik-Kilidi-APK ZIP arşivinden PC-Yakinlik-Kilidi.apk dosyasını çıkarın. Bu geliştirme sürümü debug imzalıdır. Eski APK farklı debug imzası ile oluşturulduysa önce kaldırılması gerekebilir.

## Kurulum
1. Windows 10/11 bilgisayarda Bluetooth'u açın. Windows Ayarları > Bluetooth ve cihazlar > Cihaz ekle > Bluetooth ile telefonu eşleştirin. Eşleştirme sırasında gösterilen kodu doğrulayın.
2. Android uygulamasını açın. Eşleşmiş Bilgisayarı Seç düğmesine basarak Windows bilgisayarını seçin. Bluetooth izni yalnızca eşleşmiş cihazları okumak için kullanılır.
3. Windows'ta Ayarlar > Hesaplar > Oturum açma seçenekleri > Dinamik kilit bölümünü açın. Uzaklaştığınızda Windows'un cihazı otomatik olarak kilitlemesine izin veren seçeneği etkinleştirin.
4. İsteğe bağlı olarak Android ekranından, Windows'taki ayarı yaptığınızı bildirin. Bu yalnızca kullanıcı onayıdır, Windows ayarını değiştirmez.
5. Windows oturumu boşta iken telefonunuzla Bluetooth menzilinden uzaklaşın. Windows'un kilitlendiğini fiziksel olarak test edin. Telefon uygulamasının açık kalması gerekmez. Oturum otomatik açılmaz.

## Sınırlar
Dinamik Kilit Windows'un Bluetooth sinyaline ve oturumun boşta olmasına göre çalışır. Kesin 1 metre veya belirli saniyede kilit garantisi yoktur. Microsoft menzil dışına çıkıldıktan sonra bir dakika içinde kilitlenebileceğini belirtir. Özellik tek başına güvenlik kontrolü değildir; ayrılırken Windows + L kullanın. İşletim sistemi sürümü, donanım ve kurum politikaları etkileyebilir.

Resmî kaynaklar:
- https://learn.microsoft.com/windows/security/identity-protection/hello-for-business/hello-feature-dynamic-lock
- https://support.microsoft.com/en-gb/accounts-billing/security/sign-in-options-in-windows

Android uygulaması internet, arka plan hizmeti veya bildirim izni istemez. Klavye eşleştirmesi seçilirse Bluetooth bulunabilirlik izni istenir. BLE sinyalini okumak için Android yakın cihaz ve konum izinleri gerekir; GPS kullanılmaz. Windows üzerinde yeni bir program, hizmet veya sunucu gerektirmez. Android 8.1+.

Muhammed Yusuf OLGUN

## 1.1.1
Beyaz zemin, monitör içinde mavi Bluetooth simgesi ve altta ortalanmış siyah Kilit yazılı yeni adaptif uygulama ikonu.

## 1.3.0 — Sabit 2 m hedef göstergesi

Önceki 1/3/5 m kalibrasyon, RSSI ayarı, XML, paylaşım ve uygulama onayları kaldırıldı. İki eşleştirme düğmesi aynı satırda. Gösterge dört renkli kareden oluşur. Uygulama görünürken seçili eşleşmiş bilgisayara ait BLE adresinden alınabilen RSSI sinyali, kalibrasyonsuz varsayımsal -59 dBm/1 m referansı ve yol kaybı modeliyle tahmini mesafeye çevrilir. Yaklaşık 2 m üzeri, birkaç ölçümle doğrulanınca kırmızı yanıp söner ve medya ses düzeyi uygunken yaklaşık iki saniye aralıklı uyarı sesi çıkar. Yakınlaşınca uyarı yeniden kurulabilir. Ölçüm bulunmazsa gösterge canlı sonuç iddia etmez; BLE yayını ve adres uyumu Windows donanımına bağlıdır. Üç dakikalık ölçüm oturumu biterse göstergeye dokunarak yeniden başlatılabilir. Uygulama arka planda BLE taramaz; Windows Dinamik Kilit bağımsız çalışır. Windows+L komutu telefondan gönderilmez; Windows kendi sinyal eşiği ve oturum boşta kalma koşullarına göre kilitler. Kesin 2 m, uyarı veya kilit garantisi yoktur. Fiziksel cihaz testi gerekir.

## 1.4.0 — Bluetooth klavye ile doğrudan kilit

Üç renkli eşit boyutlu buton, kapalı başlayan açılır Windows kurulum rehberi ve kaldırılan kurulum onayı. Bilgisayarı Kilitle düğmesi Android 9+ ve üreticinin Bluetooth HID Device desteği varsa seçili eşleşmiş bilgisayara standart klavye üzerinden Windows + L basma ve bırakma raporu gönderir. Windows yardımcı uygulaması gerekmez. Bluetooth Eşleştirme > Klavye eşleştirmesi ile Android'in bulunabilirlik iznini verin ve Windows Bluetooth ayarlarında telefonu klavye olarak eşleştirin; gerekiyorsa eski eşleştirmeyi Windows ve Android ayarlarından kaldırıp yeni HID eşleştirmesi yapın. Uygulama açık kalmalı; diğer bilgisayarlara tuş gönderilmez, otomatik tekrar yapılmaz. Yalnızca kullanıcının açık kilit düğmesi tetiklediği istek gönderilir; bağlantı yoksa veya zaman aşımında Windows kilitlenmiş sayılmaz. Android 8.1'de Dinamik Kilit ve gösterge devam eder ancak HID düğmesi desteklenmez. HID klavye kaydı sırasında telefonun Bluetooth HID Host işlevi geçici olarak devre dışı kalabilir. Windows Dinamik Kilit ve 2 m yaklaşık sinyal göstergesi bağımsız kalır. Donanım ve gerçek Windows kilitleme testi gereklidir.

## 1.5.0 — Tek eşleştirme ve otomatik kırmızı bölge kilidi

Mavi Bluetooth Eşleştirme düğmesi yalnızca HID klavye eşleştirmesini başlatır; Bluetooth kapalıysa Android'in açma onayını gösterir. Windows'ta telefonu Bluetooth klavye olarak ekleyin ve bağlanan bilgisayarı ilk kez onaylayın. Hesaplanan yaklaşık mesafe 2 m ve altında yalnız yeşil, 2–2,5 m sarı, 2,5–3 m turuncu, 3 m ve üzerinde kırmızı görünür. Yakın yeşil bölgeden doğrulanmış kırmızı bölgeye geçişte iki saniyelik sesli uyarı ve yalnızca onaylanmış, o anda bağlı HID bilgisayarına Windows + L gönderilir. Sinyal yoksa veya HID bağlantısı kesilmişse kilit komutu gönderilmez ve Windows Dinamik Kilit bağımsız çalışır. Yeşil manuel kilit düğmesi seçili eşleşmiş bilgisayara Windows + L gönderir. İki ana düğme sistem dokunma titreşimini kullanır. Son onaylanan bilgisayar kaydedilir; uygulama açıkken klavye bağlantısı tekrar kurulabilir. Bluetooth açma ve klavye eşleştirme işletim sistemi onay gerektirebilir. Yalnızca uygulama ön planda, BLE sinyali tespit edilebildiğinde çalışır; kesin fiziksel mesafe, gerçek kilit sonucu veya arka plan garantisi yoktur.

## 1.5.1 — Çok kaynaklı gerçek Bluetooth ölçümü

Uygulama ön planda, yalnızca onaylı eşleşmiş cihazın adresine ait BLE yayın RSSI'sini, ardından desteklenirse BR/EDR veya LE GATT bağlantısının RSSI okumasını, son olarak klasik Bluetooth keşfindeki RSSI'yi dener. Kaynak değiştirilince ölçüm filtresi sıfırlanır. Klasik keşif için Windows Bluetooth ayarlarında bilgisayarın bulunabilir olması gerekebilir; klasik ölçüm birkaç saniye veya daha uzun sürer, HID bağlantısının bant genişliğini azaltabilir. Komut sırasında uygulamanın kendi keşfi iptal edilir. Klasik sinyalin geçerlilik süresi 40 saniye olup ölçüm aralığına bağlıdır. Sinyal bulunamazsa gerçek renk/mesafe gösterilmez, otomatik kilit gönderilmez; Windows Dinamik Kilit bağımsız çalışır. Klavye bağlantısı açık uygulamada tekrar denenir. Ölçümler kalibrasyonsuz yaklaşık RSSI hesaplamalarıdır; tüm Windows donanımlarında sinyal veya fiziksel mesafe garantisi yoktur. 

## 1.5.2 — Android Konum anahtarı ve tarama kurtarma

Bluetooth mesafe ölçümü Android'in kesin konum ve yakındaki cihazlar izinleri yanında sistem Konum anahtarının açık olmasını gerektirir. Uygulama GPS/konum koordinatları okumaz veya göndermez. Konum kapalıyken gösterge bunu bildirir; göstergeye dokununca doğrudan sistem Konum ayarı açılabilir. BLE, klasik keşif, BR/EDR GATT ve LE GATT sıralı denenir; klasik keşif başlamazsa başarısız denemeler sayılır ve bir sonraki kaynağa geçilir. Bluetooth sistem keşif başlatmışsa onun korumalı sonuçları da yalnızca eşleşmiş PC adresi için okunabilir; uygulama harici taramayı iptal etmez. Manuel HID kilitleme ölçümden bağımsızdır. GATT veya keşif gerçek RSSI vermeyen donanımlarda canlı mesafe ve otomatik HID kilidi mümkün olmayabilir; Windows Dinamik Kilit'i etkin tutun. 

## 1.6.0 — Kademeli hızlı gösterge ve bağlantı kaybı uyarısı

Yatay gösterge genişletildi. Tahmini RSSI mesafesi ≤1 m yeşil, 1–1,5 m yeşil+sarı, 1,5–1,8 m yeşil+sarı+turuncu, >1,8 m (yaklaşık 2 m hedefi) dört renk. Kırmızı eşik ilk geçerli ölçümde tetiklenir; uyarı iki saniye kırmızı yanıp sönme ve bildirim kanalından bip sesidir. Aktif ve onaylı HID bilgisayarına Windows+L aynı anda gönderilir. Hızlı BLE/GATT ölçümünde son geçerli RSSI'nin 3 saniye kaybolması; daha yavaş klasik keşifte 20 saniye kaybolması veya aktif klavye bağlantısının kesilmesi de dört renkli uyarıyı tetikler. Henüz hiç ölçüm alınmadığında mesafe uydurulmaz. Bağlantı kopmadan önce Android bildirirse HID komutu denenir. Tam kopuklukta komut gönderilemez; Windows Dinamik Kilit bu nedenle yedek olarak önerilir, oturumun boşta olması gerekir. Geri gelen bağlantıda ancak güncel kırmızı ölçüm veya devam eden iki saniyelik kopma uyarısı varsa kilit denenir. İki yakın ölçümden sonra yeni alarm kurulabilir. Android sistem Konum anahtarı ve yakınlık izinleri gerçek fiziksel mesafe taraması için korunmuştur. Manuel HID kilit için Konum veya Windows Dinamik Kilit gerekmez. Uygulama ön planda ekran açık kalır; GPS, sunucu veya Windows yardımcı yazılım yoktur. RSSI mesafe tahminleri donanım ve ortama bağlıdır. Klasik tarama anlık değildir. Kurulum menüsü tek satırlık eşleştirme talimatıyla değiştirildi.

## 1.7.0 — Gerçek cihaza özel çift nokta kalibrasyonu

Sabit -59 dBm referansı kaldırıldı. İlk gerçek RSSI alındığında göstergeye dokunarak 1 m ve 2 m konumlarında, telefonu aynı yönde sabit tutarak kalibrasyon yapın. Bir RSSI kaynağının kalibrasyonu diğer kaynağa uygulanmaz. Dengesiz veya yeterince ayrışmayan örnekler reddedilir; kalibrasyonsuz otomatik mesafe kilidi gönderilmez. Medyan filtre, birkaç doğrulama ölçümü ve yakın bölgeden ayrılma koşulu tek uç değerin yanlış kilit oluşturmasını azaltır. Tahmini mesafe sadece renk bandıyla ifade edilir; GPS koordinatı okunmaz. Doğrulanmış uzaklaşma için 2 m referansından zayıf, tutarlı sinyal gerekir; klasik tarama daha yavaştır. Sinyal aniden yakın bölgede kaybolursa otomatik kilit askıya alınır, Windows Dinamik Kilit yedeği önerilir. İlk kalibrasyondan sonra yeniden 1 m yakına dönmek gerekir. Kalibrasyon sırasında otomatik kilit devre dışıdır. Windows oturum açma işlemi Windows Hello, PIN veya parola ile doğrulanmalıdır; HID üzerinden kimlik doğrulama bilgisi saklanmaz veya gönderilmez. Alt açıklama iki ortalı satıra ayrıldı.

## 1.7.1 — Tek noktalı yakın referans, kalibrasyon döngüsü düzeltmesi

Varsayılan kalibrasyon artık yalnızca bilgisayarın yaklaşık 1 m yakınında alınan kararlı örneklerin medyanıdır. İkinci mesafe zorunlu değildir. İsteğe bağlı çift nokta kalibrasyonu yetersiz ayrışırsa, iyi olan yakın referans kaydedilir ve gerçek metre iddiası içermeyen sinyal bazlı moda geçilir. Gösterge Yakın–Uzak olarak etiketlenir; kademeler referansa göre zayıflama düzeyini ifade eder. Yakın referansın doğal dalgalanmasına bağlı eşik en az 8 dB, daha gürültülü ölçümlerde daha yüksektir. Medyan filtre, birkaç tutarlı örnek ve yakın konumdan ayrılma koşulu korunur. Tek noktalı mod tam 2 m kilit garantisi vermez; Bluetooth sinyali fiziksel uzaklıkla her zaman ayrışmaz. Çok zayıf veya aşırı dalgalanan yakın referans otomatik kilit için kabul edilmez. Manuel Windows+L korunur. 

## 1.7.2 — Klasik Bluetooth kırmızı eşik ve otomatik komut düzeltmesi

Başarıyla tamamlanan yakın referans, o anda doğrudan kilit hazır durumunu kurar. Kaydedilmiş referansta kararlı yeşil veya sarı yakın sinyal de kilidi yeniden kurabilir. Geçici yakın sinyal kaybı mesafe olayının tek seferlik kilidini düşürmez. Klasik Bluetooth'ta iki ayrı tutarlı zayıf örnek ve medyan doğrulamasıyla, hızlı BLE/GATT'ta üç tutarlı örnekle uzaklaşma doğrulanır. Doğrulama sürerken turuncu gösterilir; kırmızıya geçiş gerçek otomatik kilit olayıyla aynı anda gerçekleşir. Komut aktif, onaylı HID bağlantısına gecikmeden gönderilir; ilk deneme başarısızsa uyarı penceresi içinde kısa, sınırlı tekrar yapılır, eski komut saklanmaz. Alarm sesi sistem alarm kanalını kullanır ve ses düzeyi/sessiz mod ayarlarına bağlıdır. Klasik keşifler arasındaki bekleme azaltıldı; donanımın tarama hızı yine anlık veya doğrusal mesafe ölçümü garanti etmez. Sinyal modunda ölçülen dB düşüşü ve eşik görünür. Fiziksel donanım testi gereklidir.

## 1.7.3 — Açık mavi ikon ve tamamlanmış eşleştirme düğmesi

Adaptif uygulama ikonu ve uygulama içindeki aynı monitör görselinin arka planı açık mavi (#BAE6FD). Bluetooth açıkken cihazın kaydedilmiş, onaylı bilgisayarı Android'de eşleşmiş durumdaysa eşleştirme düğmesi daha açık mavi (#E0F2FE) ve devre dışıdır. Eşleştirme kaldırıldığında veya Bluetooth kapatıldığında düğme yeniden kullanılabilir. Mevcut kilitleme, kalibrasyon, alarm ve mesafe ölçümü değişmedi.
