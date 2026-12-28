# Cep Mikrofon — v1.7

**Muhammed Yusuf OLGUN** — Android 8.0 ve üzeri için Bluetooth bas-konuş mikrofonu.

## Kullanım
1. Bluetooth ayarlarından hoparlör veya kulaklığınızı eşleştirin.
2. **Cihaz Seç / Bağlantı** listesinden cihazı seçin. Android'in eşleşmiş cihazları, medya çıkışı bağlı olmasa da listelenir. Eşleşme ve medya sesi bağlantısı farklı durumlar olarak gösterilir.
3. Mikrofon simgesine basılı tutun. Ses yolu gerçekten seçilen cihazda açıldığında simge yeşile döner. Bırakınca aktarım durur.

Cihazın kimliği bağımsız olarak kaydedilir. Bağlantı kesilince yeniden eşleşme gerekmez. Kayıtlı cihaz yeniden bağlandığında otomatik tanınır. Android 17'de, kullanıcı bir defa sistemin cihaz erişimi onayını verirse, belgelenmiş Bluetooth bağlantı API'si üzerinden kayıtlı cihazın bağlantısı istenebilir. Eski Android sürümlerinde ve izin yoksa mevcut cihazın medya sesi bağlantısını Bluetooth ayarlarından açmak gerekir.
Uygulama bağlı medya yolunu doğrular; yol açılamazsa mikrofondan ses göndermez. Bilgisayarın ses alıcısı olarak çalışması için aktif A2DP sink desteği gerekir; yalnızca Bluetooth eşleşmesi yeterli değildir. Bu uygulama Windows sistem mikrofonu oluşturmaz ve bilgisayarda yazılım veya sürücü kurmaz.

## Özellikler
- Yalnızca Bluetooth A2DP veya uyumlu BLE Audio medya çıkışı.
- 48 kHz, 16 bit mono PCM mikrofon yakalama; standart stereo medya çıkışı; gerçek bağlantı kalitesi ve gecikmesi cihazlara bağlıdır.
- Titreşim bittikten sonra ses yakalama; basma sona erince veya uygulama arka plana geçince ses kesilir.
- Ağ izinleri, Wi-Fi, IP, tarayıcı, ses kaydı ve harici sunucu yoktur.

## Derleme
GitHub Actions: **Cep Mikrofon APK**. JDK 17, Gradle 8.9 ve Android SDK 35 ile APK derlenir, lint, Bluetooth kimlik testleri ve ağ izni kontrolü çalıştırılır.
