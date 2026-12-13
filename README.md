# Kalkan — Android DNS reklam ve izleyici filtresi

Modern, yerel çalışan bir Android uygulama iskeleti. Android Studio ile açıp çalıştırılabilir bir Gradle projesidir.

## Projeyi çalıştırma

1. Android Studio'da bu `Kalkan` klasörünü açın.
2. Gradle senkronizasyonunun tamamlanmasını bekleyin (JDK 17, Android SDK 35 gerekir).
3. Telefonu USB hata ayıklama ile bağlayıp **Run** ile yükleyin veya `app` için APK oluşturun.
4. Uygulamada **Koruma başlat** seçeneğine basıp Android'in VPN bağlantısı isteğini onaylayın.

VPN, Android'in aynı anda tek VPN çalıştırma kısıtı nedeniyle başka VPN uygulamalarıyla birlikte kullanılamaz. Android'de **Ayarlar → Ağ ve internet → Özel DNS** katı bir sağlayıcıya sabitlenmişse, test için Otomatik/Kapalı konuma alın.

## Dahil edilen 10 özellik

1. Cihaz genelinde DNS filtresi için yerel `VpnService`
2. Hazır reklam alan adı listesi
3. Hazır izleyici alan adı listesi
4. Kullanıcı tanımlı engelleme listesi
5. İzin listesi (engelleme kuralından önceliklidir)
6. Son DNS etkinliklerinin yerel günlüğü
7. DNS toplamı ve engellenen istek sayaçları
8. Quad9, Cloudflare, Google veya özel DNS sunucusu seçimi
9. Başlatıcı uygulamalar için VPN dışı bırakma istisnaları
10. Foreground servis bildirimi ve ana ekrandan korumayı açıp kapatma
11. Android hızlı ayarlar panelinde Kalkan kutucuğu (VPN izni ilk kullanımda uygulamayı açar)
12. Ana ekran widget'ı ile durum görme ve başlatma/durdurma

Widget eklemek için ana ekranda boş bir alana uzun basın → **Widget'lar** → **Kalkan**. Hızlı ayar kutucuğu için bildirim gölgesini iki kez aşağı çekip düzenleme kaleminden **Kalkan** kutucuğunu ekleyin.

## İşleyiş ve sınırlar

Kalkan, DNS isteklerini yerel Android VPN arayüzünde karşılar; izin verilen istekleri seçilen DNS sağlayıcısına UDP/53 üzerinden iletir. VPN arayüzü genel internet trafiğini tünellemez ve içerik kaydetmez. Hazır liste küçük, yerleşik bir başlangıç listesidir; uygulama üzerinden özel alan adları eklenebilir.

DNS filtreleme her reklamı engelleyemez. Uygulama içinde gömülü reklamlar, aynı alan adından sunulan reklamlar, uygulamanın kendi DNS-over-HTTPS/DoT kullanımı, sertifika sabitleme ya da Private DNS ayarları filtreyi aşabilir. Android'de tek VPN sınırı vardır. VPN izni, Google Play politikaları, cihaz üreticisi farklılıkları ve gerçek cihazlarda test edilmelidir. Bu nedenle hiçbir reklamın her uygulamada kesin engelleneceği iddia edilmez.

DNS yanıtları yerel olarak işlenir. İzinli sorgular seçilen sağlayıcıya gider; seçilen sağlayıcının gizlilik şartları geçerlidir. İstatistik ve günlükler uygulamanın yerel SharedPreferences alanında tutulur.
