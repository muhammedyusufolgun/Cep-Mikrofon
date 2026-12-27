package com.olgun.cepmikrofon;

import android.content.Context;
import android.media.*;
import android.os.Process;
import android.os.SystemClock;

final class AudioEngine {
    static final int RATE = 48000;
    private final Context context;
    private final Callback callback;
    private volatile Worker current;
    interface Callback { void ready(long pressId); void failed(long pressId, String message); }
    AudioEngine(Context c, Callback cb) { context = c; callback = cb; }

    static AudioTrack makeTrack(AudioDeviceInfo preferred) {
        int min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) throw new IllegalStateException("48 kHz ses çıkışı kullanılamıyor");
        AudioTrack track = new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(Math.max(min, WifiAudio.FRAME * 3))
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build();
        if (track.getState() != AudioTrack.STATE_INITIALIZED ||
                (preferred != null && !track.setPreferredDevice(preferred))) {
            track.release();
            throw new IllegalStateException("Ses çıkışı başlatılamadı");
        }
        return track;
    }
    synchronized boolean start(AudioDeviceInfo device, String host, String key, long pressId) {
        if (current != null) return false;
        Worker w = new Worker(device, host, key, pressId);
        current = w;
        new Thread(w, "CepMikrofon-Live").start();
        return true;
    }
    synchronized void stop() {
        if (current != null) current.cancel();
    }
    private final class Worker implements Runnable {
        final AudioDeviceInfo device;
        final String host, key;
        final long pressId;
        volatile boolean running = true;
        private AudioTrack output;
        Worker(AudioDeviceInfo d, String h, String k, long id) { device = d; host = h; key = k; pressId = id; }

        synchronized void cancel() {
            running = false;
            if (output != null) {
                try { output.pause(); output.flush(); } catch (IllegalStateException ignored) {}
            }
        }
        @android.annotation.SuppressLint("MissingPermission")
        @Override public void run() {
            AudioRecord mic = null;
            WifiAudio.Sender wifi = null;
            AudioTrack track = null;
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
                int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                if (min <= 0) throw new IllegalStateException("48 kHz mikrofon kullanılamıyor");
                AudioManager manager = context.getSystemService(AudioManager.class);
                String unprocessed = manager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED);
                int source = "true".equals(unprocessed) ? MediaRecorder.AudioSource.UNPROCESSED : MediaRecorder.AudioSource.VOICE_RECOGNITION;
                mic = new AudioRecord.Builder().setAudioSource(source)
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                    .setBufferSizeInBytes(Math.max(min, WifiAudio.FRAME * 4)).build();
                if (mic.getState() != AudioRecord.STATE_INITIALIZED)
                    throw new IllegalStateException("Mikrofon başlatılamadı");
                for (AudioDeviceInfo input : manager.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
                    if (input.getType() == AudioDeviceInfo.TYPE_BUILTIN_MIC) {
                        mic.setPreferredDevice(input); break;
                    }
                }
                if (device == null) wifi = new WifiAudio.Sender(context, host, key);
                else {
                    // Resolve the current Android audio port before opening the output.
                    AudioDeviceInfo fresh = null;
                    int matches = 0;
                    for (AudioDeviceInfo candidate : manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                        if (BluetoothRoute.matches(device, candidate)) {
                            if (candidate.getId() == device.getId()) { fresh = candidate; matches = 1; break; }
                            fresh = candidate; matches++;
                        }
                    }
                    if (fresh == null || matches != 1)
                        throw new IllegalStateException("Bluetooth medya bağlantısı hazır değil");
                    track = makeTrack(fresh);
                    synchronized (this) {
                        if (!running) return;
                        output = track;
                        track.play();
                    }
                    // Verify routing using silence before sending speech.
                    byte[] silent = new byte[WifiAudio.FRAME];
                    long deadline = SystemClock.elapsedRealtime() + 2000;
                    while (running && SystemClock.elapsedRealtime() < deadline) {
                        int written = track.write(silent, 0, silent.length, AudioTrack.WRITE_NON_BLOCKING);
                        if (written < 0 && running)
                            throw new IllegalStateException("Bluetooth medya çıkışı başlatılamadı");
                        if (BluetoothRoute.matches(fresh, track.getRoutedDevice())) break;
                        SystemClock.sleep(12);
                    }
                    AudioDeviceInfo routed = track.getRoutedDevice();
                    if (!running) return;
                    if (!BluetoothRoute.matches(fresh, routed))
                        throw new IllegalStateException("Medya sesi cihaza yönlendirilemedi. Bluetooth medya bağlantısını kontrol edin.");
                }
                if (!running) return;
                mic.startRecording();
                if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                    throw new IllegalStateException("Mikrofon başlatılamadı");
                if (!running) return;
                callback.ready(pressId);
                byte[] frame = new byte[WifiAudio.FRAME];
                while (running) {
                    int n = mic.read(frame, 0, frame.length, AudioRecord.READ_BLOCKING);
                    if (!running) break;
                    if (n < 0) throw new IllegalStateException("Mikrofon bağlantısı kesildi");
                    if (n != frame.length) continue;
                    if (wifi != null) wifi.send(WifiAudio.SOUND, frame);
                    else {
                        AudioDeviceInfo routed = track.getRoutedDevice();
                        if (!BluetoothRoute.matches(device, routed))
                            throw new IllegalStateException("Bluetooth medya bağlantısı kesildi; cihaz kayıtlı kalır");
                        if (running && track.write(frame, 0, frame.length, AudioTrack.WRITE_NON_BLOCKING) < 0 && running)
                            throw new IllegalStateException("Bluetooth ses çıkışı kesildi");
                    }
                }
            } catch (Exception e) {
                if (running) callback.failed(pressId, e.getMessage() == null ? "Ses bağlantısı kurulamadı" : e.getMessage());
            } finally {
                if (mic != null) {
                    try { mic.stop(); } catch (IllegalStateException ignored) {}
                    mic.release();
                }
                if (wifi != null) wifi.close();
                synchronized (this) {
                    if (track != null) {
                        try { track.pause(); track.flush(); } catch (IllegalStateException ignored) {}
                        track.release();
                    }
                    output = null;
                }
                synchronized (AudioEngine.this) { if (current == this) current = null; }
            }
        }
    }
}
