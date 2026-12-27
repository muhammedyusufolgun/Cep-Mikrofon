# Cep Mikrofon — v1.6

**Muhammed Yusuf OLGUN** — Android 8.0 ve üzeri için Bluetooth bas-konuş mikrofonu.

## Kullanım
1. Hoparlörü veya kulaklığı telefonun Android Bluetooth ayarlarından medya sesi için bağlayın.
2. **Cihaz Seç / Bağlantı** düğmesine dokunun. Açılan **Bluetooth Hoparlör / Kulaklık** listesinden bağlı cihazı seçin.
3. Mikrofon simgesine basılı tutun. Ses çıkışı doğrulandığında simge yeşile döner ve canlı ses iletilir. Bırakınca aktarım durur.

Seçilen cihaz hatırlanır. Medya bağlantısı kesilince kayıt silinmez; yeniden bağlantıda cihaz otomatik tanınır. Hiç cihaz seçilmemişse ve yalnız bir Bluetooth medya çıkışı varsa, ilk bas-konuş sırasında o çıkış seçilir. Birden çok cihaz varsa kullanıcı seçer.

## Özellikler
- Yalnızca Bluetooth A2DP veya uyumlu BLE Audio medya çıkışı.
- 48 kHz, 16 bit mono PCM mikrofon yakalama; Bluetooth codec ve gerçek gecikme cihazlara bağlıdır.
- Titreşim tamamlandıktan sonra yakalama; basma sona erince veya uygulama arka plana geçince ses kesilir.
- Ağ izinleri, Wi-Fi verici/alıcı, IP, eşleşme kodu ve tarayıcı bağlantısı yoktur. Ses kaydı, harici sunucu ve üçüncü taraf kütüphane yoktur.
- Windows yalnızca aktif ve uyumlu Bluetooth medya alıcısıysa hoparlör olarak ses alabilir. Android'in standart Bluetooth API'si ile telefon Windows'un sistem mikrofonuna dönüştürülemez; Teams/Zoom mikrofon girişi bulunmaz.

Eski sürümler GitHub Releases bölümünde korunur.

## Derleme
GitHub Actions: **Cep Mikrofon APK**. JDK 17, Gradle 8.9 ve Android SDK 35 ile APK derlenir, lint ve Bluetooth cihaz kimliği testleri çalıştırılır. Yerel: `gradle :app:assembleDebug :app:lintDebug`.
