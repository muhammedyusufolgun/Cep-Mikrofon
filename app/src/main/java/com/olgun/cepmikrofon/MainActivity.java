package com.olgun.cepmikrofon;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothA2dp;
import android.companion.AssociationInfo;
import android.companion.AssociationRequest;
import android.companion.BluetoothDeviceFilter;
import android.companion.CompanionDeviceManager;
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

public final class MainActivity extends Activity {
    private static final int BG = 0xfffafcfb, GREEN = 0xff159b61;
    private static final int ASK_MIC = 10, ASK_BT = 11, ASK_BT_SELECT = 12, ASK_ASSOC = 13;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private AudioEngine engine;
    private MicView mic;
    private TextView targetLabel, status, signature, connection;
    private android.content.SharedPreferences prefs;
    private BluetoothDevices devices;
    private BluetoothDevices.Choice selected;
    private boolean holding, transmitting, destroyed;
    private long pressId, waitUntil, lastConnectRequest;
    private String pendingAssociation = "";
    private boolean receiverRegistered;
    private final BroadcastReceiver btWatcher = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent event) { refreshBluetooth(); }
    };
    private final AudioDeviceCallback routeWatcher = new AudioDeviceCallback() {
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) { refreshBluetooth(); }
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added) { refreshBluetooth(); }
    };

    private void refreshBluetooth() {
        if (destroyed || devices == null) return;
        if (bluetoothPermission()) devices.start();
        restoreBluetooth();
        updateStatus();
    }

    private void registerBluetoothEvents() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(btWatcher, filter, Context.RECEIVER_EXPORTED);
        else registerReceiver(btWatcher, filter);
        receiverRegistered = true;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        audio = getSystemService(AudioManager.class);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        prefs = getSharedPreferences("cep_mikrofon", MODE_PRIVATE);
        // Remove obsolete connection settings without discarding a saved Bluetooth device.
        prefs.edit().remove("wifi_mode").remove("host").remove("key").apply();
        engine = new AudioEngine(this, new AudioEngine.Callback() {
            @Override public void ready(long id) { runOnUiThread(() -> {
                if (holding && id == pressId) {
                    transmitting = true; mic.active = true; mic.invalidate(); updateStatus();
                }
            }); }
            @Override public void failed(long id, String error) { runOnUiThread(() -> {
                if (holding && id == pressId) { releasePress(); refreshBluetooth(); toast(error); }
            }); }
        });
        devices = new BluetoothDevices(this, audio, this::refreshBluetooth);
        buildUi();
        registerBluetoothEvents();
        audio.registerAudioDeviceCallback(routeWatcher, handler);
        refreshBluetooth();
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
        root.addView(status,new LinearLayout.LayoutParams(-1,-2));
        space(root,19);
        signature = label("Muhammed Yusuf OLGUN",15,0xffc5cbc7,false);
        root.addView(signature,new LinearLayout.LayoutParams(-1,dp(25)));
        root.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));
        targetLabel = label("",14,0xff45534d,false);
        targetLabel.setVisibility(View.GONE);
        targetLabel.setMaxLines(2); targetLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(targetLabel,new LinearLayout.LayoutParams(-1,-2));
        connection = label("Cihaz Seç / Bağlantı",15,GREEN,true);
        connection.setBackground(round(0xfff2f9f5,12,0xffcfe6d7));
        connection.setClickable(true); connection.setFocusable(true);
        connection.setOnClickListener(v -> { releasePress(); chooseBluetooth(); });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1,dp(47)); cp.topMargin=dp(6);
        root.addView(connection,cp);
        setContentView(root);
        root.requestApplyInsets();
    }

    private boolean bluetoothPermission() {
        return Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    private List<BluetoothDevices.Choice> choices() {
        if (!bluetoothPermission()) return new ArrayList<>();
        try { return devices.list(); }
        catch (RuntimeException ignored) { return new ArrayList<>(); }
    }

    private void rememberBluetooth(BluetoothDevices.Choice choice) {
        selected = choice;
        prefs.edit().putString("bt_name", choice.name)
                .putString("bt_address", choice.address).remove("bt_type").apply();
    }

    private void restoreBluetooth() {
        String name = prefs.getString("bt_name", ""), address = prefs.getString("bt_address", "");
        if (name.isEmpty() && address.isEmpty()) { selected = null; return; }
        selected = BluetoothDevices.resolve(choices(), name, address);
        // Persist a stable address discovered for a previously saved name.
        if (selected != null && !RouteIdentity.known(address) && RouteIdentity.known(selected.address))
            rememberBluetooth(selected);
    }

    private void updateStatus() {
        if (targetLabel == null || prefs == null) return;
        String name = prefs.getString("bt_name", "");
        String target = selected != null ?
                (selected.route != null ? "Bluetooth · " : "Eşleşti · ") + selected.name +
                        (selected.route == null ? " (Medya bekleniyor)" : "") :
                !name.isEmpty() ? "Bağlantı bekleniyor · " + name : "";
        targetLabel.setText(target);
        targetLabel.setVisibility(target.isEmpty() ? View.GONE : View.VISIBLE);
        status.setText(holding ? (transmitting ? "Canlı yayın" :
                selected == null || selected.route == null ? "Bluetooth medya bağlantısı bekleniyor…" :
                        "Ses bağlantısı hazırlanıyor…") : "Konuşmak için basılı tut");
    }
    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
    private void openBluetoothSettings() {
        startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    private void chooseBluetooth() {
        if (!bluetoothPermission()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, ASK_BT_SELECT);
            return;
        }
        List<BluetoothDevices.Choice> list = choices();
        if (list.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Bluetooth Hoparlör / Kulaklık")
              .setMessage(devices.enabled() ? "Eşleşmiş Bluetooth cihazı bulunamadı." : "Bluetooth kapalı.")
              .setPositiveButton("Bluetooth ayarları", (d,w) -> openBluetoothSettings())
              .setNegativeButton("Kapat", null).show();
            return;
        }
        String[] names = new String[list.size()];
        for (int i=0;i<names.length;i++) {
            BluetoothDevices.Choice c = list.get(i);
            names[i] = c.name + (c.route != null ? " · Medya bağlı" : " · Eşleşti, medya kapalı");
        }
        new AlertDialog.Builder(this).setTitle("Bluetooth Hoparlör / Kulaklık")
            .setItems(names, (d,w) -> {
                rememberBluetooth(list.get(w));
                refreshBluetooth();
                if (selected != null && selected.route == null) showReconnect(selected);
            }).setNeutralButton("Bluetooth ayarları", (d,w) -> openBluetoothSettings())
            .setNegativeButton("Kapat", null).show();
    }

    private void showReconnect(BluetoothDevices.Choice choice) {
        if (choice.bonded == null) { toast("Kayıtlı cihazın medya bağlantısı bekleniyor"); return; }
        if (BluetoothConnect.associated(this, choice.address)) {
            requestReconnect(choice, true);
            return;
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
            .setTitle(choice.name)
            .setNegativeButton("Kapat", null);
        if (BluetoothConnect.supported(this)) {
            dialog.setMessage("Cihaz zaten eşleşmiş; medya sesi bağlı değil. Otomatik yeniden bağlanma için Cep Mikrofon'a bir defa cihaz erişimi verin.")
                .setPositiveButton("Bağlantı izni", (d,w) -> associate(choice))
                .setNeutralButton("Bluetooth ayarları", (d,w) -> openBluetoothSettings());
        } else {
            dialog.setMessage("Cihaz zaten eşleşmiş. Bluetooth ayarlarından mevcut cihazın Medya sesi bağlantısını açın; tekrar eşleştirme gerekmez.")
                .setPositiveButton("Bluetooth ayarları", (d,w) -> openBluetoothSettings());
        }
        dialog.show();
    }

    private void requestReconnect(BluetoothDevices.Choice choice, boolean explicit) {
        if (choice == null || choice.bonded == null || choice.route != null ||
                !BluetoothConnect.associated(this, choice.address)) return;
        long now = SystemClock.elapsedRealtime();
        if (lastConnectRequest != 0 && now - lastConnectRequest < 3500) return;
        lastConnectRequest = now;
        if (explicit) toast("Kayıtlı cihaza medya bağlantısı isteniyor");
        new Thread(() -> {
            boolean accepted = BluetoothConnect.request(this,choice.bonded);
            runOnUiThread(() -> {
                if (destroyed) return;
                refreshBluetooth();
                if (explicit && !accepted && (selected == null || selected.route == null))
                    toast("Medya bağlantısı açılamadı. Bluetooth ayarlarını kontrol edin.");
            });
        }, "CepMikrofon-Reconnect").start();
    }

    private void associate(BluetoothDevices.Choice choice) {
        if (Build.VERSION.SDK_INT < 37 || !BluetoothConnect.supported(this) ||
                choice.bonded == null || !RouteIdentity.known(choice.address)) return;
        CompanionDeviceManager manager = getSystemService(CompanionDeviceManager.class);
        if (manager == null) { openBluetoothSettings(); return; }
        if (!pendingAssociation.isEmpty()) return;
        String address = choice.address;
        pendingAssociation = address;
        AssociationRequest request = new AssociationRequest.Builder()
                .addDeviceFilter(new BluetoothDeviceFilter.Builder().setAddress(address).build())
                .setSingleDevice(true).build();
        try {
            manager.associate(request, new CompanionDeviceManager.Callback() {
                @Override public void onAssociationPending(IntentSender sender) {
                    if (destroyed || !address.equals(pendingAssociation)) return;
                    try { startIntentSenderForResult(sender,ASK_ASSOC,null,0,0,0); }
                    catch (IntentSender.SendIntentException failed) {
                        pendingAssociation = ""; toast("Bağlantı izni açılamadı");
                    }
                }
                @Override public void onAssociationCreated(AssociationInfo info) {
                    if (destroyed || !address.equals(pendingAssociation)) return;
                    pendingAssociation = "";
                    refreshBluetooth();
                    if (selected != null && RouteIdentity.sameAddress(address,selected.address))
                        requestReconnect(selected,true);
                }
                @Override public void onFailure(CharSequence error) {
                    if (destroyed || !address.equals(pendingAssociation)) return;
                    pendingAssociation = "";
                    toast("Cihaz kayıtlı; bağlantı izni verilmedi");
                }
            }, handler);
        } catch (RuntimeException denied) {
            pendingAssociation = "";
            toast("Bağlantı izni açılamadı. Bluetooth ayarlarını kullanın.");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode == ASK_ASSOC) {
            if (resultCode != RESULT_OK) pendingAssociation = "";
            else if (!pendingAssociation.isEmpty() && BluetoothConnect.associated(this,pendingAssociation)) {
                String address = pendingAssociation;
                pendingAssociation = "";
                refreshBluetooth();
                if (selected != null && RouteIdentity.sameAddress(address,selected.address))
                    requestReconnect(selected,true);
            }
        }
    }

    private final Runnable beginAudio = new Runnable() {
        @Override public void run() {
            if (!holding || destroyed) return;
            restoreBluetooth(); updateStatus();
            if (selected != null && selected.route != null && engine.start(selected.route,pressId)) return;
            if (SystemClock.elapsedRealtime() < waitUntil) { handler.postDelayed(this,150); return; }
            releasePress();
            toast("Cihaz kayıtlı; medya sesi bağlı değil veya ses yolu açılamadı.");
        }
    };
    private void press() {
        if (holding) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, ASK_MIC); return;
        }
        if (!bluetoothPermission()) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, ASK_BT); return;
        }
        refreshBluetooth();
        if (prefs.getString("bt_name", "").isEmpty()) {
            List<BluetoothDevices.Choice> list = choices();
            BluetoothDevices.Choice only = null;
            int ready = 0;
            for (BluetoothDevices.Choice c : list) if (c.route != null) { only = c; ready++; }
            if (ready == 1) rememberBluetooth(only);
            else if (ready == 0 && list.size() == 1) rememberBluetooth(list.get(0));
        }
        if (prefs.getString("bt_name", "").isEmpty()) {
            toast("Cihaz Seç / Bağlantı bölümünden kayıtlı Bluetooth cihazını seçin."); return;
        }
        holding = true; transmitting = false; pressId++;
        waitUntil = SystemClock.elapsedRealtime() + 5000;
        mic.active = false; mic.invalidate(); updateStatus();
        requestReconnect(selected,false);
        Vibrator vibrator = getSystemService(Vibrator.class);
        if (vibrator != null && vibrator.hasVibrator())
            vibrator.vibrate(VibrationEffect.createOneShot(12,VibrationEffect.DEFAULT_AMPLITUDE));
        // Haptic pulse completes before audio capture.
        handler.postDelayed(beginAudio,75);
    }
    private void releasePress() {
        holding = false; transmitting = false; handler.removeCallbacks(beginAudio);
        if (engine != null) engine.stop();
        if (mic != null) { mic.active = false; mic.invalidate(); }
        updateStatus();
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED) {
            toast("Gerekli izin verilmedi"); return;
        }
        if (requestCode == ASK_BT_SELECT) chooseBluetooth();
        if (requestCode == ASK_BT) { refreshBluetooth(); toast("Bluetooth izni verildi. Konuşmak için yeniden basılı tutun."); }
        if (requestCode == ASK_MIC) toast("Mikrofon hazır. Konuşmak için basılı tutun.");
    }
    @Override protected void onResume() {
        super.onResume();
        refreshBluetooth();
        updateStatus();
    }
    @Override protected void onPause() {
        releasePress(); super.onPause();
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && holding) releasePress();
    }
    @Override protected void onDestroy() {
        destroyed = true;
        releasePress();
        if (receiverRegistered) unregisterReceiver(btWatcher);
        audio.unregisterAudioDeviceCallback(routeWatcher);
        if (devices != null) devices.close();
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
