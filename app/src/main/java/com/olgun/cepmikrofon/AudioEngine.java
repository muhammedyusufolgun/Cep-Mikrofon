package com.olgun.cepmikrofon;

import android.content.Context;
import android.media.*;
import android.os.Process;
import android.os.SystemClock;

final class AudioEngine {
    static final int RATE = 48000;
    static final int FRAME = 960; // 10 ms, 48 kHz mono PCM 16 bit.
    private final Context context;
    private final Callback callback;
    private volatile Worker current;
    interface Callback { void ready(long pressId); void failed(long pressId, String message); }
    AudioEngine(Context c, Callback cb) { context = c; callback = cb; }

    // Stereo output uses the conventional Bluetooth media format. Capture remains mono.
    static AudioTrack makeTrack(AudioDeviceInfo preferred) {
        int min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) throw new IllegalStateException("48 kHz ses çıkışı kullanılamıyor");
        AudioTrack track = new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(Math.max(min, FRAME * 2 * 4))
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_NONE)
            .build();
        if (track.getState() != AudioTrack.STATE_INITIALIZED) {
            track.release();
            throw new IllegalStateException("Ses çıkışı başlatılamadı");
        }
        if (preferred != null) {
            // On some firmware revisions the default media route works even when
            // the preferred-device request is refused. Speech still requires verified routing.
            try { track.setPreferredDevice(preferred); }
            catch (RuntimeException ignored) { /* Verify the actual default route below. */ }
        }
        return track;
    }
    synchronized boolean start(AudioDeviceInfo device, long pressId) {
        if (current != null || !BluetoothRoute.supported(device)) return false;
        Worker w = new Worker(device, pressId);
        current = w;
        new Thread(w, "CepMikrofon-Live").start();
        return true;
    }
    synchronized void stop() {
        if (current != null) current.cancel();
    }
    private final class Worker implements Runnable {
        final AudioDeviceInfo device;
        final long pressId;
        volatile boolean running = true;
        private AudioTrack output;
        Worker(AudioDeviceInfo d, long id) { device = d; pressId = id; }

        synchronized void cancel() {
            running = false;
            if (output != null) {
                try { output.pause(); output.flush(); } catch (IllegalStateException ignored) {}
            }
        }
        private AudioTrack openVerifiedTrack(AudioDeviceInfo expected, AudioDeviceInfo preferred, long timeout) {
            AudioTrack candidate = null;
            boolean success = false;
            try {
                candidate = makeTrack(preferred);
                synchronized (this) {
                    if (!running) return null;
                    output = candidate;
                    candidate.play();
                }
                byte[] silence = new byte[FRAME * 2];
                long deadline = SystemClock.elapsedRealtime() + timeout;
                while (running && SystemClock.elapsedRealtime() < deadline) {
                    int written = candidate.write(silence,0,silence.length,AudioTrack.WRITE_NON_BLOCKING);
                    if (written < 0) return null;
                    if (BluetoothRoute.verified(expected,candidate.getRoutedDevice())) {
                        success = true;
                        return candidate;
                    }
                    SystemClock.sleep(15);
                }
            } catch (RuntimeException ignored) {
                // A second attempt can use Android's normal media device selection.
            } finally {
                if (!success && candidate != null) synchronized (this) {
                    if (output == candidate) output = null;
                    try { candidate.pause(); candidate.flush(); } catch (IllegalStateException ignored) {}
                    candidate.release();
                }
            }
            return null;
        }

        @android.annotation.SuppressLint("MissingPermission")
        @Override public void run() {
            AudioRecord mic = null;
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
                    .setBufferSizeInBytes(Math.max(min, FRAME * 4)).build();
                if (mic.getState() != AudioRecord.STATE_INITIALIZED)
                    throw new IllegalStateException("Mikrofon başlatılamadı");
                for (AudioDeviceInfo input : manager.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
                    if (input.getType() == AudioDeviceInfo.TYPE_BUILTIN_MIC) {
                        mic.setPreferredDevice(input); break;
                    }
                }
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
                track = openVerifiedTrack(fresh,fresh,2600);
                if (track == null && running) track = openVerifiedTrack(fresh,null,1800);
                if (!running) return;
                if (track == null)
                    throw new IllegalStateException("Eşleşme kayıtlı; seçili cihazın medya ses yolu açılamadı.");
                mic.startRecording();
                if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                    throw new IllegalStateException("Mikrofon başlatılamadı");
                if (!running) return;
                long settle = SystemClock.elapsedRealtime() + 600;
                byte[] warmup = new byte[FRAME * 2];
                while (running && !BluetoothRoute.verified(fresh,track.getRoutedDevice()) &&
                        SystemClock.elapsedRealtime() < settle) {
                    track.write(warmup,0,warmup.length,AudioTrack.WRITE_NON_BLOCKING);
                    SystemClock.sleep(15);
                }
                if (!running) return;
                if (!BluetoothRoute.verified(fresh,track.getRoutedDevice()))
                    throw new IllegalStateException("Mikrofon açıldığında Bluetooth medya bağlantısı değişti");
                // Drain stale capture frames after a route transition.
                byte[] discard = new byte[FRAME];
                for (int i=0;running && i<16;i++)
                    if (mic.read(discard,0,discard.length,AudioRecord.READ_NON_BLOCKING) <= 0) break;
                if (!running) return;
                callback.ready(pressId);
                byte[] frame = new byte[FRAME], stereo = new byte[FRAME * 2];
                while (running) {
                    int n = mic.read(frame, 0, frame.length, AudioRecord.READ_BLOCKING);
                    if (!running) break;
                    if (n < 0) throw new IllegalStateException("Mikrofon bağlantısı kesildi");
                    if (n != frame.length) continue;
                    AudioDeviceInfo routedNow = track.getRoutedDevice();
                    if (!BluetoothRoute.verified(fresh, routedNow))
                        throw new IllegalStateException("Bluetooth medya bağlantısı kesildi; cihaz kayıtlı kalır");
                    for (int i=0, j=0;i<frame.length;i+=2,j+=4) {
                        stereo[j] = stereo[j+2] = frame[i];
                        stereo[j+1] = stereo[j+3] = frame[i+1];
                    }
                    // Never play captured speech on an unverified or switched output.
                    if (running && BluetoothRoute.verified(fresh,track.getRoutedDevice()) &&
                            track.write(stereo,0,stereo.length,AudioTrack.WRITE_NON_BLOCKING) < 0 && running)
                        throw new IllegalStateException("Bluetooth ses çıkışı kesildi");
                }
            } catch (Exception e) {
                if (running) callback.failed(pressId, e.getMessage() == null ? "Ses bağlantısı kurulamadı" : e.getMessage());
            } finally {
                if (mic != null) {
                    try { mic.stop(); } catch (IllegalStateException ignored) {}
                    mic.release();
                }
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
