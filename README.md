# Cep Mikrofon — v1.4

**Muhammed Yusuf OLGUN** — Android 8.0 ve üzeri için bas-konuş mikrofonu.

## Cihaz Seç / Bağlantı
- Bluetooth Hoparlör / Kulaklık
- Wi-Fi cihaz tanımla
- Wi-Fi alıcı modu

### Bluetooth
Hoparlörü veya kulaklığı Android Bluetooth ayarlarından medya sesi cihazı olarak bağlayın, sonra uygulamadan seçin.

### Wi-Fi
1. Alıcı Android cihazda **Wi-Fi alıcı modu** seçin.
2. Gönderende **Wi-Fi cihaz tanımla** seçin ve alıcının 4 karakterli harf-rakam kodunu girin (ör. A7K2).
3. Aynı yerel ağda otomatik keşif ve J-PAKE anahtar oluşturma ile cihaz eşleşir. IP adresi girmeniz gerekmez. Ağın cihazlar arası UDP yayını ve doğrudan bağlantıyı engellememesi gerekir.
4. Gönderen telefonda mikrofon simgesine basılı tutun. Bırakınca aktarım durur. Alıcı modu uygulama açıkken çalışır; yeni alıcı oturumu için yeni kod gösterilir.

## Teknik özellikler
- 48 kHz, 16 bit, mono PCM; Bluetooth medya ses yolu (A2DP veya uyumlu BLE Audio).
- Telefonun dahili mikrofonu tercih edilir; donanım ve ağ ses kalitesini ve gecikmeyi etkileyebilir.
- J-PAKE ile 128 bit ses şifreleme anahtarı, AES-GCM, yerel UDP; harici sunucu veya ses kaydı yoktur.
- Eşleştirme kodu ağda iletilmez; yanlış kod reddedilir, deneme sayısı sınırlıdır.
- Titreşim bittikten sonra ses yakalama başlatılır; mikrofon parmak bırakıldığında veya arka plana geçildiğinde kapanır.

v1.4 menüsü sadeleştirildi; tarayıcı ve eski Windows alıcısı seçenekleri kaldırıldı. Önceki sürümler GitHub Releases bölümünde korunur.

## Derleme
GitHub Actions: **Cep Mikrofon APK**. JDK 17, Gradle 8.9 ve Android SDK 35 ile APK derlenir, lint ve Wi-Fi eşleştirme testleri çalıştırılır. Yerel: `gradle :app:assembleDebug :app:lintDebug`.
