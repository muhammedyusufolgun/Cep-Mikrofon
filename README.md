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

## Tarayıcı alıcı — bilgisayarda kurulum yok (Android v1.2)

- Telefon ve bilgisayarı aynı güvenilir Wi-Fi/yerel ağa bağlayın.
- Telefonda **Cihaz seç / Bağlantı → Tarayıcı (bilgisayara kurulum gerekmez)** seçin.
- Telefonda çıkan HTTP adresini bilgisayarda Chrome/Edge ile açın; telefonda gösterilen 22 karakterli alıcı kodunu yazın ve **Bağlan ve sesi aç** düğmesine basın.
- Telefonun mikrofon düğmesine basılı tutun. 48 kHz, 16 bit mono PCM tarayıcıda çalınır. Bırakınca gönderim kesilir.
- Google Meet gibi destekleyen toplantı hizmetlerinde **Sekme paylaş → Cep Mikrofon sekmesi → Sekme sesini paylaş** ile diğer katılımcılara aktarılabilir. Bu, sistem düzeyinde sanal mikrofon değildir. Sürücüsüz bir tarayıcı sayfası başka uygulamalara mikrofon aygıtı tanımlayamaz; doğrudan mikrofon seçmek için önceki Windows alıcısı ve ayrı sanal ses sürücüsü gerekir.
- Tarayıcı sayfası telefondan gelir; internet, harici sunucu, masaüstü programı veya tarayıcı uzantısı gerekmez. Eşleştirme kodu ağda gönderilmez, ses paketleri AES-GCM ile şifrelenir. HTTP sayfası güvenilir bir ağda kullanılmalıdır: etkin ağ saldırısına karşı HTTPS düzeyinde sayfa kimliği sağlamaz.
- Telefon ekranı açık olmalıdır; uygulamadan çıkınca tarayıcı erişimi kapanır. Kod her yeni tarayıcı oturumu için değişir.

Tarayıcı alıcı JavaScript'i (yerel, çevrim dışı APK varlığı) için önce `npm install --prefix browser --no-audit --no-fund`, `npm --prefix browser test`, `npm --prefix browser run build`, ardından Android derleme komutunu çalıştırın. Actions hem tarayıcı şifreleme testini hem Java WebSocket protokolünü doğrular.


## v1.3 — QR ve dört karakterli Wi-Fi eşleştirme
- Tarayıcı seçildiğinde telefon kamerası açılır. Kamera ekranındaki HTTP adresini bilgisayarda açın; tarayıcı otomatik olarak QR kod gösterir. QR kodu okutun, bilgisayarda Sesi aç'a tıklayın.
- Tarayıcı anahtarı cihazda rastgele oluşturulur ve QR üzerinden telefona geçer; ağda açık anahtar olarak gönderilmez. WebSocket doğrulaması ve AES-GCM ses şifrelemesi devam eder. HTTP sayfası nedeniyle yalnızca güvenilen ağda kullanın.
- Wi-Fi alıcısı dört karakterli kod gösterir. Gönderende Wi-Fi cihaz tanımla bölümüne sadece kodu girin; yerel UDP yayın keşfiyle alıcı aranır. Aynı Wi-Fi ağında ve cihazlar arası bağlantının engellenmediği bir ağda çalışır. J-PAKE ile bağımsız 128 bit ses şifreleme anahtarı kurulur; kodun kendisi ağda iletilmez veya AES anahtarı olarak kullanılmaz. Alıcı başına dakikada en fazla altı eşleştirme denemesi yapılabilir; eşleştirme sonrası başka cihaz için alıcı modunu yeniden açın.
- Önceki Windows EXE alıcı sürümü için Eski Windows alıcısı (22 karakter) seçeneği korunmuştur; bilgisayar için yeni QR modu önerilir.
