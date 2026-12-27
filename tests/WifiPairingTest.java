package com.olgun.cepmikrofon;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
public final class WifiPairingTest {
    static void test(String clientPin,String serverPin,boolean shouldMatch)throws Exception{
        ExecutorService e=Executors.newSingleThreadExecutor();
        try(ServerSocket listen=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
            Future<byte[]> receiver=e.submit(()->{
                try(Socket socket=listen.accept()){
                    socket.setSoTimeout(10000);
                    return WifiPairing.exchange(socket,serverPin,false);
                }catch(Exception invalid){return null;}
            });
            byte[] sent=null;
            try(Socket client=new Socket(InetAddress.getLoopbackAddress(),listen.getLocalPort())){
                client.setSoTimeout(10000);
                sent=WifiPairing.exchange(client,clientPin,true);
            }catch(Exception invalid){}
            byte[] got=receiver.get(12,TimeUnit.SECONDS);
            if(shouldMatch&&(sent==null||got==null||!Arrays.equals(sent,got)||sent.length!=16))
                throw new AssertionError("Correct PIN did not derive a common 128-bit key");
            if(!shouldMatch&&(sent!=null||got!=null))
                throw new AssertionError("Wrong PIN was accepted");
        }finally{e.shutdownNow();}
    }
    public static void main(String[] args)throws Exception{
        String generated=WifiPairing.newCode();
        if(generated.length()!=4||!WifiPairing.normalize(generated).equals(generated))throw new AssertionError("PIN length");
        test("A7K2","A7K2",true);test("B7K2","A7K2",false);
        System.out.println("Four-character J-PAKE: correct PIN accepted, incorrect PIN rejected, shared AES key matched");
    }
}
