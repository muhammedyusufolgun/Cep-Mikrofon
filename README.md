# Cep Mikrofon — v1.5

**Muhammed Yusuf OLGUN** — Android 8.0 ve üzeri için bas-konuş mikrofonu.

## Cihaz Seç / Bağlantı
- Bluetooth Hoparlör / Kulaklık
- Wi-Fi cihaz tanımla
- Wi-Fi alıcı modu

### Bluetooth
Hoparlörü veya kulaklığı Android Bluetooth ayarlarından medya sesi cihazı olarak bağlayın, sonra uygulamadan seçin. Eşleşme ile aktif medya bağlantısı farklıdır. Seçim cihazın kullanılabilir kararlı kimliğiyle saklanır; bağlantı kesilince silinmez. Yeniden bağlantıda kayıtlı cihaz otomatik tanınır. Mikrofon düğmesi tekrar eşleştirme ekranını açmaz; aktif ses yolu doğrulandığında canlı yayın göstergesi yanar.

Windows bilgisayar yalnızca aktif Bluetooth A2DP alıcısı olarak çalışıyorsa telefon için medya çıkışı olabilir. Bluetooth eşleşmesi tek başına yeterli değildir. Bu yöntem sesi PC hoparlöründe çalabilir ancak Zoom/Teams gibi uygulamalara sistem mikrofonu tanımlamaz.

### Wi-Fi
1. Yalnızca sesi alacak diğer Android cihazda **Wi-Fi alıcı modu** seçin. Verici telefonda bu mod gerekmez. Alıcı kodunun yanında yerel IP adresi gösterilir.
2. Gönderende **Wi-Fi cihaz tanımla** seçin ve alıcının 4 karakterli harf-rakam kodunu girin (ör. A7K2).
3. Aynı yerel ağda otomatik keşif ve J-PAKE anahtar oluşturma ile cihaz eşleşir. IP adresi girmeniz gerekmez. Vericinin yerel IP adresi eşleştirme ekranında, eşleşen alıcının IP adresi ana ekranda gösterilir. Ağın cihazlar arası UDP yayını ve doğrudan bağlantıyı engellememesi gerekir.
4. Gönderen telefonda mikrofon simgesine basılı tutun. Bırakınca aktarım durur. Alıcı modu uygulama açıkken çalışır; yeni alıcı oturumu için yeni kod gösterilir.

## Teknik özellikler
- 48 kHz, 16 bit, mono PCM; Bluetooth medya ses yolu (A2DP veya uyumlu BLE Audio).
- Telefonun dahili mikrofonu tercih edilir; donanım ve ağ ses kalitesini ve gecikmeyi etkileyebilir.
- J-PAKE ile 128 bit ses şifreleme anahtarı, AES-GCM, yerel UDP; harici sunucu veya ses kaydı yoktur.
- Eşleştirme kodu ağda iletilmez; yanlış kod reddedilir, deneme sayısı sınırlıdır.
- Titreşim bittikten sonra ses yakalama başlatılır; mikrofon parmak bırakıldığında veya arka plana geçildiğinde kapanır.

Tarayıcı ve eski Windows alıcısı seçenekleri v1.4 ile kaldırılmıştır; menü düzeni v1.5 içinde korunmuştur. Wi-Fi eşleşmesi için uyumlu bir alıcı gerekir; sıradan PC kendi başına Android Wi-Fi alıcısı değildir. Önceki sürümler GitHub Releases bölümünde korunur.

## Derleme
GitHub Actions: **Cep Mikrofon APK**. JDK 17, Gradle 8.9 ve Android SDK 35 ile APK derlenir, lint ve Wi-Fi eşleştirme testleri çalıştırılır. Yerel: `gradle :app:assembleDebug :app:lintDebug`.
