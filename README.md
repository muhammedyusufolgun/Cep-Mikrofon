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


## Windows alıcı ve video konferans
Android v1.0 uygulamasıyla uyumlu **Cep-Mikrofon-Alici.exe**, Windows 10/11 x64 için bağımsız alıcıdır.
[Windows sürümleri](https://github.com/muhammedyusufolgun/Cep-Mikrofon/releases) bölümünden indirilebilir.
Bu uygulama telefonun şifreli Wi-Fi sesini Windows'ta seçilen ses çıkışına yönlendirir.

Video konferans için:
1. Bilgisayarda [VB-CABLE](https://vb-audio.com/Cable/) veya eşdeğer kullanmaya yetkili olduğunuz sanal ses sürücüsünü kurun. Sürücü ayrı dağıtılır; kendi lisans koşullarına tabidir.
2. Windows Cep Mikrofon Alıcı'yı açıp yerel ağ IP'sini ve **CABLE Input** ses çıkışını seçin. Alıcıyı başlatın. Windows güvenlik duvarı gerekirse yalnızca özel yerel ağ için izin ister.
3. Telefon ve bilgisayar aynı yerel ağda olmalıdır. Telefonda Cihaz seç / Bağlantı > Wi-Fi üzerinden cihaz tanımla bölümünde Windows alıcının IP adresini ve kodunu girin.
4. Teams, Zoom, Meet, OBS veya diğer kayıt/konferans uygulamalarının mikrofon ayarından **CABLE Output** (VB-Audio Virtual Cable) seçin.
5. Telefonda mikrofon simgesine basılı tutun. Bırakınca gönderim durur. Konferansın hoparlörünü normal kulaklık/hoparlör olarak bırakın; kabloya göndermeyin.

Windows alıcı 48 kHz/16 bit PCM paketlerini AES-GCM ile doğrular, yalnızca seçilmiş yerel arayüzde UDP 46581 dinler, kayıt tutmaz. Windows ses aygıtına mono sesi iki kanala çoğaltarak aktarır. Sanal sürücü, Windows donanımı, konferans yazılımının işlemeleri ve tamponlar ses kalitesini/gecikmeyi etkileyebilir. Bluetooth doğrudan konferans mikrofonu görevi görmez; PC bağlantısı Wi-Fi ile sağlanır.

Android'in uygulamalar arası mikrofon girişinin yerine sanal ses aktarması normal APK ile desteklenmez. Windows alıcı için sanal mikrofon sürücüsü ayrı gereklidir; uygulama sürücü yüklemez. Android APK değişmedi.
