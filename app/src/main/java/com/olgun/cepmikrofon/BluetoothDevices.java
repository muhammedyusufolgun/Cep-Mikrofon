package com.olgun.cepmikrofon;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The Android bond is retained independently of the temporary audio port. */
@SuppressLint("MissingPermission") // The owner only calls these methods with BLUETOOTH_CONNECT granted.
final class BluetoothDevices implements AutoCloseable {
    static final class Choice {
        final String name, address;
        final BluetoothDevice bonded;
        AudioDeviceInfo route;
        Choice(String name, String address, BluetoothDevice bonded, AudioDeviceInfo route) {
            this.name = name; this.address = address; this.bonded = bonded; this.route = route;
        }
    }
    private final Context context;
    private final AudioManager audio;
    private final BluetoothAdapter adapter;
    private final Runnable changed;
    private BluetoothProfile a2dp, leAudio;
    private boolean requested, closed;
    private final BluetoothProfile.ServiceListener listener = new BluetoothProfile.ServiceListener() {
        @Override public void onServiceConnected(int type, BluetoothProfile proxy) {
            if (closed) { adapter.closeProfileProxy(type, proxy); return; }
            if (type == BluetoothProfile.A2DP) a2dp = proxy;
            else if (Build.VERSION.SDK_INT >= 31 && type == BluetoothProfile.LE_AUDIO) leAudio = proxy;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(changed);
        }
        @Override public void onServiceDisconnected(int type) {
            if (type == BluetoothProfile.A2DP) a2dp = null;
            else if (Build.VERSION.SDK_INT >= 31 && type == BluetoothProfile.LE_AUDIO) leAudio = null;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(changed);
        }
    };

    BluetoothDevices(Context context, AudioManager audio, Runnable changed) {
        this.context = context; this.audio = audio; this.changed = changed;
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        adapter = manager == null ? null : manager.getAdapter();
    }
    boolean enabled() {
        try { return adapter != null && adapter.isEnabled(); }
        catch (RuntimeException denied) { return false; }
    }
    void start() {
        if (!enabled() || requested || closed) return;
        try {
            requested = adapter.getProfileProxy(context, listener, BluetoothProfile.A2DP);
            if (Build.VERSION.SDK_INT >= 31)
                requested |= adapter.getProfileProxy(context, listener, BluetoothProfile.LE_AUDIO);
        } catch (RuntimeException ignored) { }
    }
    private List<BluetoothDevice> connected(int audioType) {
        BluetoothProfile profile = audioType == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ? a2dp : leAudio;
        if (profile == null) return Collections.emptyList();
        try { return profile.getConnectedDevices(); }
        catch (RuntimeException denied) { return Collections.emptyList(); }
    }
    private static Choice byAddress(List<Choice> choices, String address) {
        if (!RouteIdentity.known(address)) return null;
        for (Choice c : choices) if (RouteIdentity.sameAddress(c.address, address)) return c;
        return null;
    }
    private static Choice uniqueName(List<Choice> choices, String name, String address) {
        Choice result = null;
        for (Choice c : choices) {
            if (!RouteIdentity.nameFallback(c.name,c.address,name,address)) continue;
            if (result != null) return null;
            result = c;
        }
        return result;
    }
    List<Choice> list() {
        ArrayList<Choice> choices = new ArrayList<>();
        if (!enabled()) return choices;
        try {
            for (BluetoothDevice d : adapter.getBondedDevices()) {
                String n = d.getName();
                choices.add(new Choice(n == null || n.isEmpty() ? d.getAddress() : n, d.getAddress(), d, null));
            }
        } catch (RuntimeException ignored) {}
        List<AudioDeviceInfo> outputs = new ArrayList<>();
        for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if (BluetoothRoute.supported(d)) outputs.add(d);
        for (AudioDeviceInfo output : outputs) {
            String address = BluetoothRoute.address(output), name = BluetoothRoute.name(output);
            Choice match = byAddress(choices, address);
            if (match == null && !RouteIdentity.known(address)) {
                // Some phones expose a generic audio port. A single connected profile device
                // and a single output of that profile give an unambiguous mapping.
                int n = 0;
                for (AudioDeviceInfo other : outputs) if (other.getType() == output.getType()) n++;
                List<BluetoothDevice> profileDevices = connected(output.getType());
                if (n == 1 && profileDevices.size() == 1)
                    match = byAddress(choices, profileDevices.get(0).getAddress());
            }
            if (match == null) match = uniqueName(choices, name, address);
            if (match != null) {
                if (match.route == null || output.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
                    match.route = output;
            } else choices.add(new Choice(name, address, null, output));
        }
        choices.sort((a,b)-> {
            int ready = Boolean.compare(b.route != null, a.route != null);
            return ready != 0 ? ready : a.name.compareToIgnoreCase(b.name);
        });
        return choices;
    }
    static Choice resolve(List<Choice> list, String name, String address) {
        Choice exact = byAddress(list,address);
        return exact != null ? exact : uniqueName(list,name,address);
    }
    @Override public void close() {
        closed = true;
        if (adapter == null) return;
        try {
            if (a2dp != null) adapter.closeProfileProxy(BluetoothProfile.A2DP,a2dp);
            if (Build.VERSION.SDK_INT >= 31 && leAudio != null) adapter.closeProfileProxy(BluetoothProfile.LE_AUDIO,leAudio);
        } catch (RuntimeException ignored) {}
        a2dp = null; leAudio = null;
    }
}
