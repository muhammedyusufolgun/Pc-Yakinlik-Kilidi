# PC Yakınlık Kilidi 1.2.0 — Windows Dinamik Kilit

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

Android uygulaması internet, konum, arka plan hizmeti, BLE reklamı veya bildirim izni istemez. Windows üzerinde yeni bir program, hizmet veya sunucu gerektirmez. Android 8.1+.

Muhammed Yusuf OLGUN

## 1.1.1
Beyaz zemin, monitör içinde mavi Bluetooth simgesi ve altta ortalanmış siyah Kilit yazılı yeni adaptif uygulama ikonu.

## 1.2.0 — Kilitleme mesafesi hedefleri

1, 3 ve 5 metre hedefi seçilebilir. Her hedef ve eşleştirilmiş bilgisayar için hassasiyet ayrı saklanır; her profil Microsoft'un önerdiği -10 değişim eşiğinden başlar. Uygulama metreyi ölçmez ve Windows'a ayarı otomatik göndermez. Kural XML'ini kopyalayın veya paylaşın. Windows'ta yönetici yetkisiyle desteklenen Grup İlkesi düzenleyicisinden Bilgisayar Yapılandırması > Yönetim Şablonları > Windows Bileşenleri > Windows Hello for Business > Configure dynamic lock factors ilkesine kuralı girin. Kurumsal cihazlarda BT yöneticisiyle çalışın. Gerçek hedef mesafeyi oturum boşta iken test edin; daha erken/geç kilitle düğmeleri göreli rssiMaxDelta değerini ikişer birim değiştirir. Bu değerler metre değildir. Windows Home'da ilke düzenleyicisi bulunmayabilir. Kullanıcı test onayı yalnızca beyanı kaydeder, otomatik doğrulama yapmaz. Mesafe kalibrasyonu ve güvenlik için fiziksel test gerekir.
