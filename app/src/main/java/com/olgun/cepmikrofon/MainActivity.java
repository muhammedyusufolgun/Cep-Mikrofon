package com.olgun.cepmikrofon;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

public final class MainActivity extends Activity {
    private static final int BG = 0xfffafcfb, GREEN = 0xff159b61, INK = 0xff17241e;
    private static final int ASK_MIC = 10, ASK_BT = 11, ASK_BROWSER_MIC = 12;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private AudioEngine engine;
    private MicView mic;
    private TextView targetLabel, status, signature, connection;
    private android.content.SharedPreferences prefs;
    private AudioDeviceInfo selected;
    private String host = "", key = "";
    private boolean wifiMode, holding, scanningBrowser;
    private WifiAudio.Receiver receiver;
    private BrowserAudioServer browser;
    private String browserAddress = "";
    private String receiveCode = "";
    private final AudioDeviceCallback routeWatcher = new AudioDeviceCallback() {
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
            if (selected == null) return;
            for (AudioDeviceInfo d : removed) {
                if (d.getId() == selected.getId()) {
                    releasePress(); selected = null; updateStatus();
                    toast("Bluetooth cihaz bağlantısı kesildi");
                    break;
                }
            }
        }
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
            if (selected == null && !wifiMode) restoreBluetooth();
            updateStatus();
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        audio = getSystemService(AudioManager.class);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        prefs = getSharedPreferences("cep_mikrofon", MODE_PRIVATE);
        wifiMode = prefs.getBoolean("wifi_mode", false);
        host = prefs.getString("host", "");
        key = prefs.getString("key", "");
        engine = new AudioEngine(this, error -> runOnUiThread(() -> {
            releasePress(); toast(error);
        }));
        buildUi();
        restoreBluetooth();
        audio.registerAudioDeviceCallback(routeWatcher, handler);
        updateStatus();
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView label(String value, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setGravity(Gravity.CENTER); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private GradientDrawable round(int fill, int radius, int border) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill); d.setCornerRadius(dp(radius));
        if (border != 0) d.setStroke(dp(1), border);
        return d;
    }
    private void space(LinearLayout root, int size) { root.addView(new View(this), new LinearLayout.LayoutParams(1,dp(size))); }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(20), dp(12), dp(20), dp(14));
        root.setOnApplyWindowInsetsListener((v,insets) -> {
            // Edge-to-edge without placing UI under the front camera or nav controls.
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars() |
                        WindowInsets.Type.displayCutout());
                top = safe.top; bottom = safe.bottom; left = safe.left; right = safe.right;
            } else {
                top = insets.getSystemWindowInsetTop(); bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft(); right = insets.getSystemWindowInsetRight();
            }
            v.setPadding(dp(20)+left, dp(12)+top, dp(20)+right, dp(14)+bottom);
            return insets;
        });
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        TextView header = label("Cep Mikrofon", 23, 0xffffffff, true);
        header.setBackground(round(0xff101312, 19, 0));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, dp(60));
        hp.leftMargin = dp(2); hp.rightMargin = dp(2);
        root.addView(header,hp);
        space(root,42);
        mic = new MicView(this);
        int diameter = Math.min(Math.min(dp(275), getResources().getDisplayMetrics().widthPixels-dp(56)), Math.max(dp(136),getResources().getDisplayMetrics().heightPixels-dp(345)));
        root.addView(mic,new LinearLayout.LayoutParams(diameter,diameter));
        space(root,16);
        status = label("Konuşmak için basılı tut",14,GREEN,true);
        root.addView(status,new LinearLayout.LayoutParams(-1,dp(24)));
        space(root,19);
        signature = label("Muhammed Yusuf OLGUN",15,0xffc5cbc7,false);
        root.addView(signature,new LinearLayout.LayoutParams(-1,dp(25)));
        root.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));
        targetLabel = label("Cihaz seçilmedi",14,0xff45534d,false);
        targetLabel.setSingleLine(true); targetLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(targetLabel,new LinearLayout.LayoutParams(-1,dp(25)));
        connection = label("Cihaz seç / Bağlantı",15,GREEN,true);
        connection.setBackground(round(0xfff2f9f5,12,0xffcfe6d7));
        connection.setClickable(true); connection.setFocusable(true);
        connection.setOnClickListener(v -> chooseConnection());
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1,dp(47)); cp.topMargin=dp(6);
        root.addView(connection,cp);
        setContentView(root);
        root.requestApplyInsets();
    }

    private boolean bluetoothPermission() {
        return Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean supportedBluetooth(AudioDeviceInfo d) {
        int type = d.getType();
        return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
               (Build.VERSION.SDK_INT >= 31 &&
                       (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER));
    }
    private List<AudioDeviceInfo> bluetoothOutputs() {
        List<AudioDeviceInfo> out = new ArrayList<>();
        if (!bluetoothPermission()) return out;
        for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if (supportedBluetooth(d)) out.add(d);
        return out;
    }
    private String deviceName(AudioDeviceInfo d) {
        return d.getProductName().toString();
    }
    private void restoreBluetooth() {
        if (browser != null || wifiMode || !bluetoothPermission()) return;
        String remembered = prefs.getString("bt_name", "");
        if (remembered.isEmpty()) return;
        for (AudioDeviceInfo d : bluetoothOutputs())
            if (deviceName(d).equals(remembered)) { selected = d; return; }
    }
    private void updateStatus() {
        if (targetLabel == null) return;
        if (browser != null) {
            targetLabel.setText(browser.connected() ? "Tarayıcı • eşleşti" : "Tarayıcı • bağlantı bekleniyor");
            status.setText(holding ? "Canlı yayın" : "Konuşmak için basılı tut");
            connection.setText("Tarayıcı bağlantısı");
        } else if (receiver != null) {
            targetLabel.setText(receiver.paired() ? "Wi-Fi alıcı • eşleşti" : "Wi-Fi alıcı modu");
            status.setText("Ses bekleniyor");
            connection.setText("Alıcı bilgileri");
            mic.active = false; mic.invalidate();
        } else {
            targetLabel.setText(wifiMode && !host.isEmpty() ? "Wi-Fi · " + host :
                selected != null ? "Bluetooth · " + deviceName(selected) : "Cihaz seçilmedi");
            status.setText(holding ? "Canlı yayın" : "Konuşmak için basılı tut");
            connection.setText("Cihaz seç / Bağlantı");
        }
    }
    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void chooseConnection() {
        releasePress();
        if (receiver != null) { receiverInfo(); return; }
        if (browser != null) { browserInfo(); return; }
        new AlertDialog.Builder(this).setTitle("Cihaz bağlantısı")
            .setItems(new String[]{"Tarayıcı (bilgisayara kurulum gerekmez)","Bluetooth hoparlör / kulaklık","Wi-Fi cihaz tanımla","Wi-Fi alıcı modu","Eski Windows alıcısı (22 karakter)"}, (d, which) -> {
                if (which == 0) startBrowser();
                else if (which == 1) chooseBluetooth();
                else if (which == 2) chooseWifi();
                else if(which==3) startReceiver();
                else chooseLegacyWifi();
            }).setNegativeButton("Kapat", null).show();
    }
    private void chooseBluetooth() {
        if (!bluetoothPermission()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, ASK_BT);
            return;
        }
        List<AudioDeviceInfo> outputs = bluetoothOutputs();
        if (outputs.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Bluetooth ses cihazı")
              .setMessage("Hoparlörünüzü veya kulaklığınızı Android Bluetooth ayarlarından eşleştirip medya sesi için bağlayın. Sonra tekrar cihazı seçin.")
              .setPositiveButton("Bluetooth ayarları", (d,w) -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)))
              .setNegativeButton("Kapat", null).show();
            return;
        }
        String[] names = new String[outputs.size()];
        for (int i=0;i<names.length;i++) names[i]=deviceName(outputs.get(i));
        new AlertDialog.Builder(this).setTitle("Bluetooth çıkışını seç")
            .setItems(names, (d,w) -> {
                selected = outputs.get(w); wifiMode = false;
                prefs.edit().putBoolean("wifi_mode", false).putString("bt_name", names[w]).apply();
                updateStatus();
            }).setNeutralButton("Bluetooth ayarları", (d,w) -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)))
            .setNegativeButton("Kapat", null).show();
    }
    private void chooseWifi() {
        if(WifiAudio.address(this)==null){toast("Önce Wi-Fi ağına bağlanın");return;}
        LinearLayout area=new LinearLayout(this);area.setOrientation(LinearLayout.VERTICAL);
        area.setPadding(dp(24),dp(12),dp(24),0);
        TextView help=label("Alıcı cihazdaki 4 karakterli kodu girin. Cihaz aynı Wi-Fi ağından otomatik bulunur.",14,INK,false);
        help.setGravity(Gravity.START);area.addView(help);
        EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Örn. A7K2");
        input.setTextSize(30);input.setGravity(Gravity.CENTER);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.AllCaps(),new android.text.InputFilter.LengthFilter(4)});
        area.addView(input);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Wi-Fi cihaz tanımla").setView(area)
                .setPositiveButton("Eşleştir",null).setNegativeButton("İptal",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
            final String pin;
            try{pin=WifiPairing.normalize(input.getText().toString());}
            catch(Exception invalid){input.setError("4 karakterli alıcı kodu girin");return;}
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            dialog.setCancelable(false);input.setEnabled(false);help.setText("Yerel ağda alıcı aranıyor ve güvenli eşleştirme yapılıyor…");
            new Thread(()->{
                try{
                    String[] result=WifiAudio.pairByCode(this,pin);
                    runOnUiThread(()->{
                        if(isFinishing()||isDestroyed())return;
                        host=result[0];key=result[1];wifiMode=true;selected=null;
                        prefs.edit().putBoolean("wifi_mode",true).putString("host",host).putString("key",key).apply();
                        updateStatus();dialog.dismiss();toast("Wi-Fi cihazı eşleşti");
                    });
                }catch(Exception e){
                    runOnUiThread(()->{
                        if(isFinishing()||isDestroyed())return;
                        help.setText(e.getMessage()==null?"Eşleştirme başarısız":e.getMessage());
                        input.setEnabled(true);dialog.setCancelable(true);
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                    });
                }
            },"CepMikrofon-PairSender").start();
        }));dialog.show();
    }
    private void chooseLegacyWifi() {
        if (WifiAudio.address(this) == null) {
            toast("Önce Wi-Fi ağına bağlanın"); return;
        }
        LinearLayout area = new LinearLayout(this); area.setOrientation(LinearLayout.VERTICAL);
        area.setPadding(dp(24),dp(8),dp(24),0);
        TextView help = label("Eski Windows alıcısında gösterilen IP ve 22 karakterli kodu girin.",14,INK,false);
        help.setGravity(Gravity.START);
        EditText ip = new EditText(this);
        ip.setSingleLine(true); ip.setHint("Alıcının IPv4 adresi");
        ip.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        ip.setText(host);
        EditText secret = new EditText(this);
        secret.setSingleLine(true); secret.setHint("Alıcı kodu");
        secret.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        secret.setText(key);
        area.addView(help); area.addView(ip); area.addView(secret);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Eski Windows alıcısı").setView(area)
            .setPositiveButton("Kaydet", null).setNegativeButton("İptal", null).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b -> {
            try {
                String h = ip.getText().toString().trim(), k = secret.getText().toString().trim();
                WifiAudio.parseAddress(h); WifiAudio.decode(k);
                host = h; key = k; wifiMode = true; selected = null;
                prefs.edit().putBoolean("wifi_mode", true).putString("host", h).putString("key", k).apply();
                updateStatus(); dialog.dismiss();
            } catch (Exception e) { toast("Yerel IP adresini ve 22 karakterli alıcı kodunu kontrol edin"); }
        }));
        dialog.show();
    }
    private byte[] readAsset(String name) throws java.io.IOException {
        try (java.io.InputStream in = getAssets().open(name);
             java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] bytes = new byte[4096]; int n;
            while ((n=in.read(bytes))!=-1)out.write(bytes,0,n);
            return out.toByteArray();
        }
    }
    private void startBrowser() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, ASK_BROWSER_MIC); return;
        }
        String local = WifiAudio.address(this);
        if (local == null) { toast("Önce Wi-Fi ağına bağlanın"); return; }
        try {
            browserAddress=local;
            browser=new BrowserAudioServer(WifiAudio.parseAddress(local),readAsset("receiver.html"),readAsset("receiver.js"),
                () -> runOnUiThread(() -> {
                    if(browser!=null && !browser.connected() && holding)releasePress();
                    updateStatus();
                }));
            wifiMode=false; selected=null; updateStatus(); scanBrowserQr();
        } catch(Exception e) { browser=null; browserAddress=""; updateStatus(); toast("Tarayıcı açılamadı: "+e.getMessage()); }
    }
    private void scanBrowserQr(){
        if(browser==null)return;
        scanningBrowser=true;
        try{
            new IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                    .setPrompt("PC tarayıcısında "+browser.url()+" adresini açın ve QR kodu okutun.")
                    .setBeepEnabled(false).setOrientationLocked(true).initiateScan();
        }catch(Exception e){scanningBrowser=false;toast("Kamera açılamadı");browserInfo();}
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        IntentResult result=IntentIntegrator.parseActivityResult(requestCode,resultCode,data);
        if(result!=null){
            scanningBrowser=false;
            if(browser!=null && result.getContents()!=null){
                if(browser.approveQr(result.getContents()))toast("QR okundu, eşleştiriliyor");
                else{toast("Bu QR kodu geçersiz veya süresi dolmuş");browserInfo();}
            }else if(browser!=null)browserInfo();
            updateStatus();return;
        }
        super.onActivityResult(requestCode,resultCode,data);
    }
    private void browserInfo() {
        if(browser==null)return;
        if(!browserAddress.equals(WifiAudio.address(this))) {
            stopBrowser();toast("Wi-Fi adresi değişti. Tarayıcıyı yeniden açın.");return;
        }
        String data="Adres: "+browser.url();
        new AlertDialog.Builder(this).setTitle(browser.connected()?"Tarayıcı eşleşti":"Tarayıcı alıcı")
            .setMessage(data+"\n\nBilgisayarda Chrome/Edge ile adresi açın. QR kodu telefon kamerasıyla okutun; tarayıcıda Sesi aç'a tıklayın. Aynı güvenilir Wi-Fi ağında olun.")
            .setPositiveButton("QR tara",(d,w)->scanBrowserQr())
            .setNeutralButton("Adresi kopyala",(d,w)->{
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Cep Mikrofon tarayıcı",browser.url()));
                toast("Tarayıcı adresi kopyalandı");
            }).setNegativeButton("Tarayıcıyı kapat",(d,w)->stopBrowser()).show();
    }
    private void stopBrowser(){
        BrowserAudioServer old=browser;browser=null;browserAddress="";
        if(old!=null)old.close();
        updateStatus();
    }
    private void startReceiver() {
        if (WifiAudio.address(this) == null) { toast("Önce Wi-Fi ağına bağlanın"); return; }
        try {
            receiveCode = WifiPairing.newCode();
            receiver = new WifiAudio.Receiver(this, receiveCode, () -> runOnUiThread(() -> {
                receiver = null; updateStatus(); toast("Wi-Fi alıcı bağlantısı durdu");
            }));
            receiver.start(); updateStatus(); receiverInfo();
        } catch (Exception e) { receiver = null; toast("Wi-Fi alıcı açılamadı: " + e.getMessage()); }
    }
    private void receiverInfo() {
        if(WifiAudio.address(this)==null){stopReceiver();toast("Wi-Fi bağlantısı kesildi");return;}
        LinearLayout area=new LinearLayout(this);area.setOrientation(LinearLayout.VERTICAL);area.setPadding(dp(24),dp(12),dp(24),dp(10));
        TextView code=label(receiveCode,38,INK,true);code.setLetterSpacing(.12f);area.addView(code,new LinearLayout.LayoutParams(-1,dp(70)));
        TextView msg=label(receiver.paired()?"Bu alıcı eşleşti. Başka cihaz eşleştirmek için alıcıyı yeniden açın.":"Gönderen cihazda Wi-Fi cihaz tanımla bölümüne bu dört karakteri girin. Aynı Wi-Fi ağına bağlı olun.",14,INK,false);
        area.addView(msg);
        new AlertDialog.Builder(this).setTitle("Wi-Fi alıcı hazır").setView(area)
            .setPositiveButton("Tamam",null)
            .setNeutralButton("Kopyala",(d,w)->{
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Cep Mikrofon alıcı kodu",receiveCode));
                toast("Alıcı kodu kopyalandı");
            }).setNegativeButton("Alıcıyı kapat",(d,w)->stopReceiver()).show();
    }
    private void stopReceiver() {
        if (receiver != null) { receiver.close(); receiver = null; receiveCode = ""; }
        updateStatus();
    }

    private final Runnable beginAudio = () -> {
        if (holding && !engine.start(wifiMode ? null : selected, host, key, browser)) {
            releasePress(); toast("Ses çıkışı hazırlanıyor, tekrar basın");
        }
    };
    private void press() {
        if (holding) return;
        if (receiver != null) { toast("Alıcı modu açık"); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, ASK_MIC); return;
        }
        if (browser != null) {
            if(!browserAddress.equals(WifiAudio.address(this))){stopBrowser();toast("Wi-Fi adresi değişti");return;}
            if(!browser.connected()){browserInfo();return;}
        } else if ((!wifiMode && selected == null) || (wifiMode && host.isEmpty())) {
            chooseConnection(); return;
        }
        if (wifiMode && WifiAudio.address(this) == null) { toast("Wi-Fi bağlantısını kontrol edin"); return; }
        holding = true; mic.active = true; mic.invalidate(); updateStatus();
        Vibrator vibrator = getSystemService(Vibrator.class);
        if (vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE));
        }
        // Haptic pulse completes before we read mic input; never vibrate during PCM transmission.
        handler.postDelayed(beginAudio, 75);
    }
    private void releasePress() {
        holding = false; handler.removeCallbacks(beginAudio);
        if (engine != null) engine.stop();
        if (mic != null) { mic.active = false; mic.invalidate(); }
        updateStatus();
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED) {
            toast("Gerekli izin verilmedi"); return;
        }
        if (requestCode == ASK_BT) chooseBluetooth();
        if (requestCode == ASK_MIC) toast("Mikrofon hazır. Konuşmak için basılı tutun.");
        if (requestCode == ASK_BROWSER_MIC) startBrowser();
    }
    @Override protected void onPause() {
        releasePress(); if(!scanningBrowser)stopBrowser(); stopReceiver(); super.onPause();
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && holding) releasePress();
    }
    @Override protected void onDestroy() {
        releasePress(); stopBrowser(); stopReceiver();
        audio.unregisterAudioDeviceCallback(routeWatcher);
        super.onDestroy();
    }

    private final class MicView extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean active;
        MicView(Context c) { super(c); setContentDescription("Konuşmak için basılı tut"); setFocusable(true); }
        private void fill(Canvas c, int color, RectF r, float radius) {
            p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawRoundRect(r,radius,radius,p);
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float d = Math.min(getWidth(),getHeight()), x = getWidth()/2f, y = getHeight()/2f;
            c.save(); c.translate(x-d/2,y-d/2); c.scale(d/300f,d/300f);
            p.setShader(null); p.setStyle(Paint.Style.FILL);
            p.setColor(active ? 0xffceeedd : 0xffe0f2e8); c.drawCircle(150,150,148,p);
            p.setColor(active ? 0xff159b61 : 0xfff8fffb); c.drawCircle(150,150,139,p);
            p.setShader(new RadialGradient(120,105,172,
                active ? new int[]{0xffe4fff0,0xffa1d9b9} : new int[]{0xffffffff,0xffe1f4e9},
                null,Shader.TileMode.CLAMP));
            c.drawCircle(150,150,129,p); p.setShader(null);
            p.setColor(active ? 0xff107747 : 0xffbad8c7); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.6f);
            c.drawCircle(150,150,128,p); p.setStyle(Paint.Style.FILL);
            RectF body = new RectF(113,62,187,180);
            p.setShader(new LinearGradient(113,0,187,0,new int[]{0xff111a1e,0xff7d959b,0xff303d44,0xff111a1e},null,Shader.TileMode.CLAMP));
            c.drawRoundRect(body,37,37,p); p.setShader(null);
            p.setColor(0xff1d2a30); c.drawRoundRect(new RectF(119,69,181,145),31,31,p);
            p.setColor(0xff899da3);
            for (int row=0;row<13;row++) for (int col=0;col<10;col++) {
                float xx=124+col*5.8f+(row%2)*2.5f, yy=80+row*4.7f;
                float dx=(xx-150)/27f, dy=(yy-107)/33f;
                if(dx*dx+dy*dy<1f) c.drawCircle(xx,yy,1.45f,p);
            }
            fill(c,0xff5b7178,new RectF(122,151,178,168),5);
            p.setStyle(Paint.Style.STROKE); p.setColor(0xff26373b); p.setStrokeWidth(7.5f); p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(100,143,100,163,p); c.drawLine(200,143,200,163,p);
            c.drawArc(new RectF(100,113,200,213),0,180,false,p);
            c.drawLine(150,213,150,232,p); c.drawLine(122,233,178,233,p);
            p.setStyle(Paint.Style.FILL);
            if (active) {
                p.setColor(GREEN);
                for (int i=0;i<5;i++) {
                    float h = (i%2==0?9:17) + (i==2?9:0);
                    c.drawRoundRect(new RectF(218+i*6,150-h/2,221+i*6,150+h/2),2,2,p);
                }
            }
            c.restore();
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent event) {
            switch(event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: getParent().requestDisallowInterceptTouchEvent(true); press(); return true;
                case MotionEvent.ACTION_MOVE:
                    if (event.getX()<0 || event.getY()<0 || event.getX()>getWidth() || event.getY()>getHeight()) releasePress();
                    return true;
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: case MotionEvent.ACTION_POINTER_UP:
                    releasePress(); return true;
                default: return true;
            }
        }
        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode==KeyEvent.KEYCODE_DPAD_CENTER || keyCode==KeyEvent.KEYCODE_SPACE || keyCode==KeyEvent.KEYCODE_ENTER) {
                if (event.getRepeatCount()==0) press(); return true;
            }
            return super.onKeyDown(keyCode,event);
        }
        @Override public boolean onKeyUp(int keyCode,KeyEvent event) {
            if (keyCode==KeyEvent.KEYCODE_DPAD_CENTER || keyCode==KeyEvent.KEYCODE_SPACE || keyCode==KeyEvent.KEYCODE_ENTER) {
                releasePress(); return true;
            }
            return super.onKeyUp(keyCode,event);
        }
    }
}
