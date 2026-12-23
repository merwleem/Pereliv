package ru.pereliv.flow;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;

final class Near implements AutoCloseable {
    static final int PORT=42796;
    static final class Peer {
        final String ip,name,kind;
        long seen;
        Peer(String i,String n,String k){ip=i;name=n;kind=k;seen=System.nanoTime();}
    }
    interface Events {void changed();void invite(Peer p,String token);}
    final Map<String,Peer> peers=new ConcurrentHashMap<>();
    final String id=token(),kind,name;
    final Events events;
    volatile DatagramSocket socket;
    volatile boolean stopped;
    static String token(){return UUID.randomUUID().toString().replace("-","");}
    static void run(Runnable task){Thread t=new Thread(task,"Nearby");t.setDaemon(true);t.start();}
    Near(String name,String kind,Events e){this.name=name.replaceAll("[|\\p{C}]"," ").trim();this.kind=kind;events=e;run(this::listen);}
    public void close(){stopped=true;DatagramSocket s=socket;if(s!=null)s.close();}
    void send(String ip,String data){
        run(()->{for(int i=0;i<3&&!stopped;i++)try{emit(InetAddress.getByName(ip),data);Thread.sleep(260);}catch(Exception ignored){}});
    }
    void emit(InetAddress dst,String action)throws Exception{
        byte[] b=("PL22|"+id+"|"+kind+"|"+name+"|"+action).getBytes(StandardCharsets.UTF_8);
        socket.send(new DatagramPacket(b,b.length,dst,PORT));
    }
    void broadcast()throws Exception{
        Set<InetAddress> dst=new HashSet<>();dst.add(InetAddress.getByName("255.255.255.255"));
        for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces()))
            if(n.isUp()&&!n.isLoopback())for(InterfaceAddress a:n.getInterfaceAddresses())
                if(a.getBroadcast()!=null&&a.getAddress().isSiteLocalAddress())dst.add(a.getBroadcast());
        for(InetAddress a:dst)try{emit(a,"H");}catch(Exception ignored){}
    }
    void listen(){
        long next=0;Map<String,Long> recent=new HashMap<>();
        try(DatagramSocket s=new DatagramSocket(PORT)){
            socket=s;s.setBroadcast(true);s.setSoTimeout(750);
            byte[] buf=new byte[384];
            while(!stopped){
                long now=System.nanoTime();
                if(now>=next){
                    next=now+2500000000L;
                    try{broadcast();}catch(Exception ignored){}
                    for(Peer p:peers.values())if(now-p.seen>9500000000L&&peers.remove(p.ip,p))events.changed();
                }
                DatagramPacket d=new DatagramPacket(buf,buf.length);
                try{s.receive(d);}catch(SocketTimeoutException timeout){continue;}
                InetAddress a=d.getAddress();
                if(d.getPort()!=PORT||!(a instanceof Inet4Address)||!(a.isSiteLocalAddress()||a.isLinkLocalAddress()))continue;
                String[] x=new String(buf,0,d.getLength(),StandardCharsets.UTF_8).split("[|]",-1);
                if(x.length!=5||!x[0].equals("PL22")||x[1].equals(id)||!x[1].matches("[a-f0-9]{32}")||!x[2].matches("pc|phone|tablet")||x[3].isEmpty()||x[3].length()>64||x[3].matches(".*[\\p{C}<>].*"))continue;
                String ip=a.getHostAddress();
                Peer old=peers.get(ip),p=new Peer(ip,x[3],x[2]);if(old==null&&peers.size()>=32)continue;
                peers.put(ip,p);
                if(old==null||!p.name.equals(old.name)||!p.kind.equals(old.kind)){
                    events.changed();try{emit(a,"H");}catch(Exception ignored){}
                }
                if(x[4].matches("R|[a-f0-9]{32}")){
                    String k=ip+"|"+(x[4].equals("R")?"request":"offer");
                    long received=System.nanoTime();
                    recent.values().removeIf(t->received-t>1500000000L);
                    if(recent.containsKey(k)||recent.size()>=64)continue;
                    recent.put(k,received);events.invite(p,x[4]);
                }
            }
        }catch(Exception ignored){}finally{socket=null;}
    }
    static String guess(String n){String s=n.toLowerCase(Locale.ROOT);return s.matches(".*(pad|tab|планшет).*")?"tablet":s.matches(".*(desktop|laptop|windows|компьютер|ноутбук|пк).*")?"pc":"phone";}
}
