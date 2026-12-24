package ru.merwleem.flowly;

import android.content.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.database.Cursor;
import android.os.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;


/** One explicit offer at a time. No path supplied by a client is opened as a file. */
final class Drop {
    static final int PORT=42791, MAGIC=0x50464c32;
    static final int SEND=1, RECEIVE=2, LOCAL=3, WORLD=4, CLOUD=5;
    final MainActivity ui;
    final int mode;
    final Handler handler=new Handler(Looper.getMainLooper());
    final ArrayList<Uri> files;
    final ArrayList<String> names=new ArrayList<>();
    final String code,ip,text;
    volatile String label="",url="",status="Подготовка…",peer="";
    volatile long size=-1;
    volatile boolean stopped,done,ask;
    volatile ServerSocket listener;
    volatile DatagramSocket udp;
    volatile Socket socket;
    volatile Link link;

    final Set<Closeable> open=java.util.concurrent.ConcurrentHashMap.newKeySet();
    volatile javax.net.ssl.HttpsURLConnection upload;
    volatile List<String> urls=Collections.emptyList();
    volatile boolean uploaded;
    volatile OutputStream target;
    volatile Uri destination;
    volatile boolean saved,automatic,temporary,exporting,exported;
    volatile Uri cached;
    void discard(){stop();Inbox.discard(cached);}
    void export(Uri to){
        if(!temporary||exporting||exported||!saved)return;
        exporting=true;ui.redraw();
        Lan.work("keep-file",()->{
            try(InputStream in=ui.getContentResolver().openInputStream(cached);
                OutputStream out=ui.getContentResolver().openOutputStream(to,"wt")){
                byte[] b=new byte[65536];int n;
                while((n=in.read(b))!=-1)out.write(b,0,n);
                out.flush();
            }catch(Exception e){
                handler.post(()->{exporting=false;status="Не удалось сохранить копию. Выберите другую папку.";if(ui.drop==this)ui.redraw();});return;
            }
            handler.post(()->{exporting=false;exported=true;status="Копия сохранена";if(ui.drop==this)ui.redraw();});
        });
    }
    private final java.util.concurrent.CountDownLatch accepted=new java.util.concurrent.CountDownLatch(1);
    private final Runnable expiry=()->finish("Время ожидания истекло");
    private long last;
    Drop(MainActivity a,int m,List<Uri> picked,String value,String pin,String host){
        ui=a;mode=m;files=new ArrayList<>(picked);code=pin==null?Lan.code():pin;ip=host;text=value;
    }
    void start(){
        handler.postDelayed(expiry,600000);
        Lan.work("files",()->{
            try{
                if(mode==RECEIVE){receive();return;}
                prepare();
                if(stopped)return;
                if(mode==SEND)send();
                if(mode==CLOUD)publish();
                if(mode==LOCAL||mode==WORLD)serve(mode==WORLD);
            }catch(Exception e){
                if(!stopped)finish(mode==CLOUD?"Не удалось загрузить на tmpfiles.org. Проверьте сеть и свободное место или выберите сервер на телефоне.":
                    mode==LOCAL?"Нет доступного локального адреса. Подключитесь к Wi-Fi или включите точку доступа и повторите.":
                    mode==WORLD?"Не удалось открыть сервер. Проверьте адрес и убедитесь, что порт 42881 свободен.":
                    mode==RECEIVE?"Не удалось принять файл. Проверьте код, сеть и свободное место.":
                    "Передача прервана. Проверьте доступ к файлу и сеть.");
            }finally{
                close();
                if(!saved)Inbox.discard(cached);
                if(automatic&&!saved&&destination!=null)try{
                    android.provider.DocumentsContract.deleteDocument(ui.getContentResolver(),destination);
                }catch(Exception ignored){}
            }
        });
    }
    void show(String s){
        status=s;
        handler.post(()->{if(!stopped&&ui.drop==this)ui.redraw();});
    }
    void stop(){
        stopped=true;accepted.countDown();handler.removeCallbacks(expiry);
        Lan.work("stop-file",this::close);
    }
    void close(){
        Lan.close(listener);Lan.close(udp);Lan.close(socket);Lan.close(link);

        for(Closeable c:open)Lan.close(c);
        Lan.close(target);
        javax.net.ssl.HttpsURLConnection conn=upload;
        if(conn!=null)conn.disconnect();
    }
    synchronized void finish(String s){
        if(stopped)return;
        status=s;url="";done=true;ask=false;stop();
        handler.post(()->{if(ui.drop==this)ui.redraw();});
    }
    static String clean(String name){
        if(name==null)return "file";
        String s=name.replaceAll("[\\p{C}\\\\/:*?\"<>|]","_").replaceAll("^\\.+","").trim();
        if(s.isEmpty())return "file";
        return s.substring(0,Math.min(140,s.length()));
    }
    void prepare(){
        if(!text.isEmpty()){label="Ссылка.txt";size=text.getBytes(StandardCharsets.UTF_8).length;return;}
        for(Uri u:files){
            String name="file";
            try(Cursor c=ui.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
                if(c!=null&&c.moveToFirst()){
                    name=clean(c.getString(0));if(files.size()==1&&!c.isNull(1))size=c.getLong(1);
                }
            }catch(Exception ignored){}
            names.add(name);
        }
        label=names.size()==1?names.get(0):"Pereliv-"+names.size()+".zip";
    }
    private void copy(Uri u,OutputStream out)throws IOException{
        try(InputStream in=ui.getContentResolver().openInputStream(u)){
            if(in==null)throw new IOException();
            open.add(in);try{byte[] buf=new byte[65536];int n;
            while(!stopped&&(n=in.read(buf))!=-1)out.write(buf,0,n);
            if(stopped)throw new IOException();
        }finally{open.remove(in);}
        }
    }
    private void writeFile(OutputStream out)throws IOException{
        if(stopped)throw new IOException();
        if(!text.isEmpty())out.write(text.getBytes(StandardCharsets.UTF_8));
        else if(files.size()==1)copy(files.get(0),out);
        else{
            try(ZipOutputStream z=new ZipOutputStream(new FilterOutputStream(out){
                @Override public void close()throws IOException{out.flush();}
                @Override public void write(byte[] b,int off,int n)throws IOException{out.write(b,off,n);}
            })){
                z.setLevel(1);
                for(int i=0;i<files.size();i++){
                    z.putNextEntry(new ZipEntry((i+1)+"-"+names.get(i)));
                    copy(files.get(i),z);z.closeEntry();
                }
            }
        }
        out.flush();
    }
    void progress(long n){
        long now=SystemClock.elapsedRealtime();
        if(now-last<450)return;
        last=now;
        String s=android.text.format.Formatter.formatFileSize(ui,n);
        if(size>0)s+="  ·  "+Math.min(100,(long)(100d*n/size))+" %";
        final String msg=s;
        handler.post(()->{if(ui.drop==this&&!stopped&&ui.transferInfo!=null)ui.transferInfo.setText(msg);});
    }
    private void send()throws Exception{
        Link.Identity identity=Lan.identity();
        listener=new ServerSocket();listener.setReuseAddress(true);listener.bind(new InetSocketAddress(PORT),2);
        if(stopped)return;
        try{
            udp=new DatagramSocket(PORT);
            Lan.work("find-files",()->Lan.respond(ui.getApplicationContext(),udp));
        }catch(IOException ignored){}
        show("Введите код на принимающем устройстве");
        for(int i=0;i<6&&!stopped;i++){
            socket=listener.accept();
            if(stopped)return;
            if(!Lan.local(socket.getInetAddress())){socket.close();continue;}
            try{
                link=new Link(socket,identity,code);peer=link.names(Session.device(ui));
                if(link.in.readInt()!=MAGIC)throw new IOException();
                break;
            }catch(Exception ex){Lan.close(socket);link=null;}
        }
        if(link==null)throw new IOException();
        Lan.close(listener);Lan.close(udp);
        ask=true;show("Отправить устройству «"+peer+"»?");
        if(!accepted.await(120,java.util.concurrent.TimeUnit.SECONDS))throw new IOException();
        if(stopped)return;
        link.tls.setSoTimeout(150000);
        DataOutputStream d=link.out;
        d.writeInt(MAGIC);d.writeUTF(label);d.writeLong(size);d.flush();
        show("Ожидаем готовности получателя");
        if(link.in.readInt()!=MAGIC)throw new IOException();
        handler.removeCallbacks(expiry);show("Отправка на «"+peer+"»");
        writeFile(new OutputStream(){
            long total;
            public void write(int v)throws IOException{write(new byte[]{(byte)v});}
            public void write(byte[] b,int off,int n)throws IOException{
                if(stopped)throw new IOException();
                while(n>0){int k=Math.min(65536,n);d.writeInt(k);d.write(b,off,k);off+=k;n-=k;total+=k;}
                progress(total);
            }
            public void flush()throws IOException{d.flush();}
        });
        d.writeInt(0);d.flush();
        if(link.in.readInt()!=MAGIC)throw new IOException();
        finish("Файл сохранён на устройстве «"+peer+"»");
    }
    void approve(Uri uri){destination=uri;ask=false;accepted.countDown();show("Подключаемся…");}
    private void receive()throws Exception{
        show("Ищем отправителя…");
        List<InetAddress> addresses;
        if(!ip.isEmpty())addresses=Collections.singletonList(Lan.parse(ip));
        else{udp=new DatagramSocket();addresses=Lan.search(udp,PORT);udp.close();}
        for(InetAddress addr:addresses){
            if(stopped)return;
            try{
                socket=new Socket();socket.connect(new InetSocketAddress(addr,PORT),4000);
                link=new Link(socket,null,code);peer=link.names(Session.device(ui));
                link.out.writeInt(MAGIC);link.out.flush();break;
            }catch(Exception e){Lan.close(socket);link=null;}
        }
        if(link==null)throw new IOException();
        show("Ждём подтверждения на «"+peer+"»");
        link.tls.setSoTimeout(150000);
        DataInputStream d=link.in;
        if(d.readInt()!=MAGIC)throw new IOException();
        label=clean(d.readUTF());size=d.readLong();
        if(size< -1)throw new IOException();
        String folder=ui.getSharedPreferences("prefs",Context.MODE_PRIVATE).getString("saveTree","");
        if(!folder.isEmpty()&&!stopped){
            try{
                Uri tree=Uri.parse(folder);
                Uri parent=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,android.provider.DocumentsContract.getTreeDocumentId(tree));
                destination=android.provider.DocumentsContract.createDocument(ui.getContentResolver(),parent,MediaFile.type(label),label);
                automatic=destination!=null;
            }catch(Exception ignored){}
        }
        File temp=null;
        if(!automatic){
            if(stopped)return;
            temporary=true;
            if(size>Math.max(0,ui.getCacheDir().getUsableSpace()-33554432L)){
                finish("Недостаточно места для временного просмотра.");return;
            }
            cached=Inbox.create(ui,label);destination=cached;temp=Inbox.items.get(cached);
        }
        if(destination==null||stopped)return;
        handler.removeCallbacks(expiry);show(temporary?"Получаем файл для просмотра…":"Сохраняем файл");
        try(OutputStream out=temporary?new FileOutputStream(temp):ui.getContentResolver().openOutputStream(destination,"wt")){
            if(out==null)throw new IOException();
            target=out;link.out.writeInt(MAGIC);link.out.flush();
            byte[] buf=new byte[65536];long total=0;
            while(!stopped){
                int n=d.readInt();if(n==0)break;
                if(n<0||n>buf.length||(size>=0&&n>size-total))throw new IOException();
                if(temporary&&(total>>22)!=((total+n)>>22)&&temp.getUsableSpace()<33554432L)throw new IOException();
                d.readFully(buf,0,n);out.write(buf,0,n);total+=n;progress(total);
            }
            if(stopped||(size>=0&&total!=size))throw new IOException();
        }
        target=null;saved=true;
        try{link.out.writeInt(MAGIC);link.out.flush();}catch(IOException ignored){}
        finish(automatic?"Файл сохранён в выбранной папке":folder.isEmpty()?"Можно открыть без сохранения":"Папка недоступна. Файл открыт временно");
    }
    static String token(){
        byte[] b=new byte[24];Lan.rng.nextBytes(b);
        return android.util.Base64.encodeToString(b,11);
    }
    String disposition(String label)throws IOException{
        return "attachment; filename=\""+label.replaceAll("[^a-zA-Z0-9._-]","_")+"\"; filename*=UTF-8''"+URLEncoder.encode(label,"UTF-8").replace("+","%20");
    }
    static final int PUBLIC_PORT=42881;
    static String address(String value){
        String raw=value.trim();
        if(raw.startsWith("[")&&raw.endsWith("]"))raw=raw.substring(1,raw.length()-1);
        try{
            if(raw.contains(":")&&raw.matches("[0-9A-Fa-f:]{2,39}")){
                InetAddress a=InetAddress.getByName(raw);
                if(a instanceof Inet6Address&&(a.getAddress()[0]&0xe0)==0x20)
                    return "["+a.getHostAddress()+"]";
            }else if(raw.matches("[0-9]{1,3}([.][0-9]{1,3}){3}")){
                String[] parts=raw.split("[.]");
                int first=Integer.parseInt(parts[0]),second=Integer.parseInt(parts[1]);
                if(first==0||first==127||first>=224||first==10||(first==172&&second>=16&&second<=31)||
                    (first==192&&second==168)||(first==169&&second==254)||(first==100&&second>=64&&second<=127))return "";
                for(String part:parts)if(Integer.parseInt(part)>255||(part.length()>1&&part.startsWith("0")))return "";
                return raw;
            }
        }catch(Exception ignored){}
        return "";
    }
    static String publicAddress(Context app){
        try{
            android.net.ConnectivityManager cm=app.getSystemService(android.net.ConnectivityManager.class);
            android.net.LinkProperties lp=cm.getLinkProperties(cm.getActiveNetwork());
            if(lp!=null){
                String v6="";
                for(android.net.LinkAddress la:lp.getLinkAddresses()){
                    InetAddress ip=la.getAddress();
                    String candidate=address(ip.getHostAddress().split("%")[0]);
                    if(candidate.isEmpty())continue;
                    if(ip instanceof Inet4Address)return candidate;
                    v6=candidate;
                }
                return v6;
            }
        }catch(RuntimeException ignored){}
        return "";
    }
    private void serve(boolean internet)throws Exception{
        List<String> hosts=Arrays.asList((internet?address(ip):Lan.ips()).split("  ·  "));
        if(hosts.get(0).isEmpty())throw new IOException();
        listener=new ServerSocket();
        listener.setReuseAddress(true);
        if(internet){
            String host=hosts.get(0);
            listener.bind(host.startsWith("[")?new InetSocketAddress(InetAddress.getByName(host),PUBLIC_PORT):new InetSocketAddress(PUBLIC_PORT),16);
        }else{
            try{listener.bind(new InetSocketAddress(53317),16);}
            catch(BindException busy){Lan.close(listener);listener=new ServerSocket(0,16);}
        }
        if(stopped)return;
        String path="/"+token()+"/";
        List<String> links=new ArrayList<>();
        for(String h:hosts)links.add("http://"+h+":"+listener.getLocalPort()+path);
        byte[] page=page(path);
        urls=links;url=links.get(0);
        show(internet?"Сервер запущен на 10 минут. Доступ извне зависит от сети.":"Откройте QR-код в той же сети Wi-Fi · 10 минут");
        java.util.concurrent.Semaphore slots=new java.util.concurrent.Semaphore(8);
        while(!stopped){
            Socket client=listener.accept();
            if(stopped||(!internet&&(!Lan.local(client.getInetAddress())||!hosts.contains(client.getLocalAddress().getHostAddress())))||!slots.tryAcquire()){
                Lan.close(client);continue;
            }
            open.add(client);
            Lan.work("browser",()->{
                try{if(!stopped)respond(client,path,page);}
                catch(Exception ignored){}
                finally{Lan.close(client);open.remove(client);slots.release();}
            });
        }
    }
    private byte[] page(String path){
        StringBuilder html=new StringBuilder("<!doctype html><html lang=ru><meta charset=utf-8><meta name=viewport content='width=device-width, initial-scale=1'><title>flowly</title>"+
            "<style>body{background:#f4f1ff;color:#282342;font:17px system-ui;margin:6vh auto;padding:20px;max-width:530px}main{background:white;border-radius:36px;padding:24px}"+
            "b{color:#5943bc}h1{font-size:30px;font-weight:600}a{display:flex;justify-content:space-between;gap:12px;padding:18px;margin:6px 0;background:#eae5ff;border-radius:18px;text-decoration:none;color:#332876;overflow-wrap:anywhere}"+
            "a:first-of-type{background:#5943bc;color:white;border-radius:30px}a:after{content:'↓'}small{display:block;margin-top:24px;line-height:1.55}</style>"+
            "<main><b>◉　flowly</b><h1>Скачать с устройства</h1>");
        html.append("<a download href='").append(path).append("all'>").append(files.size()>1?"Скачать всё · ZIP":android.text.TextUtils.htmlEncode(label)).append("</a>");
        if(files.size()>1)for(int i=0;i<names.size();i++)html.append("<a download href='").append(path).append(i).append("'>").append(android.text.TextUtils.htmlEncode(names.get(i))).append("</a>");
        return html.append("<small>Ссылка действует 10 минут с момента создания. Оставьте приложение открытым на отправителе до конца скачивания.</small></main></html>").toString().getBytes(StandardCharsets.UTF_8);
    }
    private void respond(Socket client,String path,byte[] page)throws IOException{
        client.setSoTimeout(3500);
        long end=SystemClock.elapsedRealtime()+5000;
        InputStream in=new BufferedInputStream(client.getInputStream());
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        int tail=0;
        while(buf.size()<16384&&SystemClock.elapsedRealtime()<end){
            int v=in.read();if(v<0)return;buf.write(v);tail=tail<<8|v;
            if(tail==0x0d0a0d0a)break;
        }
        if(tail!=0x0d0a0d0a)return;
        String[] parts=buf.toString("ISO-8859-1").split("\r\n",2)[0].split(" ",3);
        if(parts.length!=3)return;
        boolean head=parts[0].equals("HEAD");
        String key=parts[1].startsWith(path)?parts[1].substring(path.length()):"?";
        boolean index=key.isEmpty();
        int n=key.matches("[0-9]{1,6}")?Integer.parseInt(key):-1;
        OutputStream out=new BufferedOutputStream(client.getOutputStream(),65536);
        if((!head&&!parts[0].equals("GET"))||(!index&&!key.equals("all")&&(n<0||n>=files.size()))){
            out.write("HTTP/1.1 404 Not Found\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".getBytes());out.flush();return;
        }
        long len=index?page.length:n<0?size:-1;
        String type=index?"text/html; charset=utf-8":"application/octet-stream\r\nContent-Disposition: "+disposition(n<0?label:names.get(n));
        String h="HTTP/1.1 200 OK\r\nContent-Type: "+type+"\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n"+(len<0?"":"Content-Length: "+len+"\r\n")+"\r\n";
        out.write(h.getBytes(StandardCharsets.US_ASCII));
        if(!head){
            if(index)out.write(page);
            else if(n<0)writeFile(out);
            else copy(files.get(n),out);
        }
        out.flush();
    }
    static class TooLarge extends IOException {}
    private void publish()throws Exception{
        final long limit=100000000;
        if(size>limit){finish("Файл больше 100 МБ. Выберите сервер на телефоне.");return;}
        show("Подготовка к загрузке…");
        File tmp=File.createTempFile("share-", ".tmp",ui.getCacheDir());
        try{
            try(OutputStream stage=new BufferedOutputStream(new FilterOutputStream(new FileOutputStream(tmp)){
                long count;
                public void write(byte[] b,int off,int len)throws IOException{
                    if((count+=len)>limit)throw new TooLarge();
                    out.write(b,off,len);
                }
                public void write(int v)throws IOException{
                    if(++count>limit)throw new TooLarge();
                    out.write(v);
                }
            })){writeFile(stage);}
            if(stopped)return;
            size=tmp.length();
            String boundary="Pereliv"+token();
            byte[] pre=("--"+boundary+"\r\nContent-Disposition: form-data; name=\"expire\"\r\n\r\n3600\r\n--"+boundary+
                "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+label+"\"\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8);
            byte[] post=("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.US_ASCII);
            javax.net.ssl.HttpsURLConnection c=(javax.net.ssl.HttpsURLConnection)new URL("https://tmpfiles.org/api/v1/upload").openConnection();
            upload=c;
            if(stopped)return;
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(60000);
            c.setDoOutput(true);c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
            c.setFixedLengthStreamingMode(size+pre.length+post.length);
            show("Загрузка на tmpfiles.org…");
            try(InputStream input=new FileInputStream(tmp);OutputStream out=c.getOutputStream()){
                if(stopped)return;
                out.write(pre);long sent=0;int n;byte[] buf=new byte[65536];
                while(!stopped&&(n=input.read(buf))!=-1){out.write(buf,0,n);progress(sent+=n);}
                if(stopped)return;
                out.write(post);
            }
            int rc=c.getResponseCode();
            if(rc==413)throw new TooLarge();
            if(rc/100!=2){finish("Сервис отклонил загрузку (HTTP "+rc+"). Попробуйте передачу с телефона.");return;}
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                int n;byte[] buf=new byte[2048];
                while((n=in.read(buf))!=-1){if(data.size()+n>32768)throw new IOException();data.write(buf,0,n);}
            }
            org.json.JSONObject response=new org.json.JSONObject(data.toString("UTF-8"));
            if(!"success".equals(response.optString("status")))throw new IOException();
            String result=response.getJSONObject("data").getString("url").replaceFirst("^http://","https://");
            if(!result.startsWith("https://tmpfiles.org/")||result.length()>2048)throw new IOException();
            synchronized(this){
                if(stopped)return;
                handler.removeCallbacks(expiry);
                uploaded=true;url=result;
                show("Ссылка готова · tmpfiles.org · 1 час");
            }
        }catch(TooLarge e){finish("Размер превышает 100 МБ. Выберите сервер на телефоне.");}
        finally{tmp.delete();}
    }
}
