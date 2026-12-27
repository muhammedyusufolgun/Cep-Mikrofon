package com.olgun.cepmikrofon;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;

public class BrowserServerTest {
    static byte[] crypt(int mode,byte[] key,byte[] nonce,byte[] aad,byte[] body)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));c.updateAAD(aad);return c.doFinal(body);
    }
    static void expect(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static String headers(InputStream in)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        while(out.size()<8192){
            int b=in.read();if(b<0)throw new EOFException();out.write(b);
            if(out.toString("US-ASCII").endsWith("\r\n\r\n"))return out.toString("US-ASCII");
        }
        throw new IOException("Headers");
    }
    static byte[] frame(DataInputStream in,int opcode)throws Exception{
        expect(in.readUnsignedByte()==(0x80|opcode),"WebSocket opcode");
        int n=in.readUnsignedByte();if(n==126)n=in.readUnsignedShort();
        expect(n<=2048,"Frame size");byte[] buf=new byte[n];in.readFully(buf);return buf;
    }
    static Socket open(InetAddress local)throws Exception{
        Socket s=new Socket();s.connect(new InetSocketAddress(local,BrowserAudioServer.PORT),2000);s.setSoTimeout(5000);return s;
    }
    static void request(Socket s,String req)throws Exception{
        s.getOutputStream().write(req.getBytes(StandardCharsets.US_ASCII));s.getOutputStream().flush();
    }
    static void handshake(Socket s,String host)throws Exception{
        request(s,"GET /audio HTTP/1.1\r\nHost: "+host+"\r\nOrigin: http://"+host+"\r\nConnection: Upgrade\r\nUpgrade: websocket\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Key: AAECAwQFBgcICQoLDA0ODw==\r\n\r\n");
        expect(headers(s.getInputStream()).startsWith("HTTP/1.1 101"),"Handshake failed");
    }
    static void reply(Socket s,byte[] proof)throws Exception{
        byte[] mask={1,2,3,4};byte[] send=new byte[22];send[0]=(byte)0x82;send[1]=(byte)0x90;
        System.arraycopy(mask,0,send,2,4);for(int i=0;i<16;i++)send[6+i]=(byte)(proof[i]^mask[i%4]);
        s.getOutputStream().write(send);s.getOutputStream().flush();
    }
    public static void main(String[] args)throws Exception{
        InetAddress local=null;
        for(NetworkInterface nic:Collections.list(NetworkInterface.getNetworkInterfaces())){
            for(InetAddress addr:Collections.list(nic.getInetAddresses())){
                if(addr instanceof Inet4Address&&addr.isSiteLocalAddress()){local=addr;break;}
            }if(local!=null)break;
        }
        if(local==null)throw new IllegalStateException("No private runner IPv4 address");
        String host=local.getHostAddress()+":"+BrowserAudioServer.PORT;
        try(BrowserAudioServer server=new BrowserAudioServer(local,"OK".getBytes(StandardCharsets.UTF_8),new byte[0],()->{})){
            try(Socket http=open(local)){
                request(http,"GET / HTTP/1.1\r\nHost: "+host+"\r\nConnection: close\r\n\r\n");
                expect(headers(http.getInputStream()).startsWith("HTTP/1.1 200"),"Browser page");
            }
            try(Socket wrong=open(local)){
                handshake(wrong,host);
                DataInputStream input=new DataInputStream(wrong.getInputStream());
                String id=new String(frame(input,1),StandardCharsets.US_ASCII);
                expect(id.startsWith("PAIR."),"QR ID");
                expect(!server.connected(),"Browser paired without QR");
                expect(server.approveQr("CEPMIKROFON:1:"+id.substring(5)+":AAECAwQFBgcICQoLDA0ODw"),"QR approval");
                frame(input,2);
                reply(wrong,new byte[16]);
                expect(wrong.getInputStream().read()==-1,"Unauthorized receiver was not closed");
                expect(!server.connected(),"Unauthorized browser connected");
            }
            try(Socket correct=open(local)){
                handshake(correct,host);
                DataInputStream in=new DataInputStream(correct.getInputStream());
                String id=new String(frame(in,1),StandardCharsets.US_ASCII);
                expect(id.startsWith("PAIR."),"QR challenge ID");
                expect(!server.connected(),"Browser connected before scan");
                expect(!server.approveQr("CEPMIKROFON:1:AAAAAAAAAAAAAAAAAAAAAA:AAECAwQFBgcICQoLDA0ODw"),"Wrong QR accepted");
                expect(server.approveQr("CEPMIKROFON:1:"+id.substring(5)+":AAECAwQFBgcICQoLDA0ODw"),"Correct QR rejected");
                byte[] challenge=frame(in,2), key=Base64.getUrlDecoder().decode("AAECAwQFBgcICQoLDA0ODw");
                expect(challenge.length==40,"Challenge");
                byte[] plain=crypt(Cipher.DECRYPT_MODE,key,Arrays.copyOfRange(challenge,0,12),
                    "CM-BROWSER-SERVER-v1".getBytes(StandardCharsets.UTF_8),Arrays.copyOfRange(challenge,12,28));
                expect(plain.length==0,"Server proof");
                reply(correct,crypt(Cipher.ENCRYPT_MODE,key,Arrays.copyOfRange(challenge,28,40),
                    "CM-BROWSER-CLIENT-v1".getBytes(StandardCharsets.UTF_8),new byte[0]));
                expect(new String(frame(in,1),StandardCharsets.UTF_8).equals("READY"),"Receive ready");
                expect(server.connected(),"Authenticated client not connected");
                byte[] pcm=new byte[960];Arrays.fill(pcm,(byte)44);
                try(BrowserAudioServer.Session session=server.session()){
                    session.send(pcm);
                    byte[] payload=frame(in,2),header=Arrays.copyOf(payload,17);
                    expect(header[16]==1,"PCM type");
                    byte[] decrypted=crypt(Cipher.DECRYPT_MODE,key,Arrays.copyOfRange(header,4,16),header,Arrays.copyOfRange(payload,17,payload.length));
                    expect(MessageDigest.isEqual(pcm,decrypted),"PCM mismatch");
                }
                byte[] stop=frame(in,2);expect(stop.length==33 && stop[16]==2,"STOP missing");
            }
        }
        System.out.println("HTTP, invalid proof rejection, authenticated AES-GCM PCM and immediate STOP OK");
    }
}
