package com.olgun.cepmikrofon;

import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.bouncycastle.crypto.agreement.jpake.*;

/** Short-code password-authenticated key exchange. No PIN or PIN hash is broadcast. */
final class WifiPairing {
    static final int PAIR_PORT=46583, DISCOVER_PORT=46584;
    static final String ALPHABET="23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final SecureRandom RNG=new SecureRandom();
    private static final int MAGIC=0x434d5033, DISCOVER=0x434d4433, RESPONSE=0x434d5233;
    static String newCode(){
        StringBuilder out=new StringBuilder(4);
        for(int i=0;i<4;i++)out.append(ALPHABET.charAt(RNG.nextInt(ALPHABET.length())));
        return out.toString();
    }
    static String normalize(String code){
        String upper=code.trim().toUpperCase(Locale.ROOT);
        if(upper.length()!=4)throw new IllegalArgumentException("4 karakterli kod gerekli");
        for(int i=0;i<4;i++)if(ALPHABET.indexOf(upper.charAt(i))<0)throw new IllegalArgumentException("Alıcı kodu geçersiz");
        return upper;
    }
    private static void integer(DataOutputStream out,BigInteger v)throws IOException{
        byte[] b=v.toByteArray();
        if(b.length>512 || v.signum()<0)throw new IOException("Invalid integer");
        out.writeShort(b.length);out.write(b);
    }
    private static BigInteger integer(DataInputStream in)throws IOException{
        int n=in.readUnsignedShort();if(n==0||n>512)throw new IOException("Invalid integer");
        byte[] b=new byte[n];in.readFully(b);
        BigInteger v=new BigInteger(b);if(v.signum()<0)throw new IOException("Invalid integer sign");return v;
    }
    private static void proof(DataOutputStream out,BigInteger[] values)throws IOException{
        if(values.length!=2)throw new IOException("Invalid proof");
        integer(out,values[0]);integer(out,values[1]);
    }
    private static BigInteger[] proof(DataInputStream in)throws IOException{return new BigInteger[]{integer(in),integer(in)};}
    static byte[] exchange(Socket s,String code,boolean sender)throws Exception{
        char[] password=normalize(code).toCharArray();
        String me=sender?"sender":"receiver",other=sender?"receiver":"sender";
        JPAKEParticipant p=new JPAKEParticipant(me,password);
        Arrays.fill(password,'\0');
        DataInputStream in=new DataInputStream(s.getInputStream());
        DataOutputStream out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
        out.writeInt(MAGIC);out.flush();
        if(in.readInt()!=MAGIC)throw new IOException("Uyumsuz alıcı");
        JPAKERound1Payload r1=p.createRound1PayloadToSend();
        integer(out,r1.getGx1());integer(out,r1.getGx2());proof(out,r1.getKnowledgeProofForX1());proof(out,r1.getKnowledgeProofForX2());out.flush();
        p.validateRound1PayloadReceived(new JPAKERound1Payload(other,integer(in),integer(in),proof(in),proof(in)));
        JPAKERound2Payload r2=p.createRound2PayloadToSend();
        integer(out,r2.getA());proof(out,r2.getKnowledgeProofForX2s());out.flush();
        p.validateRound2PayloadReceived(new JPAKERound2Payload(other,integer(in),proof(in)));
        BigInteger material=p.calculateKeyingMaterial();
        JPAKERound3Payload r3=p.createRound3PayloadToSend(material);
        // MAC values may be signed BigIntegers; encode as signed exact two's-complement.
        byte[] mac=r3.getMacTag().toByteArray();out.writeShort(mac.length);out.write(mac);out.flush();
        int n=in.readUnsignedShort();if(n==0||n>64)throw new IOException("Invalid MAC");
        byte[] peer=new byte[n];in.readFully(peer);
        p.validateRound3PayloadReceived(new JPAKERound3Payload(other,new BigInteger(peer)),material);
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        sha.update("CepMikrofon-LAN-PAKE-v1".getBytes(StandardCharsets.UTF_8));
        return Arrays.copyOf(sha.digest(material.toByteArray()),16);
    }

    static java.util.List<InetAddress> discover(DatagramSocket socket,List<InetAddress> targets)throws Exception{
        long nonce=RNG.nextLong();
        byte[] query=java.nio.ByteBuffer.allocate(12).putInt(DISCOVER).putLong(nonce).array();
        socket.setBroadcast(true);socket.setSoTimeout(180);
        LinkedHashSet<InetAddress> found=new LinkedHashSet<>();
        long until=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(1500);
        for(int tries=0;tries<3;tries++){
            for(InetAddress target:targets)try{socket.send(new DatagramPacket(query,query.length,target,DISCOVER_PORT));}catch(IOException ignored){}
            long end=Math.min(until,System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(500));
            while(System.nanoTime()<end && found.size()<8){
                byte[] b=new byte[12];DatagramPacket p=new DatagramPacket(b,b.length);
                try{socket.receive(p);}catch(SocketTimeoutException ignored){continue;}
                java.nio.ByteBuffer data=java.nio.ByteBuffer.wrap(b);
                if(p.getLength()==12&&data.getInt()==RESPONSE&&data.getLong()==nonce&&p.getAddress().isSiteLocalAddress())
                    found.add(p.getAddress());
            }
        }
        return new ArrayList<>(found);
    }
    interface KeyConsumer{void paired(byte[] key);}
    static final class Server implements AutoCloseable {
        private final InetAddress local;private final String code;private final KeyConsumer consumer;
        private final ServerSocket tcp;private final DatagramSocket udp;
        private volatile boolean closed,paired;
        private volatile Socket active;
        private final ArrayDeque<Long> attempts=new ArrayDeque<>();
        Server(InetAddress local,String code,KeyConsumer consumer)throws Exception{
            if(!local.isSiteLocalAddress())throw new IOException("Yerel IP gerekli");
            this.local=local;this.code=normalize(code);this.consumer=consumer;
            ServerSocket t=new ServerSocket();DatagramSocket u=null;
            try{t.bind(new InetSocketAddress(local,PAIR_PORT),4);
                u=new DatagramSocket(null);u.setReuseAddress(true);u.bind(new InetSocketAddress(DISCOVER_PORT));u.setSoTimeout(500);
                tcp=t;udp=u;
            }catch(Exception e){t.close();if(u!=null)u.close();throw e;}
        }
        void start(){
            new Thread(this::listenTcp,"CepMikrofon-Pair").start();
            new Thread(this::listenUdp,"CepMikrofon-Discover").start();
        }
        boolean paired(){return paired;}
        private void listenUdp(){
            byte[] bytes=new byte[12];
            try{
                while(!closed&&!paired){
                    DatagramPacket p=new DatagramPacket(bytes,bytes.length);
                    try{udp.receive(p);}catch(SocketTimeoutException ignored){continue;}
                    if(p.getLength()!=12||!p.getAddress().isSiteLocalAddress()||p.getAddress().equals(local))continue;
                    java.nio.ByteBuffer data=java.nio.ByteBuffer.wrap(bytes);
                    if(data.getInt()!=DISCOVER)continue;
                    byte[] reply=java.nio.ByteBuffer.allocate(12).putInt(RESPONSE).putLong(data.getLong()).array();
                    udp.send(new DatagramPacket(reply,reply.length,p.getAddress(),p.getPort()));
                }
            }catch(IOException ignored){}
        }
        private void listenTcp(){
            try{
                while(!closed&&!paired){
                    try(Socket s=tcp.accept()){
                        active=s;
                        if(closed || !s.getInetAddress().isSiteLocalAddress())continue;
                        long now=System.nanoTime();
                        while(!attempts.isEmpty()&&now-attempts.peek()>TimeUnit.MINUTES.toNanos(1))attempts.remove();
                        if(attempts.size()>=6)continue;
                        attempts.add(now);s.setSoTimeout(5000);s.setTcpNoDelay(true);
                        byte[] key=exchange(s,code,false);
                        if(!closed){
                            consumer.paired(key);paired=true;
                            // Acknowledge only after receiver key is installed.
                            s.getOutputStream().write(0x7f);s.getOutputStream().flush();
                        }
                        Arrays.fill(key,(byte)0);
                    }catch(Exception ignored){}finally{active=null;}
                }
            }finally{
                try{tcp.close();}catch(IOException ignored){}udp.close();
            }
        }
        @Override public void close(){
            closed=true;try{tcp.close();}catch(IOException ignored){}udp.close();
            Socket s=active;if(s!=null)try{s.close();}catch(IOException ignored){}
        }
    }
}
