package ru.merwleem.flowly;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.SystemClock;
import android.security.keystore.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.util.*;

final class Lan {
    static final int PORT=42781;
    static final int QUERY=0x50524c51, ANSWER=0x50524c41;
    static final SecureRandom rng=new SecureRandom();

    static String code(){return String.format(Locale.US,"%06d",rng.nextInt(1000000));}

    static Link.Identity identity() throws Exception {
        String alias="pereliv.session";
        KeyPairGenerator gen=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC,"AndroidKeyStore");
        KeyGenParameterSpec spec=new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                // Android TLS computes its own digest and asks the keystore to sign it.
                .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
                .setUserAuthenticationRequired(false).build();
        gen.initialize(spec);
        KeyPair keys=gen.generateKeyPair();
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        return new Link.Identity(keys.getPrivate(),(X509Certificate)store.getCertificate(alias));
    }

    static boolean local(InetAddress addr) {
        return addr instanceof Inet4Address && (addr.isSiteLocalAddress()||addr.isLinkLocalAddress());
    }
    static InetAddress parse(String ip) throws IOException {
        String[] parts=ip.split("\\.",-1);
        if(parts.length!=4)throw new IOException();
        byte[] raw=new byte[4];
        for(int i=0;i<4;i++){
            if(!parts[i].matches("[0-9]{1,3}") || Integer.parseInt(parts[i])>255)throw new IOException();
            raw[i]=(byte)Integer.parseInt(parts[i]);
        }
        InetAddress addr=InetAddress.getByAddress(raw);
        if(!local(addr))throw new IOException();
        return addr;
    }

    static List<InterfaceAddress> adapters(){
        ArrayList<InterfaceAddress> ret=new ArrayList<>();
        try{
            Enumeration<NetworkInterface> all=NetworkInterface.getNetworkInterfaces();
            while(all.hasMoreElements()){
                NetworkInterface it=all.nextElement();
                String name=it.getName();
                if(!it.isUp()||it.isLoopback()||name.startsWith("rmnet")||name.startsWith("ccmni")||name.startsWith("radio")||name.startsWith("tun"))continue;
                for(InterfaceAddress iface:it.getInterfaceAddresses()){
                    if(local(iface.getAddress())){
                        if(name.startsWith("wlan")||name.startsWith("ap"))ret.add(0,iface);
                        else ret.add(iface);
                    }
                }
            }
        } catch(Exception ignored){}
        return ret;
    }
    static String ips(){
        LinkedHashSet<String> ips=new LinkedHashSet<>();
        for(InterfaceAddress x:adapters())ips.add(x.getAddress().getHostAddress());
        return String.join("  ·  ",ips);
    }
    static void close(Closeable c){if(c!=null)try{c.close();}catch(Exception ignored){}}
    static void work(String name,Runnable r){
        Thread t=new Thread(r,"Pereliv-"+name);t.setDaemon(true);t.start();
    }

    private static byte[] packet(int type,long nonce){
        return java.nio.ByteBuffer.allocate(12).putInt(type).putLong(nonce).array();
    }
    private static boolean matches(DatagramPacket p, int type) {
        return p.getLength()==12 && local(p.getAddress()) && java.nio.ByteBuffer.wrap(p.getData()).getInt()==type;
    }
    private static long nonce(DatagramPacket p){return java.nio.ByteBuffer.wrap(p.getData()).getLong(4);}

    // Discovery intentionally carries no code, key, fingerprint or device name.
    static void respond(Context app,DatagramSocket socket){
        WifiManager.MulticastLock lock=null;
        try{
            try {
                WifiManager wifi=(WifiManager)app.getSystemService(Context.WIFI_SERVICE);
                lock=wifi.createMulticastLock("Pereliv:pair");
                lock.setReferenceCounted(false);
                lock.acquire();
            } catch(Exception ignored){}
            while(!socket.isClosed()){
                DatagramPacket p=new DatagramPacket(new byte[64],64);
                socket.receive(p);
                if(matches(p,QUERY)){
                    byte[] data=packet(ANSWER,nonce(p));
                    try{socket.send(new DatagramPacket(data,data.length,p.getSocketAddress()));}catch(IOException ignored){}
                }
            }
        }catch(IOException ignored){}
        finally{
            try{if(lock!=null&&lock.isHeld())lock.release();}catch(Exception ignored){}
            socket.close();
        }
    }

    static List<InetAddress> search(DatagramSocket s) throws IOException {return search(s,PORT);}
    static List<InetAddress> search(DatagramSocket s,int port) throws IOException {
        Set<InetAddress> targets=new LinkedHashSet<>(),found=new LinkedHashSet<>();
        targets.add(InetAddress.getByName("255.255.255.255"));
        for(InterfaceAddress iface:adapters()){
            if(iface.getBroadcast()!=null)targets.add(iface.getBroadcast());
        }
        s.setBroadcast(true);s.setSoTimeout(240);
        long id=rng.nextLong();byte[] query=packet(QUERY,id);
        long start=SystemClock.elapsedRealtime(),last=0;
        while(SystemClock.elapsedRealtime()-start<(found.isEmpty()?4500:550)&&!s.isClosed()&&found.size()<6){
            long now=SystemClock.elapsedRealtime();
            if(last==0||now-last>=650){
                for(InetAddress target:targets){
                    try{s.send(new DatagramPacket(query,query.length,target,port));}catch(IOException ignored){}
                }
                last=now;
            }
            DatagramPacket p=new DatagramPacket(new byte[64],64);
            try{
                s.receive(p);
                if(matches(p,ANSWER)&&nonce(p)==id)found.add(p.getAddress());
            }catch(SocketTimeoutException ignored){}
        }
        return new ArrayList<>(found);
    }
}
