package com.olgun.cepmikrofon;

import android.content.Context;
import android.media.AudioTrack;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Base64;

import java.net.*;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** LAN-only, encrypted low-latency PCM. No external service. */
final class WifiAudio {
    static final int PORT = 46581;
    static final int FRAME = 960; // 10 ms, mono 48 kHz, signed 16-bit PCM
    static final int MAGIC = 0x434D3031;
    static final int HEADER = 17;
    static final byte SOUND = 1, STOP = 2;
    private static final SecureRandom RANDOM = new SecureRandom();

    static String newCode() {
        byte[] key = new byte[16];
        RANDOM.nextBytes(key);
        return Base64.encodeToString(key, Base64.NO_WRAP | Base64.URL_SAFE | Base64.NO_PADDING);
    }
    static byte[] decode(String code) {
        byte[] key = Base64.decode(code.trim(), Base64.NO_WRAP | Base64.URL_SAFE | Base64.NO_PADDING);
        if (key.length != 16) throw new IllegalArgumentException("Geçersiz alıcı kodu");
        return key;
    }

    static Network wifi(Context c) {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities cap = cm.getNetworkCapabilities(n);
            if (cap != null && cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return n;
        }
        return null;
    }
    static String address(Context c) {
        Network network = wifi(c);
        if (network == null) return null;
        LinkProperties lp = c.getSystemService(ConnectivityManager.class).getLinkProperties(network);
        if (lp == null) return null;
        for (LinkAddress a : lp.getLinkAddresses())
            if (a.getAddress() instanceof Inet4Address) return a.getAddress().getHostAddress();
        return null;
    }
    static Inet4Address parseAddress(String address) throws Exception {
        String[] parts = address.trim().split("\\.", -1);
        if (parts.length != 4) throw new IllegalArgumentException("IPv4 adresi gerekli");
        byte[] bytes = new byte[4];
        for (int i = 0; i < 4; i++) {
            if (!parts[i].matches("[0-9]{1,3}")) throw new IllegalArgumentException("IP adresi geçersiz");
            int n = Integer.parseInt(parts[i]);
            if (n > 255) throw new IllegalArgumentException("IP adresi geçersiz");
            bytes[i] = (byte)n;
        }
        Inet4Address ip = (Inet4Address)InetAddress.getByAddress(bytes);
        if (ip.isAnyLocalAddress() || ip.isLoopbackAddress() || ip.isMulticastAddress()
                || !ip.isSiteLocalAddress()) throw new IllegalArgumentException("Yerel ağ IP adresi gerekli");
        return ip;
    }

    static String[] pairByCode(Context context,String code)throws Exception {
        String pin=WifiPairing.normalize(code);
        Network network=wifi(context);
        if(network==null)throw new IllegalStateException("Wi-Fi bağlı değil");
        java.util.List<InetAddress> targets=new java.util.ArrayList<>();
        targets.add(InetAddress.getByName("255.255.255.255"));
        LinkProperties lp=context.getSystemService(ConnectivityManager.class).getLinkProperties(network);
        if(lp!=null)for(LinkAddress link:lp.getLinkAddresses()){
            if(!(link.getAddress() instanceof Inet4Address))continue;
            int bits=link.getPrefixLength();if(bits<1||bits>30)continue;
            byte[] raw=link.getAddress().getAddress();
            int value=ByteBuffer.wrap(raw).getInt(), mask=-1<<(32-bits);
            targets.add(InetAddress.getByAddress(ByteBuffer.allocate(4).putInt(value|~mask).array()));
        }
        java.util.List<InetAddress> candidates;
        try(DatagramSocket socket=new DatagramSocket(null)){
            network.bindSocket(socket);socket.bind(new InetSocketAddress(0));
            candidates=WifiPairing.discover(socket,targets);
        }
        for(InetAddress candidate:candidates){
            try(Socket socket=network.getSocketFactory().createSocket()){
                socket.connect(new InetSocketAddress(candidate,WifiPairing.PAIR_PORT),1800);
                socket.setSoTimeout(5000);socket.setTcpNoDelay(true);
                byte[] paired=WifiPairing.exchange(socket,pin,true);
                if(socket.getInputStream().read()!=0x7f){java.util.Arrays.fill(paired,(byte)0);continue;}
                String encoded=Base64.encodeToString(paired, Base64.NO_WRAP|Base64.URL_SAFE|Base64.NO_PADDING);
                java.util.Arrays.fill(paired,(byte)0);
                return new String[]{candidate.getHostAddress(),encoded};
            }catch(Exception ignored){}
        }
        throw new IllegalStateException(candidates.isEmpty()?"Alıcı bulunamadı. İki cihaz aynı Wi-Fi ağında olmalı.":"Kod doğrulanamadı veya alıcı zaten eşleşmiş.");
    }

    private static byte[] crypt(int mode, SecretKeySpec key, byte[] header, byte[] bytes) throws Exception {
        byte[] nonce = new byte[12];
        System.arraycopy(header, 4, nonce, 0, 12);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(128, nonce));
        cipher.updateAAD(header);
        return cipher.doFinal(bytes);
    }

    static final class Sender implements AutoCloseable {
        private final DatagramSocket socket;
        private final SecretKeySpec key;
        private final long session = RANDOM.nextLong();
        private int sequence;
        Sender(Context context, String host, String code) throws Exception {
            InetAddress remote = parseAddress(host);
            key = new SecretKeySpec(decode(code), "AES");
            Network wifi = wifi(context);
            if (wifi == null) throw new IllegalStateException("Wi-Fi bağlı değil");
            DatagramSocket s = new DatagramSocket();
            try {
                wifi.bindSocket(s);
                s.connect(remote, PORT);
                socket = s;
            } catch (Exception e) { s.close(); throw e; }
        }
        void send(byte type, byte[] pcm) throws Exception {
            byte[] header = ByteBuffer.allocate(HEADER)
                    .putInt(MAGIC).putLong(session).putInt(sequence++).put(type).array();
            byte[] encrypted = crypt(Cipher.ENCRYPT_MODE, key, header, pcm);
            byte[] payload = new byte[header.length + encrypted.length];
            System.arraycopy(header, 0, payload, 0, header.length);
            System.arraycopy(encrypted, 0, payload, header.length, encrypted.length);
            socket.send(new DatagramPacket(payload, payload.length));
        }
        @Override public void close() {
            try {
                for (int i = 0; i < 3; i++) send(STOP, new byte[0]);
            } catch (Exception ignored) {}
            socket.close();
        }
    }

    static final class Receiver implements AutoCloseable {
        private final DatagramSocket socket;
        private volatile SecretKeySpec key;
        private final WifiPairing.Server pairing;
        private final AudioTrack track;
        private final Runnable ended;
        private final Map<Long,Integer> retired = new LinkedHashMap<>();
        private volatile boolean running = true;
        private Thread thread;
        Receiver(Context context, String code, Runnable ended) throws Exception {
            this.ended = ended;
            String local = address(context);
            if (local == null) throw new IllegalStateException("Wi-Fi bağlı değil");
            DatagramSocket s = new DatagramSocket(null);
            AudioTrack t = null;
            WifiPairing.Server pair=null;
            try {
                s.bind(new InetSocketAddress(parseAddress(local), PORT));
                s.setSoTimeout(40);
                t = AudioEngine.makeTrack(null);
                pair=new WifiPairing.Server(parseAddress(local),code,k -> key=new SecretKeySpec(k,"AES"));
                socket = s; track = t; pairing=pair;
            } catch (Exception e) { s.close(); if (t != null) t.release(); if(pair!=null)pair.close(); throw e; }
        }
        boolean paired(){return pairing.paired();}
        void start() {
            pairing.start();
            thread = new Thread(this::loop, "CepMikrofon-Wifi");
            thread.start();
        }
        private void silence() {
            try { track.pause(); track.flush(); } catch (IllegalStateException ignored) {}
        }
        private void retire(long session, int seq) {
            retired.put(session, seq);
            if (retired.size() > 1024) retired.remove(retired.keySet().iterator().next());
        }
        private void loop() {
            Long active = null;
            int last = -1;
            long heard = 0;
            byte[] buf = new byte[HEADER + FRAME + 16];
            try {
                while (running) {
                    if (active != null && android.os.SystemClock.elapsedRealtime() - heard > 160) {
                        silence(); retire(active, last); active = null; last = -1;
                    }
                    DatagramPacket packet = new DatagramPacket(buf, buf.length);
                    try { socket.receive(packet); } catch (SocketTimeoutException ignored) { continue; }
                    if (packet.getLength() < HEADER + 16) continue;
                    ByteBuffer headerReader = ByteBuffer.wrap(buf, 0, HEADER);
                    if (headerReader.getInt() != MAGIC) continue;
                    long session = headerReader.getLong();
                    int seq = headerReader.getInt();
                    byte type = headerReader.get();
                    if (seq < 0 || retired.containsKey(session) ||
                            (active != null && (session != active || seq <= last))) continue;
                    if (type != SOUND && type != STOP) continue;
                    if (type == SOUND && packet.getLength() != HEADER + FRAME + 16) continue;
                    if (type == STOP && packet.getLength() != HEADER + 16) continue;
                    byte[] header = java.util.Arrays.copyOf(buf, HEADER);
                    byte[] encrypted = java.util.Arrays.copyOfRange(buf, HEADER, packet.getLength());
                    byte[] decoded; SecretKeySpec currentKey=key;
                    if(currentKey==null)continue;
                    try { decoded = crypt(Cipher.DECRYPT_MODE, currentKey, header, encrypted); }
                    catch (Exception invalid) { continue; }
                    if (type == STOP) {
                        if (active != null) silence();
                        retire(session, seq); active = null; last = -1;
                    } else if (running) {
                        if (active == null) {
                            active = session;
                            track.play();
                        }
                        last = seq; heard = android.os.SystemClock.elapsedRealtime();
                        track.write(decoded, 0, decoded.length, AudioTrack.WRITE_NON_BLOCKING);
                    }
                }
            } catch (Exception ignored) {
                // Network closed / device changed; release audio below.
            } finally {
                silence(); track.release(); socket.close(); pairing.close();
                if (running) ended.run();
                running = false;
            }
        }
        @Override public void close() {
            running = false;
            pairing.close(); socket.close();
        }
    }
}
