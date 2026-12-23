package ru.pereliv.flow;

import android.content.*;
import android.os.*;
import java.util.*;
import java.io.IOException;
import java.net.*;
import java.nio.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.MessageDigest;

final class Trusted {
    static final int PORT=42785, MAGIC=0x50545638, REQUEST=0x50545232;
    static SharedPreferences store(Context c){return c.getSharedPreferences("trusted",0);}
    static List<String> keys(Context c){
        List<String> result=new ArrayList<>();
        for(String k:store(c).getAll().keySet())if(k.startsWith("name."))result.add(k.substring(5));
        return result;
    }
    static String name(Context c,String key){return store(c).getString("name."+key,"");}
    static boolean monitor(Context c,String key){
        return !key.isEmpty()&&!name(c,key).isEmpty()&&store(c).getBoolean("monitor."+key,false);
    }
    static void remember(Session s){
        store(s.app).edit().putString("name."+s.pairKey,s.peer)
            .putString("ip."+s.pairKey,s.socket.getInetAddress().getHostAddress()).apply();
    }
    static void forget(Context c,String key){
        store(c).edit().remove("name."+key).remove("ip."+key).remove("last."+key).remove("monitor."+key).apply();
        Session s=Session.active;
        if(s!=null&&key.equals(s.trusted)&&!s.closed)s.dismiss();
        if(keys(c).isEmpty())c.stopService(new Intent(c,Standby.class));
    }
    static String encode(byte[] bytes){return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
    static byte[] mac(String key,byte use,byte[] challenge)throws Exception{
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(Base64.getUrlDecoder().decode(key),"HmacSHA256"));
        mac.update(use);return mac.doFinal(challenge);
    }
    static String password(String key,byte[] challenge)throws Exception{return encode(mac(key,(byte)2,challenge));}
    static byte[] challenge(boolean request){
        byte[] nonce=new byte[16];Lan.rng.nextBytes(nonce);
        return ByteBuffer.allocate(28).putInt(request?REQUEST:MAGIC).putLong(System.currentTimeMillis()).put(nonce).array();
    }
    private static Set<InetAddress> destinations(Session s)throws IOException{
            Set<InetAddress> targets=new LinkedHashSet<>();
            try{targets.add(Lan.parse(store(s.app).getString("ip."+s.trusted,"")));}catch(Exception ignored){}
            for(InterfaceAddress iface:Lan.adapters())if(iface.getBroadcast()!=null)targets.add(iface.getBroadcast());
            targets.add(InetAddress.getByName("255.255.255.255"));
            return targets;
    }
    private static byte[] packet(Session s,int purpose)throws Exception{
        return ByteBuffer.allocate(60).put(s.nonce).put(mac(s.trusted,(byte)purpose,s.nonce)).array();
    }
    // The requester listens only for the authenticated response to this invitation.
    static InetAddress request(Session s)throws Exception{
        try(DatagramSocket socket=new DatagramSocket()){
            s.discovery=socket;
            socket.setBroadcast(true);socket.setSoTimeout(350);
            Set<InetAddress> targets=destinations(s);
            byte[] request=packet(s,1),expected=packet(s,3);
            long start=SystemClock.elapsedRealtime(),next=start;
            while(!s.closed&&SystemClock.elapsedRealtime()-start<24000){
                long now=SystemClock.elapsedRealtime();
                if(now>=next){
                    next=now+1200;
                    for(InetAddress target:targets)try{
                        socket.send(new DatagramPacket(request,request.length,target,PORT));
                    }catch(IOException ignored){}
                }
                DatagramPacket reply=new DatagramPacket(new byte[61],61);
                try{socket.receive(reply);}catch(SocketTimeoutException timeout){continue;}
                if(reply.getLength()==60&&Lan.local(reply.getAddress())&&
                    MessageDigest.isEqual(expected,Arrays.copyOf(reply.getData(),60)))return reply.getAddress();
            }
            throw new SocketTimeoutException();
        }
    }
    static void ready(Session s){
        try(DatagramSocket socket=new DatagramSocket()){
            byte[] data=packet(s,3);
            InetAddress to=Lan.parse(s.manual);
            for(int i=0;i<24&&!s.closed&&!s.joined;i++){
                socket.send(new DatagramPacket(data,data.length,to,s.replyPort));
                SystemClock.sleep(450);
            }
            if(!s.closed&&!s.joined)s.fail("Запрос на просмотр истёк.");
        }catch(Exception e){s.fail("Не удалось ответить на запрос экрана.");}
    }
    static void invite(Session s){
        try(DatagramSocket socket=new DatagramSocket()){
            socket.setBroadcast(true);
            Set<InetAddress> targets=destinations(s);
            byte[] data=ByteBuffer.allocate(60).put(s.nonce).put(mac(s.trusted,(byte)1,s.nonce)).array();
            for(int i=0;i<20&&!s.closed&&!s.joined;i++){
                for(InetAddress target:targets)try{socket.send(new DatagramPacket(data,data.length,target,PORT));}catch(Exception ignored){}
                SystemClock.sleep(1200);
            }
            if(!s.closed&&!s.joined)s.fail("Нет ответа. Включите ожидание на втором устройстве и проверьте общую сеть Wi-Fi.");
        }catch(Exception e){s.fail("Не удалось отправить приглашение.");}
    }
    static String verify(Context c,byte[] msg)throws Exception{
        ByteBuffer b=ByteBuffer.wrap(msg);
        int kind=b.getInt();if(kind!=MAGIC&&kind!=REQUEST)return null;
        long at=b.getLong(),now=System.currentTimeMillis();
        if(at<now-90000||at>now+90000)return null;
        byte[] challenge=Arrays.copyOf(msg,28),tag=Arrays.copyOfRange(msg,28,60);
        for(String key:keys(c)){
            if(MessageDigest.isEqual(tag,mac(key,(byte)1,challenge))){
                if(at<=store(c).getLong("last."+key,0))return null;
                return key;
            }
        }
        return null;
    }
}
