package com.olgun.cepmikrofon;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Local browser receiver: no cloud service. AES-GCM authenticated PCM; HTTP page
 * delivery itself requires a trusted LAN. Only a browser proving the pairing key receives PCM. */
final class BrowserAudioServer implements AutoCloseable {
    static final int PORT = 46582;
    private static final int MAGIC = 0x434d3031, FRAME = 960;
    private static final byte SOUND = 1, STOP = 2;
    private static final byte[] SERVER_AAD = "CM-BROWSER-SERVER-v1".getBytes(StandardCharsets.UTF_8);
    private static final byte[] CLIENT_AAD = "CM-BROWSER-CLIENT-v1".getBytes(StandardCharsets.UTF_8);
    private static final SecureRandom RANDOM = new SecureRandom();
    private final String host;
    private final ConcurrentHashMap<String,Pending> pending=new ConcurrentHashMap<>();
    private final byte[] page, script;
    private final ServerSocket listener;
    private final Runnable changed;
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(4,4,10,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8));
    private volatile Client client;
    private volatile boolean closed;

    BrowserAudioServer(InetAddress address, byte[] page, byte[] script, Runnable changed) throws IOException {
        if (!(address instanceof Inet4Address) || !address.isSiteLocalAddress())
            throw new IOException("Özel Wi-Fi IPv4 adresi gerekli");
        this.page = page; this.script = script; this.changed = changed;
        host = address.getHostAddress()+":"+PORT;
        listener = new ServerSocket();
        try { listener.setReuseAddress(true); listener.bind(new InetSocketAddress(address,PORT), 12); }
        catch(IOException e) { listener.close(); throw e; }
        new Thread(this::acceptLoop,"CepMikrofon-Browser").start();
    }

    private static byte[] random(int length) { byte[] b=new byte[length]; RANDOM.nextBytes(b); return b; }
    String url(){return "http://"+host+"/";}
    private static final class Pending {
        final CountDownLatch scanned=new CountDownLatch(1);
        volatile SecretKeySpec key;
        synchronized boolean approve(byte[] secret){
            if(key!=null)return false;
            key=new SecretKeySpec(secret,"AES");scanned.countDown();return true;
        }
    }
    boolean approveQr(String contents){
        if(closed || contents==null || !contents.matches("CEPMIKROFON:1:[A-Za-z0-9_-]{22}:[A-Za-z0-9_-]{22}"))return false;
        String[] parts=contents.split(":");
        Pending p=pending.get(parts[2]);if(p==null)return false;
        byte[] secret=Base64.getUrlDecoder().decode(parts[3]);
        try{return secret.length==16 && p.approve(secret);}
        finally{Arrays.fill(secret,(byte)0);}
    }
    boolean connected(){Client c=client; return !closed && c!=null && !c.closed;}
    Session session() throws IOException {
        Client c=client;
        if(closed || c==null || c.closed)throw new IOException("Önce tarayıcıyı eşleştirin");
        return new Session(c);
    }
    private void acceptLoop(){
        try {
            while(!closed){
                Socket s=listener.accept();
                sockets.add(s);
                if(closed){sockets.remove(s);s.close();break;}
                try { workers.execute(()->handle(s)); }
                catch(RejectedExecutionException e){sockets.remove(s);s.close();}
            }
        } catch(IOException ignored) {
            if(!closed)close();
        }
    }

    private static byte[] encrypt(SecretKeySpec key,byte[] nonce, byte[] aad, byte[] plain) throws GeneralSecurityException {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,nonce));
        c.updateAAD(aad); return c.doFinal(plain);
    }
    private static String readHeaders(InputStream in) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        int state=0;
        while(out.size()<8192){
            int b=in.read();if(b<0)throw new EOFException();
            if(b==0)throw new IOException("Malformed HTTP");
            out.write(b);
            if((state==0||state==2)&&b=='\r')state++;
            else if((state==1||state==3)&&b=='\n')state++;
            else state=b=='\r'?1:0;
            if(state==4)return out.toString("US-ASCII");
        }
        throw new IOException("HTTP header too long");
    }
    private void http(OutputStream out,int status,String reason,String type,byte[] body)throws IOException{
        String headers="HTTP/1.1 "+status+" "+reason+"\r\n"+
            "Content-Type: "+type+"\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n"+
            "Cache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n"+
            "Content-Security-Policy: default-src 'none'; script-src 'self'; style-src 'unsafe-inline'; connect-src ws://"+host+"; frame-ancestors 'none'; base-uri 'none'; form-action 'none'\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.US_ASCII));out.write(body);out.flush();
    }
    private void handle(Socket socket){
        Client accepted=null;String pendingId=null;
        try{
            socket.setSoTimeout(5000);socket.setTcpNoDelay(true);
            BufferedInputStream in=new BufferedInputStream(socket.getInputStream());
            OutputStream out=socket.getOutputStream();
            String[] lines=readHeaders(in).split("\r\n");
            String[] request=lines[0].split(" ");
            Map<String,String> headers=new HashMap<>();
            for(int i=1;i<lines.length;i++){
                int colon=lines[i].indexOf(':');if(colon<=0)continue;
                headers.put(lines[i].substring(0,colon).trim().toLowerCase(Locale.ROOT),lines[i].substring(colon+1).trim());
            }
            if(request.length!=3 || !"GET".equals(request[0]) || !host.equals(headers.get("host")) ||
                !socket.getInetAddress().isSiteLocalAddress()){
                http(out,403,"Forbidden","text/plain",new byte[0]);return;
            }
            if("/".equals(request[1])){http(out,200,"OK","text/html; charset=utf-8",page);return;}
            if("/receiver.js".equals(request[1])){http(out,200,"OK","application/javascript; charset=utf-8",script);return;}
            if(!"/audio".equals(request[1]) || !"websocket".equalsIgnoreCase(headers.get("upgrade")) ||
                !"13".equals(headers.get("sec-websocket-version")) ||
                !("http://"+host).equals(headers.get("origin"))){
                http(out,404,"Not Found","text/plain",new byte[0]);return;
            }
            String wsKey=headers.get("sec-websocket-key");
            if(wsKey==null || Base64.getDecoder().decode(wsKey).length!=16) return;
            String accept=Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest(
                (wsKey+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
            out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "+accept+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
            pendingId=Base64.getUrlEncoder().withoutPadding().encodeToString(random(16));
            Pending pair=new Pending();pending.put(pendingId,pair);
            frame(out,1,("PAIR."+pendingId).getBytes(StandardCharsets.US_ASCII));
            if(!pair.scanned.await(120,TimeUnit.SECONDS) || closed || pair.key==null)return;
            pending.remove(pendingId,pair);
            SecretKeySpec key=pair.key;
            byte[] serverNonce=random(12), clientNonce=random(12);
            byte[] auth=encrypt(key,serverNonce,SERVER_AAD,new byte[0]);
            frame(out,2,ByteBuffer.allocate(40).put(serverNonce).put(auth).put(clientNonce).array());
            byte[] reply=readAuth(in);
            if(!MessageDigest.isEqual(reply,encrypt(key,clientNonce,CLIENT_AAD,new byte[0])))return;
            socket.setSoTimeout(0);
            accepted=new Client(socket,out,key);
            synchronized(this){
                if(closed)return;
                Client previous=client;client=accepted;
                if(previous!=null)previous.close();
            }
            frame(out,1,"READY".getBytes(StandardCharsets.US_ASCII));
            changed.run();
            accepted.writeLoop();
        }catch(Exception ignored){
            // Invalid HTTP, failed proof, closed socket, etc. Never send microphone audio.
        }finally{
            if(pendingId!=null)pending.remove(pendingId);
            if(accepted!=null){
                synchronized(this){
                    if(client==accepted)client=null;
                    accepted.close();
                }
                changed.run();
            }
            sockets.remove(socket);try{socket.close();}catch(IOException ignored){}
        }
    }
    private static byte[] readAuth(InputStream in)throws IOException{
        DataInputStream d=new DataInputStream(in);
        if(d.readUnsignedByte()!=0x82 || d.readUnsignedByte()!=0x90)
            throw new IOException("Invalid WebSocket auth frame");
        byte[] mask=new byte[4], proof=new byte[16];d.readFully(mask);d.readFully(proof);
        for(int i=0;i<proof.length;i++)proof[i]^=mask[i%4];
        return proof;
    }
    private static void frame(OutputStream out,int opcode,byte[] payload)throws IOException{
        int n=payload.length;
        if(n<=125)out.write(new byte[]{(byte)(0x80|opcode),(byte)n});
        else out.write(new byte[]{(byte)(0x80|opcode),126,(byte)(n>>8),(byte)n});
        out.write(payload);out.flush();
    }

    private final class Client {
        final Socket socket; final OutputStream out; final SecretKeySpec key;
        private final ArrayBlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(10);
        volatile boolean closed;
        Client(Socket s,OutputStream o,SecretKeySpec k){socket=s;out=o;key=k;}
        void enqueue(byte[] bytes,boolean stop)throws IOException{
            if(closed)throw new IOException("Tarayıcı bağlantısı kesildi");
            if(stop)queue.clear();
            if(!queue.offer(bytes)){
                close();throw new IOException("Tarayıcı bağlantısı yavaş; yeniden bağlanın");
            }
        }
        void writeLoop()throws Exception{
            while(!closed && !BrowserAudioServer.this.closed){
                byte[] bytes=queue.poll(2,TimeUnit.SECONDS);
                if(bytes==null)frame(out,1,"WAIT".getBytes(StandardCharsets.US_ASCII));
                else frame(out,2,bytes);
            }
        }
        void close(){closed=true;queue.clear();try{socket.close();}catch(IOException ignored){}}
    }

    final class Session implements AutoCloseable {
        private final Client target; private final long session=RANDOM.nextLong();
        private int sequence=0;private boolean ended;
        Session(Client target){this.target=target;}
        private byte[] packet(byte type,byte[] audio)throws Exception{
            byte[] header=ByteBuffer.allocate(17).putInt(MAGIC).putLong(session).putInt(sequence++).put(type).array();
            byte[] wire=encrypt(target.key,Arrays.copyOfRange(header,4,16),header,audio);
            return ByteBuffer.allocate(header.length+wire.length).put(header).put(wire).array();
        }
        synchronized void send(byte[] pcm)throws Exception{
            if(ended || pcm.length!=FRAME)throw new IOException("Tarayıcı ses oturumu kapalı");
            if(sequence==Integer.MAX_VALUE)throw new IOException("Ses oturumu sınırı");
            target.enqueue(packet(SOUND,pcm),false);
        }
        @Override public synchronized void close(){
            if(ended)return;ended=true;
            try{target.enqueue(packet(STOP,new byte[0]),true);}catch(Exception ignored){}
        }
    }
    @Override public void close(){
        synchronized(this){
            if(closed)return;closed=true;
            if(client!=null){client.close();client=null;}
        }
        try{listener.close();}catch(IOException ignored){}
        for(Socket s:sockets)try{s.close();}catch(IOException ignored){}
        pending.clear();workers.shutdownNow();changed.run();
    }
}
