package ru.merwleem.flowly;

import android.content.Context;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import android.view.Surface;
import java.io.*;
import java.net.*;
import java.util.*;

final class Session {
    enum Phase { START, OFFER, ASK, PERMIT, LIVE, SEARCH, CHECK, DESKTOP, PENDING, WATCH, DONE }
    interface Ui {
        void redraw();
        void resized();
        void serviceChanged();
        void inputChanged();
        void audioChanged();
    }
    static volatile Session active;
    static final Handler main=new Handler(Looper.getMainLooper());
    static Ui ui;
    static final String DISCONNECTED="Связь прервалась. Проверьте Wi-Fi на обоих устройствах и подключитесь заново.";
    static final String ENDED="Трансляция завершена.";
    static final long VALID=300000;
    final Context app;
    final String name,pin,manual;
    final boolean host;
    final long id=Lan.rng.nextLong();
    volatile Phase phase;
    volatile boolean extended,compatibility,awaitingPicture;
    volatile long lastPaint;
    private volatile long lastAck,readySince;
    boolean adaptive(){return desktop()&&link.adaptive;}
    void command(int command){
        if(!adaptive()||closed)return;
        Lan.work("display-feedback",()->{try{if(!closed)link.signal(command);}catch(IOException ignored){}});
    }
    private final java.util.concurrent.atomic.AtomicBoolean switchingCodec=new java.util.concurrent.atomic.AtomicBoolean();
    boolean switching(){return switchingCodec.get();}
    void fallback(){
        if(!adaptive()||compatibility||closed||!switchingCodec.compareAndSet(false,true))return;
        awaitingPicture=true;command(Link.COMPAT);
    }
    void painted(){
        if(switching()&&!compatibility)return;
        long now=SystemClock.elapsedRealtime();
        lastPaint=now;
        if(awaitingPicture){
            awaitingPicture=false;
            post(()->{if(monitor){if(window!=null)window.fit();}else if(ui!=null)ui.resized();});
        }
        if(adaptive()&&(lastAck==0||now-lastAck>750)){
            lastAck=now;command(Link.PAINTED);
        }
        videoStarted();
    }
    private final java.util.concurrent.atomic.AtomicBoolean drawing=new java.util.concurrent.atomic.AtomicBoolean();
    private void picture(Player player,byte[] buf,int count)throws IOException{
        if(!compatibility){switchingCodec.set(true);player.release();compatibility=true;awaitingPicture=true;lastAck=0;readySince=SystemClock.elapsedRealtime();}
        if(surface==null||!drawing.compareAndSet(false,true))return;
        int epoch=surfaceEpoch;
        android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        android.graphics.BitmapFactory.decodeByteArray(buf,0,count,bounds);
        if(bounds.outWidth!=width||bounds.outHeight!=height)throw new IOException("Unexpected monitor size");
        android.graphics.Bitmap frame=android.graphics.BitmapFactory.decodeByteArray(buf,0,count);
        if(frame==null)throw new IOException("Bad desktop image");
        main.post(()->{
            drawing.set(false);
            if(closed||active!=this||epoch!=surfaceEpoch||surface==null)return;
            if(monitor){if(window!=null)window.picture(frame);}
            else if(ui instanceof MainActivity)((MainActivity)ui).picture(this,frame);
        });
    }
    private final java.util.concurrent.CountDownLatch modeChosen=new java.util.concurrent.CountDownLatch(1);
    void chooseDisplay(boolean extend){
        if(closed||phase!=Phase.DESKTOP||modeChosen.getCount()==0)return;
        extended=extend;
        modeChosen.countDown();
    }
    volatile String peer="",address="",result="";
    volatile boolean closed,joined,monitor;
    MonitorActivity window;
    volatile String trusted="",pairKey="";
    byte[] nonce;
    boolean reverse,launching;
    int replyPort;
    final java.util.concurrent.CountDownLatch foreground=new java.util.concurrent.CountDownLatch(1);
    void invite(String key){
        reverse=!host;trusted=key;peer=Trusted.name(app,key);nonce=Trusted.challenge(reverse);start();
    }
    boolean nearby(){return trusted.isEmpty()&&pin.length()==32&&!manual.isEmpty();}
    private String password()throws Exception{
        return trusted.isEmpty()?pin:Trusted.password(trusted,nonce);
    }
    String peerAddress="",route="";
    private void pairing(Link ch)throws Exception{
        if(!ch.remembers)return;
        pairKey=ch.screenKey(host,Trusted.id(app),Trusted.identities(app),trusted);
    }
    private void refreshPair(){
        if(wired)return;
        peerAddress=socket.getInetAddress().getHostAddress();
        if(link.matches.contains(pairKey))Trusted.remember(this);
    }
    volatile int quality,width,height;
    boolean wired;
    int requested;
    volatile int rateIndex,encoderFps;
    final FrameRate counter=new FrameRate();
    volatile long expiry,liveAt;
    volatile Link link;
    volatile ServerSocket listener;
    volatile DatagramSocket discovery;
    volatile Socket socket;
    volatile Surface surface;
    volatile int surfaceEpoch;
    volatile boolean hidden,requestFrame;
    void attach(Surface value){
        if(closed||surface==value)return;
        surface=value;surfaceEpoch++;
        if(desktop()){
            awaitingPicture=true;lastPaint=lastAck=0;readySince=SystemClock.elapsedRealtime();
            synchronized(this){notifyAll();}
        }
        signalDisplay();
    }
    synchronized void waitForSurface(){
        if(surface==null&&!closed)try{wait(1900);}catch(InterruptedException e){Thread.currentThread().interrupt();}
    }
    void detach(Surface value){
        if(surface==value){surface=null;surfaceEpoch++;signalDisplay();}
    }
    void signalDisplay(){
        Link ch=link;
        if(ch==null||!ch.resumeVideo||closed||host||phase!=Phase.WATCH)return;
        Lan.work("display-state",()->{
            synchronized(ch){
                if(closed)return;
                try{ch.signal(surface==null?Link.HIDE:Link.SHOW);}catch(IOException ignored){}
            }
        });
    }
    volatile ScreenService service;
    volatile boolean allowInput,everAllowed;
    volatile boolean sendAudio,remoteAudio,muted;
    boolean receiverOnly;
    final Sound sound=new Sound(this);
    volatile long inputGrant;
    volatile long finishedAt;
    boolean recorded;
    private volatile long lastReply;
    private final java.util.concurrent.ArrayBlockingQueue<Touch> touches=new java.util.concurrent.ArrayBlockingQueue<>(48);
    private boolean writer;
    private final java.util.concurrent.atomic.AtomicInteger posted=new java.util.concurrent.atomic.AtomicInteger();
    private volatile boolean firstFrame;
    
    private volatile boolean authenticated;
    private final Runnable expiryCheck=()->{
        if(phase==Phase.OFFER&&!closed)end(nearby()?"Время ожидания истекло. Отправьте новое приглашение.":"Срок действия кода истёк. Создайте новый код на телефоне.");
    };

    static String device(Context ctx){
        String saved=History.prefs(ctx).getString("alias","").trim();
        if(!saved.isEmpty())return saved;
        return systemName(ctx);
    }
    static String systemName(Context ctx){
        String value=null;
        try{value=Settings.Global.getString(ctx.getContentResolver(),"device_name");}catch(Exception ignored){}
        if(value==null||value.trim().isEmpty())value=Build.MODEL;
        value=value.replaceAll("[\\p{C}\\p{Zl}\\p{Zp}]","").trim();
        if(value.isEmpty())return "Android";
        return value.substring(0,Math.min(value.length(),32));
    }
    Session(Context ctx,boolean host,String code,String ip,int mode) {
        this.app=ctx.getApplicationContext();
        this.host=host;
        muted=History.prefs(app).getBoolean("mute",false);
        sendAudio=host&&Build.VERSION.SDK_INT>=29&&History.prefs(app).getBoolean("audio",false);
        receiverOnly=History.prefs(app).getBoolean("receiverOnly",true);
        this.quality=mode;rateIndex=FrameRate.index(History.prefs(app).getInt("rate",0));
        this.pin=host&&code.isEmpty()?Lan.code():code;
        this.name=device(ctx);
        this.manual=ip;
        phase=host?Phase.START:Phase.SEARCH;
    }
    void start(){
        active=this;
        draw();
        if(host)Lan.work("host",this::listen);
        else Lan.work("join",this::connect);
    }
    void draw(){
        if(active!=this)return;
        if(monitor){if(window!=null)window.fit();return;}
        if(ui!=null)ui.redraw();
    }
    void change(Phase next){
        if(closed||active!=this)return;
        phase=next;draw();
    }
    void post(Runnable action){main.post(()->{if(!closed&&active==this)action.run();});}
    void fail(String message){post(()->end(message));}
    void end(String message){end(message,0);}
    void end(String message,int lastSignal){
        if(closed)return;
        if(host&&TouchService.instance!=null)TouchService.instance.release(this);
        foreground.countDown();Standby.clear(this);
        if(!host)ViewerService.stop(this);
        closed=true;modeChosen.countDown();allowInput=false;inputGrant=0;sendAudio=false;sound.restoreLocal();sound.close();
        finishedAt=SystemClock.elapsedRealtime();
        History.finish(this,finishedAt-liveAt);
        main.removeCallbacks(expiryCheck);
        result=message;
        phase=Phase.DONE;
        ScreenService capture=service;
        if(capture!=null)capture.halt(this);
        Link ch=link;
        Lan.work("close",()->{
            Lan.close(listener);Lan.close(discovery);
            if(lastSignal!=0 && ch!=null){
                Lan.work("signal",()->{try{ch.signal(lastSignal);}catch(Exception ignored){}});
                SystemClock.sleep(120);
            }
            Lan.close(socket);Lan.close(ch);
        });
        if(monitor){
            if(active==this)active=null;
            if(window!=null)window.finish();
            if(ui!=null)ui.redraw();
            return;
        }
        if((!host||reverse)&&!trusted.isEmpty()&&!Standby.visible()&&active==this){
            active=null;if(ui!=null)ui.redraw();
        }
        if(!message.isEmpty())draw();
    }
    void dismiss(){
        if(!closed)end("",phase==Phase.ASK||phase==Phase.PERMIT?Link.DENY:Link.END);
        if(active==this)active=null;
    }
    void soundChanged(){if(!monitor&&ui!=null&&!closed&&active==this)ui.audioChanged();}
    void stopSound(){
        if(!host||closed||!sendAudio)return;
        sendAudio=false;sound.restoreLocal();
        if(service!=null)service.refreshNotice(this);
        if(link!=null&&canControl())Lan.work("silence",()->{
            try{link.audio(null,0);}catch(IOException ignored){}
        });
        draw();
    }
    void videoStarted(){
        counter.frame(SystemClock.elapsedRealtime());
        if(firstFrame)return;
        firstFrame=true;
        if(host&&sendAudio&&canControl()&&service!=null&&Build.VERSION.SDK_INT>=29)service.beginSound(this);
        post(()->History.start(this));
    }
    boolean desktop(){return !host&&link!=null&&"pc".equals(link.peerType);}
    boolean canControl(){return link!=null && link.controlsSupported;}
    boolean inputAllowed(long grant){
        return active==this && host && !closed && phase==Phase.LIVE && authenticated && allowInput
                && grant!=0 && grant==inputGrant && TouchService.available();
    }
    void revoke(){
        if(!host||!allowInput||closed)return;
        if(TouchService.instance!=null)TouchService.instance.release(this);
        allowInput=false;inputGrant=0;
        if(service!=null)service.refreshNotice(this);
        if(phase==Phase.LIVE){
            Lan.work("revoke",()->{try{link.control(0);}catch(IOException ignored){}});
            draw();
        }
    }
    void giveInput(){
        if(!allowInput || !canControl() || closed || phase!=Phase.LIVE || !TouchService.available())return;
        long grant=Lan.rng.nextLong();
        if(grant==0)return;
        inputGrant=grant;
        if(!inputAllowed(grant)){inputGrant=0;return;}
        everAllowed=true;
        try{
            synchronized(link){if(inputAllowed(grant))link.control(grant);}
        }catch(IOException e){fail(DISCONNECTED);}
    }
    synchronized void sendTouch(Touch action){
        if(closed||host||phase!=Phase.WATCH||action.grant!=inputGrant||!action.valid())return;
        // Preserve the boundaries between consecutive swipes, even on a slow link.
        if(action.kind==Touch.MOVE&&touches.size()>=3){
            Touch previous=null;
            for(Touch t:touches)previous=t;
            if(previous!=null&&previous.kind==Touch.MOVE)touches.remove(previous);
        }
        if(!touches.offer(action)){
            for(Touch t:touches)if(t.kind==Touch.MOVE&&touches.remove(t))break;
            if(!touches.offer(action)){
                if(action.kind!=Touch.MOVE)fail(DISCONNECTED);
                return;
            }
        }
        if(writer)return;
        writer=true;
        Lan.work("input",()->{
            try{
                while(!closed){
                    Touch next=touches.poll(400,java.util.concurrent.TimeUnit.MILLISECONDS);
                    if(next!=null&&next.grant==inputGrant&&!closed)link.touch(next);
                }
            }catch(InterruptedException|IOException e){if(!closed)fail(DISCONNECTED);}
        });
    }
    private void remoteTouch(Touch action){
        long now=SystemClock.elapsedRealtime();
        if(!inputAllowed(action.grant))return;
        if(posted.incrementAndGet()>40){posted.decrementAndGet();fail(DISCONNECTED);return;}
        main.post(()->{
            posted.decrementAndGet();
            TouchService input=TouchService.instance;
            if(input!=null&&inputAllowed(action.grant)&&(action.kind!=Touch.MOVE||SystemClock.elapsedRealtime()-now<500))input.apply(this,action);
        });
    }
    void permit(){
        if(phase==Phase.ASK)change(Phase.PERMIT);
    }
    void live(){
        if(closed||phase!=Phase.PERMIT)return;
        liveAt=SystemClock.elapsedRealtime();
        change(Phase.LIVE);
    }
    void resized(int w,int h){
        width=w;height=h;
        post(()->{
            if(!host&&phase==Phase.PENDING){
                liveAt=SystemClock.elapsedRealtime();
                change(Phase.WATCH);
                if(surface!=null){
                    readySince=SystemClock.elapsedRealtime();
                    signalDisplay();
                }
            } else if(monitor){if(window!=null)window.fit();}else if(ui!=null)ui.resized();
        });
    }

    private void listen(){
        try{
            Link.Identity identity=Lan.identity();
            if(closed)return;
            ServerSocket server=new ServerSocket();
            listener=server;
            server.setReuseAddress(true);
            server.bind(wired?UsbPort.endpoint():new InetSocketAddress(Lan.PORT),4);
            if(closed){server.close();return;}
            if(!wired&&trusted.isEmpty())try{
                DatagramSocket udp=new DatagramSocket(null);
                discovery=udp;
                udp.setReuseAddress(true);
                udp.bind(new InetSocketAddress(Lan.PORT));
                Lan.work("discover",()->Lan.respond(app,udp));
            }catch(SocketException ignored){Lan.close(discovery);}
            address=wired?"":Lan.ips();
            expiry=SystemClock.elapsedRealtime()+VALID;
            post(()->{change(Phase.OFFER);main.postDelayed(expiryCheck,VALID);});
            if(trusted.isEmpty()&&pin.length()==32&&ui instanceof MainActivity){
                Near near=((MainActivity)ui).near;if(near!=null)near.send(manual,pin);
            }
            if(reverse)Lan.work("ready",()->Trusted.ready(this));
            else if(!trusted.isEmpty())Lan.work("invite",()->Trusted.invite(this));
            int failures=0;
            while(!closed&&SystemClock.elapsedRealtime()<expiry){
                Socket attempt=server.accept();
                socket=attempt;
                if(closed||(wired?!attempt.getInetAddress().isLoopbackAddress():!Lan.local(attempt.getInetAddress()))||(pin.length()==32&&trusted.isEmpty()&&!manual.equals(attempt.getInetAddress().getHostAddress()))){Lan.close(attempt);continue;}
                try{
                    if(wired)UsbPort.announce(attempt,true);
                    Link ch=new Link(attempt,identity,password());
                    String other=ch.names((app.getResources().getConfiguration().smallestScreenWidthDp>=600?"\u200c":"\u200d")+name);if(!ch.peerType.isEmpty())History.prefs(app).edit().putString("kind."+other,ch.peerType).apply();
                    pairing(ch);
                    if(!trusted.isEmpty()){
                        joined=true;post(this::draw);
                        ch.tls.setSoTimeout(95000);
                        if(ch.in.readUnsignedByte()!=Link.WAIT)throw new IOException();
                    }
                    if(closed||SystemClock.elapsedRealtime()>=expiry){
                        Lan.close(ch);fail("Срок действия кода истёк.");return;
                    }
                    link=ch;peer=other;
                    if(!ch.controlsSupported)sendAudio=false;
                    ch.signal(Link.WAIT);
                    authenticated=true;refreshPair();
                }catch(Exception ex){
                    Lan.close(attempt);
                    if(closed)return;
                    if(joined){fail("Планшет не открыл просмотр. Попробуйте ещё раз.");return;}
                    Log.i("Pereliv","Pairing failed: "+ex.getClass().getSimpleName());
                    if(++failures>=8){fail("Слишком много попыток. Создайте новый код.");return;}
                    SystemClock.sleep(300);
                    continue;
                }
                Lan.close(server);Lan.close(discovery);
                post(()->{
                    main.removeCallbacks(expiryCheck);
                    if(reverse)Standby.announce(this);
                    change(Phase.ASK);
                    main.postDelayed(()->{
                        if(!closed&&(phase==Phase.ASK||phase==Phase.PERMIT))
                            end("Время ожидания подтверждения истекло.",Link.DENY);
                    },120000);
                });
                observeViewer();
                return;
            }
            fail("Срок действия кода истёк.");
        }catch(Exception ex){
            if(!closed){
                Log.w("Pereliv","Host",ex);
                fail(authenticated?DISCONNECTED:wired?"Не удалось запустить USB. Закройте другой сеанс и повторите.":"Не удалось открыть подключение. Проверьте Wi-Fi или точку доступа и попробуйте ещё раз.");
            }
        }finally{Lan.close(listener);Lan.close(discovery);if(closed)Lan.close(socket);}
    }

    private void observeViewer() throws IOException {
        link.tls.setSoTimeout(18000);
        while(!closed){
            int event=link.in.readUnsignedByte();
            if(event==Link.END||event==Link.CANCEL){
                fail(phase==Phase.LIVE?"Зритель отключился. Показ экрана остановлен.":"Запрос отменён на другом устройстве.");return;
            }
            if(link.resumeVideo&&(event==Link.HIDE||event==Link.SHOW)){
                hidden=event==Link.HIDE;
                if(!hidden)requestFrame=true;
                continue;
            }
            if(event==Link.GESTURE&&canControl()){
                remoteTouch(Touch.read(link.in));continue;
            }
            if(event!=Link.PING)throw new IOException("Unknown command");
            link.signal(Link.PING);
        }
    }

    private void connect(){
        boolean badCode=false;
        try{
            List<InetAddress> addresses;
            if(wired){
                listener=new ServerSocket();listener.setReuseAddress(true);
                listener.bind(UsbPort.endpoint(),2);
                if(closed){Lan.close(listener);return;}
                expiry=SystemClock.elapsedRealtime()+VALID;
                post(()->{change(Phase.OFFER);main.postDelayed(expiryCheck,VALID);});
                addresses=Collections.singletonList(InetAddress.getByName("127.0.0.1"));
            }else if(reverse){
                try{addresses=Collections.singletonList(Trusted.request(this));}
                catch(Exception e){fail("Нет ответа. Включите ожидание на другом устройстве. Если там удалили привязку, подключитесь заново по коду.");return;}
            }else if(manual.isEmpty()){
                discovery=new DatagramSocket();
                try{addresses=Lan.search(discovery);}finally{Lan.close(discovery);}
            }else addresses=Collections.singletonList(Lan.parse(manual));
            if(addresses.isEmpty()){
                fail("Устройство не найдено. Откройте на нём «Показать экран» и проверьте, что оба устройства в одной сети. Можно указать IP вручную.");
                return;
            }
            for(InetAddress addr:addresses){
                if(closed)return;
                Socket attempt=wired?listener.accept():new Socket();
                socket=attempt;
                try{
                    if(wired){
                        Lan.close(listener);
                        UsbPort.announce(attempt,false);
                    }else attempt.connect(new InetSocketAddress(addr,Lan.PORT),3500);
                    if(closed){Lan.close(attempt);return;}
                    post(()->change(Phase.CHECK));
                    Link ch=new Link(attempt,null,password());
                    String other=ch.names((app.getResources().getConfiguration().smallestScreenWidthDp>=600?"\u200c":"\u200d")+name);if(!ch.peerType.isEmpty())History.prefs(app).edit().putString("kind."+other,ch.peerType).apply();
                    pairing(ch);
                    if(!trusted.isEmpty()){
                        joined=true;
                        post(()->{
                            Standby.announce(this);
                            if(!monitor&&Standby.visible())foreground.countDown();
                        });
                        if(!foreground.await(90,java.util.concurrent.TimeUnit.SECONDS)||closed||Trusted.name(app,trusted).isEmpty())throw new IOException();
                        post(()->Standby.clear(this));
                        ch.signal(Link.WAIT);
                    }
                    if(ch.in.readUnsignedByte()!=Link.WAIT)throw new IOException("No request");
                    peer=other;
                    link=ch;
                    authenticated=true;refreshPair();
                    break;
                }catch(Exception ex){
                    Lan.close(attempt);
                    if(ex instanceof org.bouncycastle.crypto.CryptoException)badCode=true;
                    if(!closed)Log.i("Pereliv","Could not pair: "+ex.getClass().getSimpleName());
                }
            }
            if(!authenticated){
                if(wired){fail("Проверьте код, кабель и разрешение отладки по USB.");return;}
                if(reverse){fail("Не удалось подключиться к выбранному устройству.");return;}
                if(nearby()){
                    fail("Устройство не ответило на приглашение. Обновите оба устройства до 2.6, откройте «flowly» и повторите запрос.");return;
                }
                fail(badCode?"Код не подошёл или устарел. Проверьте шесть цифр на другом экране.":"Не удалось подключиться. Проверьте сеть и IP-адрес. Убедитесь, что на другом устройстве открыт код.");
                return;
            }
            if(closed)return;
            main.removeCallbacks(expiryCheck);
            // This is the viewer path only. The locked-screen receiver stays mirror-only.
            if(requested==3&&(!desktop()||!link.desktopModes)){
                fail("Второй монитор доступен при подключении к ПК с flowly для Windows.");return;
            }
            if(desktop()&&link.desktopModes){
                if(!monitor&&requested!=0)extended=requested==3;
                else if(!monitor){
                    post(()->change(Phase.DESKTOP));
                    if(!modeChosen.await(90,java.util.concurrent.TimeUnit.SECONDS)){
                        fail("Время выбора режима истекло. Подключитесь ещё раз.");return;
                    }
                    if(closed)return;
                }
                synchronized(link){
                    link.out.writeByte(extended?Link.EXTEND:Link.MIRROR);
                    if(link.adaptive){
                        android.util.DisplayMetrics dm=new android.util.DisplayMetrics();
                        app.getSystemService(android.view.WindowManager.class).getDefaultDisplay().getRealMetrics(dm);
                        int[] dimensions=ScreenFit.monitor(dm.widthPixels,dm.heightPixels,extended?History.prefs(app).getInt("ratio",0):0);
                        link.out.writeInt(dimensions[0]);
                        link.out.writeInt(dimensions[1]);
                        link.out.writeBoolean(History.prefs(app).getBoolean("pcCompatible",false));
                    }
                    link.out.flush();
                }
            }
            lastReply=SystemClock.elapsedRealtime();
            post(()->{change(Phase.PENDING);ViewerService.keep(this);});
            Lan.work("heartbeat",this::heartbeat);
            receive();
        }catch(Exception ex){
            if(!closed){
                Log.w("Pereliv","Receive",ex);
                fail(authenticated?DISCONNECTED:nearby()?"Не удалось открыть соединение. Проверьте Wi-Fi и повторите приглашение.":"Проверьте Wi-Fi. Если поиск не работает, укажите IP-адрес вручную.");
            }
        }finally{
            Lan.close(discovery);
            if(closed)Lan.close(socket);
        }
    }
    private void heartbeat(){
        try{
            while(!closed){
                if(SystemClock.elapsedRealtime()-lastReply>20000){fail(DISCONNECTED);return;}
                if(desktop()&&surface!=null&&phase==Phase.WATCH&&readySince!=0){
                    long delay=SystemClock.elapsedRealtime()-Math.max(readySince,lastPaint);
                    if(delay>4300&&!compatibility&&adaptive())fallback();
                    if(delay>14000){fail("Не пришло изображение с ПК. Проверьте дисплей в менеджере мониторов flowly и подключитесь заново.");return;}
                }
                link.signal(Link.PING);
                SystemClock.sleep(1800);
            }
        }catch(IOException ex){if(!closed)fail(DISCONNECTED);}
    }
    private static byte[] parameter(DataInputStream d) throws IOException {
        int n=d.readInt();
        if(n<0||n>65536)throw new IOException("Invalid video configuration");
        byte[] b=new byte[n];d.readFully(b);return b;
    }
    private void receive() throws Exception {
        Player player=new Player(this);
        DataInputStream d=link.in;
        link.tls.setSoTimeout(21000);
        byte[] buffer=new byte[128*1024];
        try{
            while(!closed){
                int type=d.readUnsignedByte();
                player.idle();
                lastReply=SystemClock.elapsedRealtime();
                if(type==Link.PING)continue;
                if(type==Link.AUDIO&&canControl()){
                    sound.packet(d);continue;
                }
                if(type==Link.CONTROL&&canControl()){
                    long grant=d.readLong();
                    if(!monitor&&width>0&&!closed){
                        inputGrant=grant;
                        if(grant!=0)everAllowed=true;
                        post(()->{if(ui!=null)ui.inputChanged();});
                    }
                    continue;
                }
                if(type==Link.DESKTOP_START&&adaptive()&&width==0){
                    int w=d.readInt(),h=d.readInt();
                    if(w<32||h<32||w>2048||h>2048||w*h>2304000)throw new IOException("Bad desktop size");
                    awaitingPicture=true;
                    resized(w,h);continue;
                }
                if(type==Link.VIDEO_ERROR&&adaptive()){
                    fail("Windows не удалось получить изображение. Проверьте, что экран включён и сеанс Windows разблокирован.");return;
                }
                if(type==Link.STILL&&adaptive()&&width>0){
                    int size=d.readInt();
                    if(size<=0||size>Link.MAX_FRAME)throw new IOException("Bad image size");
                    if(buffer.length<size)buffer=new byte[size];
                    d.readFully(buffer,0,size);picture(player,buffer,size);continue;
                }
                if(type==Link.MONITOR_ERROR&&extended){
                    fail("Второй экран недоступен. На ПК откройте настройки flowly → Второй монитор. Проверьте драйвер и режим «Расширить».");return;
                }
                if(type==Link.DENY){fail("На другом устройстве отклонили запрос на показ экрана.");return;}
                if(type==Link.END){fail(ENDED);return;}
                if(compatibility)throw new IOException("Unexpected codec change");
                if(type==Link.CONFIG){
                    inputGrant=0;
                    int w=d.readInt(),h=d.readInt();
                    if(w<32||h<32||w>2048||h>2048||w*h>2304000)throw new IOException("Bad size");
                    byte[] csd0=parameter(d),csd1=parameter(d);
                    if(desktop()){awaitingPicture=true;readySince=SystemClock.elapsedRealtime();}
                    resized(w,h);
                    player.prepare(w,h,csd0,csd1);
                    continue;
                }
                if(type!=Link.FRAME)throw new IOException("Unknown packet");
                int size=d.readInt();
                long time=d.readLong();int flags=d.readInt();
                if(size<=0||size>Link.MAX_FRAME)throw new IOException("Malformed video");
                if(buffer.length<size)buffer=new byte[size];
                d.readFully(buffer,0,size);
                player.put(buffer,size,time,flags);
            }
        }finally{sound.close();player.release();}
    }
}
