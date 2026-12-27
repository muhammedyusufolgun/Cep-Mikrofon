# Cep Mikrofon

**Muhammed Yusuf OLGUN** — Android 8.0 ve üzeri için bas-konuş mikrofonu.

## Kullanım
1. Uygulamayı açın ve **Cihaz seç / Bağlantı** bölümüne dokunun.
2. Bluetooth için hoparlörü veya kulaklığı Android ayarlarından medya sesi cihazı olarak eşleştirin ve uygulama içinden seçin.
3. Wi-Fi için alıcı Android cihazda da Cep Mikrofon'u açıp **Wi-Fi alıcı modu** seçin. IP ve alıcı kodunu gönderen telefonda **Wi-Fi üzerinden cihaz tanımla** bölümüne girin. İki cihaz aynı yerel Wi-Fi ağına bağlı olmalıdır. Yeni alıcı oturumu için yeni kod üretilir.
4. Gönderen telefonda mikrofon simgesine basılı tutun. Kısa titreşimden sonra canlı ses aktarılır; bırakınca aktarım durur.

## Teknik özellikler
- 48 kHz, 16 bit, mono PCM; Bluetooth çıkışında medya ses yolu (A2DP veya uyumlu BLE Audio).
- Telefonun dahili mikrofonu tercih edilir. Bluetooth kodeki ve çıkış gecikmesi donanıma ve sisteme bağlıdır.
- Yerel Wi-Fi, UDP 46581, AES-GCM 128 bit oturum kodu; harici sunucu, ses kaydı veya internet gerekmez.
- Wi-Fi alıcısı bu uygulama açıkken çalışır. Keyfi Wi-Fi hoparlörler/TV'ler için bu sürümde DLNA, AirPlay ve Cast desteği yoktur.
- Titreşim bittikten sonra ses yakalama başlatılır. Ağ/BT tamponları nedeniyle çıkışta küçük gecikme olabilir.
- Mikrofon, arka plana geçildiğinde ve parmak bırakıldığında kapanır.
- Wi-Fi hedefinin IP/kodu doğru olmalıdır; UDP nedeniyle alıcı onayı ve paket teslim garantisi yoktur.

## Derleme
GitHub Actions: **Cep Mikrofon APK**. Debug imzalı `Cep-Mikrofon.apk` derlenir ve artifact olarak yüklenir; başarılı çalışmada v1.0 sürümüne de eklenir.
Yerel derleme: JDK 17, Gradle 8.9, Android SDK 35 ve `gradle :app:assembleDebug`.
