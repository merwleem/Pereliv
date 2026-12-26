package ru.pereliv.flow;

import java.io.*;
import java.util.*;
import java.net.*;
import java.nio.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.math.BigInteger;
import java.nio.file.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import com.sun.jna.platform.win32.Crypt32Util;
import org.bouncycastle.cert.jcajce.*;
import org.bouncycastle.operator.jcajce.*;
import javax.security.auth.x500.X500Principal;

final class Net {
    static final SecureRandom rng=new SecureRandom();
    static final int CAST=42781, FILE=42791, TRUST=42785, SEND=0x50545638, REQUEST=0x50545232;
    static final Path folder=Path.of(System.getenv("LOCALAPPDATA"),"Pereliv","devices");
    static volatile String name=java.util.prefs.Preferences.userNodeForPackage(App.class).get("name",Optional.ofNullable(System.getenv("COMPUTERNAME")).orElse("Windows"));
    static String code(){return String.format(Locale.ROOT,"%06d",rng.nextInt(1000000));}
    static Link.Identity identity() throws Exception{
        KeyPairGenerator g=KeyPairGenerator.getInstance("EC");g.initialize(256);
        KeyPair k=g.generateKeyPair();X500Principal dn=new X500Principal("CN=Pereliv");
        long now=System.currentTimeMillis();
        var builder=new JcaX509v3CertificateBuilder(dn,new BigInteger(128,rng).add(BigInteger.ONE),new Date(now-60000),new Date(now+86400000),dn,k.getPublic());
        X509Certificate c=new JcaX509CertificateConverter().getCertificate(builder.build(new JcaContentSignerBuilder("SHA256withECDSA").build(k.getPrivate())));
        return new Link.Identity(k.getPrivate(),c);
    }
    static boolean local(InetAddress ip){return ip instanceof Inet4Address&&(ip.isSiteLocalAddress()||ip.isLinkLocalAddress());}
    static List<InterfaceAddress> adapters()throws Exception{
        List<InterfaceAddress> list=new ArrayList<>();
        for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces()))
            if(n.isUp()&&!n.isLoopback())for(InterfaceAddress a:n.getInterfaceAddresses())if(local(a.getAddress()))list.add(a);
        return list;
    }
    static String ips(){
        try{return String.join("   ·   ",adapters().stream().map(a->a.getAddress().getHostAddress()).toList());}catch(Exception e){return "";}
    }
    static void send(DatagramSocket socket,int port,byte[] data,String direct)throws Exception{
        Set<InetAddress> dst=new LinkedHashSet<>();
        if(!direct.isBlank()&&direct.matches("[0-9.]+"))dst.add(InetAddress.getByName(direct));
        for(var a:adapters())if(a.getBroadcast()!=null)dst.add(a.getBroadcast());
        dst.add(InetAddress.getByName("255.255.255.255"));
        socket.setBroadcast(true);
        for(var a:dst)try{socket.send(new DatagramPacket(data,data.length,a,port));}catch(IOException ignored){}
    }
    static void respond(DatagramSocket socket){
        try{
            while(!socket.isClosed()){
                byte[] data=new byte[64];DatagramPacket p=new DatagramPacket(data,64);socket.receive(p);
                ByteBuffer b=ByteBuffer.wrap(data);
                if(local(p.getAddress())&&p.getLength()==12&&b.getInt()==0x50524c51){
                    b.putInt(0,0x50524c41);socket.send(new DatagramPacket(data,12,p.getSocketAddress()));
                }
            }
        }catch(IOException ignored){}
    }
    static synchronized String id(){
        String uuid=App.pref.get("installation","");
        if(uuid.isEmpty()){uuid=Near.token();App.pref.put("installation",uuid);}
        return uuid;
    }
    record Device(String name,String ip,byte[] key,Path file,String id,String kind){
        public String toString(){return name;}
        String encoded(){return Base64.getUrlEncoder().withoutPadding().encodeToString(key);}
        Device at(String address){return new Device(name,address,key,file,id,kind);}
        void save()throws Exception{
            synchronized(Net.class){
                Files.createDirectories(folder);
                ByteArrayOutputStream buf=new ByteArrayOutputStream();
                try(DataOutputStream d=new DataOutputStream(buf)){
                    d.writeUTF(name);d.writeUTF(ip);d.write(key);d.writeUTF(id);d.writeUTF(kind);
                }
                Path temp=Files.createTempFile(folder,"flowly-",".tmp");
                try{
                    Files.write(temp,Crypt32Util.cryptProtectData(buf.toByteArray()));
                    Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                }finally{Files.deleteIfExists(temp);}
            }
        }
        byte[] tag(int use,byte[] nonce)throws Exception{
            Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(key,"HmacSHA256"));m.update((byte)use);return m.doFinal(nonce);
        }
        byte[] packet(int use,byte[] nonce)throws Exception{return ByteBuffer.allocate(60).put(nonce).put(tag(use,nonce)).array();}
        String secret(byte[] nonce)throws Exception{return Base64.getUrlEncoder().withoutPadding().encodeToString(tag(2,nonce));}
    }
    static synchronized List<Device> devices(){
        ArrayList<Device> r=new ArrayList<>();
        if(Files.isDirectory(folder))try(var dir=Files.newDirectoryStream(folder,"*.pair")){
            for(Path path:dir)try{
                DataInputStream d=new DataInputStream(new ByteArrayInputStream(Crypt32Util.cryptUnprotectData(Files.readAllBytes(path))));
                String n=d.readUTF(),ip=d.readUTF();byte[] k=d.readNBytes(32);
                if(k.length!=32)continue;
                String id=d.available()>0?d.readUTF():"",kind=d.available()>0?d.readUTF():"";
                r.add(new Device(n,ip,k,path,id,kind));
            }catch(Exception ignored){}
        }catch(Exception ignored){}
        return r;
    }
    static byte[] challenge(boolean show){
        byte[] a=new byte[16];rng.nextBytes(a);
        return ByteBuffer.allocate(28).putInt(show?SEND:REQUEST).putLong(System.currentTimeMillis()).put(a).array();
    }
    static Device nearby(Near.Peer p,List<Device> saved){
        for(Device d:saved)if(Near.pointsTo(p.beacon,d.id))return d.at(p.ip);
        return null;
    }
    static Device pair(Link link,boolean host,String peer,Device trusted)throws Exception{
        List<Device> saved=devices();
        Map<String,String> ids=new HashMap<>();
        for(Device d:saved)ids.put(d.encoded(),d.id);
        String chosen=link.screenKey(host,id(),ids,trusted==null?"":trusted.encoded());
        if(link.tls.getInetAddress().isLoopbackAddress()||(trusted!=null&&!link.identities))return null;
        String address=link.tls.getInetAddress().getHostAddress();
        Device existing=null;
        for(Device d:saved)if(d.encoded().equals(chosen)){existing=d;break;}
        if(existing==null){
            Path next=folder.resolve(UUID.randomUUID()+".pair");
            // If one side forgot the pair, replacement is only saved on explicit consent.
            if(!link.peerId.isEmpty())for(Device d:saved)if(d.id.equals(link.peerId)){next=d.file;break;}
            return new Device(peer,address,Base64.getUrlDecoder().decode(chosen),next,link.peerId,link.peerType);
        }
        synchronized(Net.class){
            if(!Files.exists(existing.file))throw new IOException("Trust revoked");
            new Device(peer,address,existing.key,existing.file,link.peerId,link.peerType).save();
            for(Device d:saved)if(!d.file.equals(existing.file)&&link.matches.contains(d.encoded()))Files.deleteIfExists(d.file);
        }
        return null;
    }
    static void close(Closeable c){if(c!=null)try{c.close();}catch(Exception ignored){}}
    static void work(Runnable r){Thread.ofPlatform().daemon().start(r);}
}
