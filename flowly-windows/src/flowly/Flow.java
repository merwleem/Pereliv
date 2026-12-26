package ru.pereliv.flow;

import java.io.*;
import java.util.*;
import java.net.*;
import java.nio.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.concurrent.*;
import javax.swing.*;
import static ru.pereliv.flow.Net.*;

final class Flow {
    static final int FM=0x50464c32;
    final App ui;
    final boolean host,files;
    final int port;
    final String code,ip;
    final File file;
    final Device trusted;
    final byte[] nonce;
    final InetSocketAddress incoming;
    volatile Socket socket;
    boolean wired;
    volatile ServerSocket server;
    volatile DatagramSocket udp;
    volatile Link link;
    volatile Device pair;
    volatile String peer="";
    volatile boolean closed,paused,sound;
    volatile long grant;
    volatile DesktopPointer pointer;
    volatile boolean controlApproved;
    void revoke(){
        controlApproved=false;grant=0;
        DesktopPointer old=pointer;pointer=null;
        if(old!=null)old.reset();
        if(!closed&&link!=null)work(()->{try{link.control(0);}catch(IOException ignored){}});
    }
    void publishControl()throws IOException{
        if(!controlApproved||closed||pointer==null)return;
        long id;do{id=rng.nextLong();}while(id==0);
        synchronized(link){
            if(!controlApproved||closed||pointer==null)return;
            grant=id;link.control(id);
        }
    }
    volatile boolean extended,adaptive,compatibility;
    boolean identified;
    volatile long lastPaint;
    int clientWidth,clientHeight;
    void fallback(){
        if(!adaptive||closed||compatibility)return;
        compatibility=true;
        Process p=process;if(p!=null)p.destroyForcibly();
    }
    volatile DisplayTarget display;
    volatile Process process;
    final ExecutorService input=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory());
    final Media media=new Media(this);
    Flow(App a,boolean h,boolean f,File path,String pin,String addr,Device dev,byte[] challenge,InetSocketAddress from){
        ui=a;host=h;files=f;port=f?FILE:CAST;file=path;code=h&&pin.isEmpty()?code():pin;ip=addr;
        trusted=dev;incoming=from;nonce=dev==null?null:challenge!=null?challenge:challenge(h);sound=h?a.audio.isSelected():!App.pref.getBoolean("mute",false);
    }
    void status(String msg){ui.later(this,()->ui.status.setText(msg));}
    synchronized void stop(String message){
        if(closed)return;
        closed=true;
        DisplayTarget output=display;
        if(output!=null)work(output::close); // independent of a blocked TLS write or encoder
        if(host)revoke();input.shutdownNow();close(server);close(udp);close(socket);
        if(process!=null)process.destroyForcibly();
        media.closeAudio();
        ui.later(this,()->ui.finish(message));
    }
    void check(boolean ok)throws IOException{if(!ok||closed)throw new IOException();}
    void start(){
        work(()->{
            try{
                if(wired){
                    check(socket!=null&&socket.getInetAddress().isLoopbackAddress());
                    hello(new Link(socket,host?identity():null,code));
                }else if(host)serve();else connect();
                check(!closed);close(udp);close(server);
                link.tls.setSoTimeout(150000);
                if(files){transfer();stop("Файл передан");return;}
                if(link.remembers)pair=Net.pair(link,host,peer,trusted);
                if(host){
                    if(trusted!=null)check(link.in.readUnsignedByte()==Link.WAIT);
                    link.signal(Link.WAIT);
                    if(link.desktopModes&&("phone".equals(link.peerType)||"tablet".equals(link.peerType))){
                        status("Выберите режим на устройстве «"+peer+"»");
                        link.tls.setSoTimeout(100000);
                        int mode=link.in.readUnsignedByte();
                        if(mode==Link.END||mode==Link.CANCEL){stop("Подключение отменено");return;}
                        check(mode==Link.MIRROR||mode==Link.EXTEND);
                        extended=mode==Link.EXTEND;
                        if(link.adaptive){
                            clientWidth=link.in.readInt();clientHeight=link.in.readInt();
                            check(clientWidth>=clientHeight&&clientHeight>=32&&clientWidth<=32768);
                            compatibility=link.in.readBoolean();adaptive=true;
                        }
                    }
                    status("Подключено  ·  "+peer);
                    work(this::listen);
                    int permission=ui.dialog(this,()->ui.sharePermission(this));
                    if(permission<1){
                        link.signal(Link.DENY);stop("Показ отменён");return;
                    }
                    check(!closed);
                    if(extended){
                        status("Подключаем второй монитор…");
                        try{
                            display=DisplayTarget.open(clientWidth,clientHeight);
                            lastContact=System.nanoTime();
                            work(()->{
                                while(!closed){
                                    try{Thread.sleep(1000);}catch(InterruptedException e){return;}
                                    if(System.nanoTime()-lastContact>12000000000L)stop("Потеряна связь со вторым экраном");
                                }
                            });
                        }catch(IOException|RuntimeException|LinkageError ex){
                            String info=ex instanceof IOException?ex.getMessage():"Не удалось подключить виртуальный дисплей.";
                            try{link.signal(Link.MONITOR_ERROR);}catch(IOException ignored){}
                            stop(info);return;
                        }
                        check(!closed);
                    }
                    if(permission==2&&link.controlsSupported){
                        controlApproved=true;
                        try{pointer=new DesktopPointer(this,media.primary);}
                        catch(Exception e){controlApproved=false;status("Нет доступа к мыши. Доступен только показ.");}
                    }
                    check(!closed);ui.later(this,()->ui.active(this));
                    media.capture();
                }else{
                    if(trusted!=null)link.signal(Link.WAIT);
                    check(link.in.readUnsignedByte()==Link.WAIT);
                    work(()->{try{while(!closed){link.signal(Link.PING);Thread.sleep(1800);}}catch(Exception e){stop("Связь прервалась");}});
                    status("Разрешите показ экрана на «"+peer+"»");
                    link.tls.setSoTimeout(25000);
                    media.receive();
                }
            }catch(Exception e){if(!closed)stop(wired&&link==null?"Проверьте код USB и повторите подключение.":link==null?(code.length()==32?"Нет связи. Обновите оба устройства до 2.6 и повторите приглашение.":"Нет подключения. Проверьте код, сеть и брандмауэр."):"Передача прервана. Проверьте соединение и формат медиа.");}
            finally{
                close(server);close(udp);close(socket);if(process!=null)process.destroyForcibly();
                if(display!=null)display.close();
            }
        });
    }
    volatile long lastContact;
    void listen(){
        try{
            link.tls.setSoTimeout(22000);
            while(!closed){
                int t=link.in.readUnsignedByte();
                lastContact=System.nanoTime();
                if(t==Link.PING)link.signal(Link.PING);
                else if(adaptive&&t==Link.PAINTED){
                    lastPaint=System.nanoTime();
                    if(extended&&!identified&&display!=null){
                        identified=true;ui.later(this,()->ui.identify(this));
                    }
                }
                else if(adaptive&&t==Link.COMPAT)fallback();
                else if(adaptive&&extended&&t==Link.IDENTIFY){
                    if(display!=null)ui.later(this,()->ui.identify(this));
                }
                else if(t==Link.HIDE||t==Link.SHOW){
                    lastPaint=System.nanoTime();media.needKey=true;
                    paused=t==Link.HIDE;DesktopPointer ptr=pointer;if(paused&&ptr!=null)ptr.reset();
                }else if(t==Link.GESTURE&&link.controlsSupported){
                    Touch msg=Touch.read(link.in);DesktopPointer ptr=pointer;
                    if(ptr!=null&&grant!=0&&msg.grant==grant)ptr.apply(msg);
                }
                else break;
            }
        }catch(Exception ignored){}
        stop("Зритель отключился");
    }
    void hello(Link ch)throws Exception{
        String other=ch.names("\u200b"+Net.name);if(!ch.peerType.isEmpty())App.pref.put("kind."+other,ch.peerType);
        if(files&&host)check(ch.in.readInt()==FM);
        if(files&&!host){ch.out.writeInt(FM);ch.out.flush();}
        check(!closed);peer=other;link=ch;
    }
    void serve()throws Exception{
        Link.Identity identity=identity();
        server=new ServerSocket();server.setReuseAddress(true);server.bind(new InetSocketAddress(port));server.setSoTimeout(1000);
        if(trusted==null){
            try{udp=new DatagramSocket(port);work(()->respond(udp));}catch(IOException ignored){}
            if(code.length()==32&&ui.near!=null){ui.near.send(ip,code);status("Приглашение отправлено");}else status("Введите код на другом устройстве");
        }else{
            udp=new DatagramSocket();
            work(()->{
                try{
                    byte[] data=trusted.packet(incoming==null?1:3,nonce);
                    while(!closed&&link==null){
                        if(incoming==null)send(udp,TRUST,data,trusted.ip());
                        else udp.send(new DatagramPacket(data,60,incoming));
                        Thread.sleep(800);
                    }
                }catch(Exception ignored){}
            });
        }
        long until=System.currentTimeMillis()+(trusted==null?300000:30000);int errors=0;
        while(!closed&&System.currentTimeMillis()<until&&errors<6){
            try{socket=server.accept();}catch(SocketTimeoutException timeout){continue;}
            if(!local(socket.getInetAddress())||(code.length()==32&&!ip.equals(socket.getInetAddress().getHostAddress()))){close(socket);continue;}
            try{hello(new Link(socket,identity,trusted==null?code:trusted.secret(nonce)));return;}
            catch(Exception e){close(socket);errors++;}
        }
        throw new IOException();
    }
    void connect()throws Exception{
        Set<InetAddress> targets=new LinkedHashSet<>();
        if(!ip.isEmpty()||incoming!=null){
            InetAddress a=incoming!=null?incoming.getAddress():InetAddress.getByName(ip);check(local(a));targets.add(a);
        }else{
            udp=new DatagramSocket();udp.setSoTimeout(300);
            long id=rng.nextLong();
            byte[] data=trusted==null?ByteBuffer.allocate(12).putInt(0x50524c51).putLong(id).array():trusted.packet(1,nonce);
            byte[] ack=trusted==null?ByteBuffer.allocate(12).putInt(0x50524c41).putLong(id).array():trusted.packet(3,nonce);
            long start=System.currentTimeMillis(),next=start,end=start+(trusted==null?5500:24000);
            while(!closed&&System.currentTimeMillis()<end&&targets.size()<8){
                long now=System.currentTimeMillis();
                if(now>=next){send(udp,trusted==null?port:TRUST,data,trusted==null?"":trusted.ip());next=now+800;}
                DatagramPacket p=new DatagramPacket(new byte[64],64);
                try{udp.receive(p);}catch(SocketTimeoutException timeout){continue;}
                if(local(p.getAddress())&&MessageDigest.isEqual(ack,Arrays.copyOf(p.getData(),p.getLength()))){
                    targets.add(p.getAddress());if(trusted!=null)break;
                    end=Math.min(end,now+350);
                }
            }
        }
        for(InetAddress a:targets){
            if(closed)break;
            try{
                socket=new Socket();socket.connect(new InetSocketAddress(a,port),4000);
                hello(new Link(socket,null,trusted==null?code:trusted.secret(nonce)));return;
            }catch(Exception e){close(socket);}
        }
        throw new IOException();
    }
    void progress(long total,long size){
        status(String.format(Locale.ROOT,"Передано %.1f МБ",total/1048576d)+(size>0?"  ·  "+(int)(100d*total/size)+" %":""));
    }
    void transfer()throws Exception{
        var in=link.in;var out=link.out;byte[] b=new byte[65536];long total=0,last=0;
        if(host){
            if(!ui.confirm(this,"Отправить файл на «"+peer+"»?",file.getName())){stop("Отменено");return;}
            long size=file.length();out.writeInt(FM);out.writeUTF(file.getName());out.writeLong(size);out.flush();
            check(in.readInt()==FM);
            try(InputStream f=Files.newInputStream(file.toPath())){
                int n;while((n=f.read(b))!=-1){out.writeInt(n);out.write(b,0,n);total+=n;if(System.currentTimeMillis()-last>150){progress(total,size);last=System.currentTimeMillis();}}
            }
            out.writeInt(0);out.flush();check(in.readInt()==FM);
        }else{
            status("Подтвердите отправку на «"+peer+"»");
            check(in.readInt()==FM);
            String name=in.readUTF().replaceAll("[\\\\/:*?\"<>|\\p{C}]","_").replaceFirst("^\\.+","");
            long size=in.readLong();check(size>=-1);
            File dest=ui.destination(this,name.isBlank()?"file":name.substring(0,Math.min(150,name.length())));
            if(dest==null){stop("Отменено");return;}
            Path tmp=Files.createTempFile(dest.toPath().toAbsolutePath().getParent(),"pereliv-",".part");
            try{
                try(OutputStream f=Files.newOutputStream(tmp)){
                    out.writeInt(FM);out.flush();
                    while(true){int n=in.readInt();if(n==0)break;check(n>0&&n<=b.length&&(size<0||total+n<=size));
                        in.readFully(b,0,n);f.write(b,0,n);total+=n;
                        if(System.currentTimeMillis()-last>150){progress(total,size);last=System.currentTimeMillis();}
                    }
                    check(size<0||total==size);
                }
                Files.move(tmp,dest.toPath());out.writeInt(FM);out.flush();
            }finally{Files.deleteIfExists(tmp);}
        }
    }
    void touch(int kind,int dt,float... xy){
        long g=grant;if(g==0||closed)return;
        try{input.execute(()->{try{if(grant==g&&!closed)link.touch(new Touch(g,kind,dt,xy));}catch(Exception e){stop("Нет связи");}});}catch(RejectedExecutionException ignored){}
    }
}
