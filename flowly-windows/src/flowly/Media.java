package ru.pereliv.flow;

import java.io.*;
import java.util.*;
import java.awt.*;
import java.awt.image.*;
import java.nio.file.*;
import javax.sound.sampled.*;
import static ru.pereliv.flow.Net.*;

final class Media {
    final Flow f;
    volatile SourceDataLine output;
    volatile Process decoder;
    volatile OutputStream feed;
    final boolean fast=App.pref.getBoolean("fast",true);
    java.util.concurrent.ArrayBlockingQueue<byte[]> pending;
    boolean recovering;
    long lastSync;
    static final byte[] AUD={0,0,0,1,9,(byte)240};
    volatile boolean shown;
    int width,height;
    Media(Flow flow){f=flow;}
    Process run(String... args)throws IOException{
        ArrayList<String> cmd=new ArrayList<>(Arrays.asList(Path.of("ffmpeg.exe").toAbsolutePath().toString(),"-hide_banner","-loglevel","error","-nostdin"));
        cmd.addAll(Arrays.asList(args));
        Process p=new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        f.process=p;
        if(f.closed){p.destroyForcibly();throw new IOException();}
        return p;
    }
    void closeAudio(){SourceDataLine l=output;if(l!=null)work(()->{l.stop();l.close();});}
    void audio(byte[] block)throws Exception{
        if(!f.sound||block.length==0)return;
        if(output==null){
            try{
                AudioFormat format=new AudioFormat(48000,16,2,true,false);
                output=AudioSystem.getSourceDataLine(format);output.open(format,19200);output.start();
            }catch(Exception e){f.sound=false;f.status("Аудиовыход недоступен");return;}
        }
        if(output.available()>=block.length)output.write(block,0,block.length);
    }
    byte[] bytes(int count,int max)throws Exception{
        f.check(count>=0&&count<=max);byte[] b=new byte[count];f.link.in.readFully(b);return b;
    }
    void decoder(int w,int h,byte[] sps,byte[] pps)throws Exception{
        Process old=decoder;decoder=null;if(old!=null)old.destroyForcibly();
        int max=fast?1152:2048;
        double scale=Math.min(1,max/(double)Math.max(w,h));
        final int outW=(int)Math.round(w*scale),outH=(int)Math.round(h*scale);
        Process p=run("-filter_threads","2","-probesize","32","-analyzeduration","0","-flags","low_delay","-thread_type","slice","-threads","2","-f","h264","-blocksize","4096","-i","pipe:0","-an","-vf","scale="+outW+":"+outH+":flags=fast_bilinear","-pix_fmt","bgr24","-fps_mode","passthrough","-threads","1","-flush_packets","1","-f","rawvideo","pipe:1");
        decoder=p;feed=new BufferedOutputStream(p.getOutputStream(),65536);
        work(()->{
            try(InputStream video=p.getInputStream()){
                BufferedImage[] frames=new BufferedImage[3];
                for(int i=0;i<3;i++)frames[i]=new BufferedImage(outW,outH,BufferedImage.TYPE_3BYTE_BGR);
                int i=0;
                while(!f.closed&&decoder==p){
                    BufferedImage img=frames[i++%3];byte[] b=((DataBufferByte)img.getRaster().getDataBuffer()).getData();
                    int offset=0;
                    while(offset<b.length){
                        int bytes=video.read(b,offset,b.length-offset);
                        if(bytes<0)break;
                        offset+=bytes;
                    }
                    if(offset<b.length)break;
                    if(decoder==p&&!f.closed)f.ui.canvas.present(f,img);
                }
            }catch(Exception ignored){}
            if(!f.closed&&decoder==p)f.stop("Не удалось декодировать видео");
        });
        OutputStream sink=feed;
        annex(sink,sps);annex(sink,pps);sink.flush();
        recovering=false;
        var queue=new java.util.concurrent.ArrayBlockingQueue<byte[]>(fast?3:12);
        pending=queue;
        work(()->{
            try{
                while(!f.closed&&decoder==p){
                    byte[] data=queue.poll(250,java.util.concurrent.TimeUnit.MILLISECONDS);
                    if(data==null)continue;
                    annex(sink,data);
                    // Delimit this access unit even when Android stops producing frames.
                    sink.write(AUD);sink.flush();
                }
            }catch(Exception e){if(!f.closed&&decoder==p)f.stop("Видеопоток прерван");}
        });
    }
    void annex(OutputStream feed,byte[] b)throws IOException{
        if(b.length==0)return;
        if(b.length>3&&b[0]==0&&b[1]==0&&(b[2]==1||b[2]==0&&b[3]==1)){feed.write(b);return;}
        byte[] prefix={0,0,0,1};
        int pos=0;
        while(pos+4<=b.length){
            int n=java.nio.ByteBuffer.wrap(b,pos,4).getInt();
            if(n<=0||n>b.length-pos-4)break;
            feed.write(prefix);feed.write(b,pos+4,n);pos+=4+n;
        }
        if(pos==0){feed.write(prefix);feed.write(b);}
    }
    void receive()throws Exception{
        DataInputStream d=f.link.in;
        while(!f.closed){
            int t=d.readUnsignedByte();
            if(t==Link.PING)continue;
            if(t==Link.END||t==Link.DENY){f.stop(t==Link.END?"Показ завершён":"Показ отклонён");return;}
            if(t==Link.CONTROL){f.grant=d.readLong();f.ui.later(f,()->f.ui.control(f));continue;}
            if(t==Link.AUDIO){audio(bytes(d.readUnsignedShort(),3840));continue;}
            if(t==Link.CONFIG){
                int w=d.readInt(),h=d.readInt();f.check(w>=32&&w<=2048&&h>=32&&h<=2048&&w*h<=2304000);
                f.grant=0;
                decoder(w,h,bytes(d.readInt(),65536),bytes(d.readInt(),65536));
                f.ui.later(f,()->f.ui.active(f));continue;
            }
            f.check(t==Link.FRAME&&feed!=null);
            int size=d.readInt();d.readLong();int flags=d.readInt();
            byte[] data=bytes(size,Link.MAX_FRAME);
            boolean key=(flags&1)!=0;
            if(key&&fast)pending.clear();
            if(pending.remainingCapacity()==0){
                pending.clear();recovering=true;
            }
            if(recovering&&!key){
                long now=System.nanoTime();
                if(f.link.resumeVideo&&(lastSync==0||now-lastSync>400000000L)){lastSync=now;f.link.signal(Link.SHOW);}
                continue;
            }
            recovering=false;pending.offer(data);
        }
    }
    final GraphicsDevice primary=GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
    int target,frames;
    long sample;
    boolean dxgi;
    void capture()throws Exception{
        DisplayMode dm=primary.getDisplayMode();
        Rectangle screen=f.display==null?new Rectangle(0,0,dm.getWidth(),dm.getHeight()):f.display.area;
        int sw=screen.width,sh=screen.height;
        int limit=new int[]{960,1280,1920}[App.pref.getInt("quality",1)];
        if(f.adaptive)limit=Math.min(limit,Math.max(640,f.clientWidth));
        double ratio=Math.min(Math.sqrt(2304000.0/sw/sh),Math.min(1,limit/(double)Math.max(sw,sh)));
        width=Math.max(32,(int)(sw*ratio)/2*2);height=Math.max(32,(int)(sh*ratio)/2*2);
        target=f.extended&&App.pref.getBoolean("monitor60",true)?60:new int[]{60,30,20,45}[App.pref.getInt("fps",0)];
        if(f.sound)work(()->Loopback.capture(f));
        if(f.adaptive){
            f.lastPaint=System.nanoTime();
            f.link.desktopStart(width,height);
            work(()->{
                while(!f.closed&&!f.compatibility){
                    try{Thread.sleep(500);}catch(InterruptedException ignored){return;}
                    if(!f.paused&&System.nanoTime()-f.lastPaint>5500000000L)f.fallback();
                }
            });
        }
        try{
            boolean single=GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices().length==1;
            if(!f.compatibility&&!f.extended&&single&&App.pref.getBoolean("dxgi",true)){
                try{capturePipe(true,false,sw,sh);}catch(IOException e){if(shown||f.closed)throw e;}
            }
            if(f.extended&&f.display!=null&&!f.closed&&!f.compatibility){
                try{capturePipe(false,true,sw,sh);}catch(IOException e){if(shown||f.closed)throw e;}
            }
            if(!shown&&!f.closed&&!f.compatibility)capturePipe(false,false,sw,sh);
        }catch(IOException ex){if(!f.adaptive||f.closed)throw ex;}
        if(f.adaptive&&!f.closed){
            f.compatibility=true;
            try{compatible(sw,sh);}
            catch(IOException|RuntimeException|LinkageError failure){
                if(!f.closed){
                    try{f.link.signal(Link.VIDEO_ERROR);}catch(IOException ignored){}
                    f.stop("Не удалось получить изображение. Проверьте дисплей и разблокируйте Windows.");
                }
            }
        }
        if(!f.closed)f.stop("Не удалось продолжить захват экрана. Выберите другой режим в настройках.");
    }
    void compatible(int sw,int sh)throws Exception{
        f.status("Совместимый режим  ·  "+width+" × "+height);
        validateDisplay();
        try(DesktopFrames capture=new DesktopFrames(f.display,sw,sh,width,height)){
            while(!f.closed){
                if(f.paused){Thread.sleep(100);continue;}
                long start=System.nanoTime();
                validateDisplay();
                byte[] frame=capture.next();
                validateDisplay();
                if(f.closed||f.paused)continue;
                f.link.still(frame);
                if(!shown){shown=true;f.publishControl();}
                long left=1000000000L/(f.extended?target:Math.min(15,target))-(System.nanoTime()-start);
                if(left>0)java.util.concurrent.locks.LockSupport.parkNanos(left);
            }
        }
    }
    // Use a frame-sized local pipe instead of the small default process stdin.
    // Bind to the actual encoder PID before sending any screen data.
    interface Pipes extends com.sun.jna.win32.StdCallLibrary {
        com.sun.jna.Pointer CreateNamedPipeW(com.sun.jna.WString name,int access,int mode,int count,int out,int in,int timeout,com.sun.jna.Pointer sa);
        int ConnectNamedPipe(com.sun.jna.Pointer h,com.sun.jna.Pointer overlap);
        int GetNamedPipeClientProcessId(com.sun.jna.Pointer h,int[] pid);
        int SetNamedPipeHandleState(com.sun.jna.Pointer h,int[] mode,com.sun.jna.Pointer count,com.sun.jna.Pointer timeout);
        int WriteFile(com.sun.jna.Pointer h,com.sun.jna.Pointer buf,int size,int[] written,com.sun.jna.Pointer overlap);
        int CloseHandle(com.sun.jna.Pointer h);
    }
    void feedDisplay(Process p,Rectangle area,Pipes api,com.sun.jna.Pointer pipe){
        try(DesktopFrames grab=new DesktopFrames(f.display,area.width,area.height,width,height)){
            int[] n={0};
            long end=System.nanoTime()+3000000000L;
            api.ConnectNamedPipe(pipe,null);
            while(api.GetNamedPipeClientProcessId(pipe,n)==0||n[0]==0){
                int error=com.sun.jna.Native.getLastError();

                if(System.nanoTime()>end||!p.isAlive())throw new IOException("Encoder unavailable "+error);
                Thread.sleep(5);
            }
            if(api.GetNamedPipeClientProcessId(pipe,n)==0||n[0]!=p.pid()||
                    api.SetNamedPipeHandleState(pipe,new int[]{0},null,null)==0)throw new IOException("Encoder mismatch");
            long step=1000000000L/target;
            var timeline=new Timeline(System.nanoTime(),step);
            // Overlap compositor waits on slow displays. Each DC stays on its
            // creating thread, and writes are serialized in sample order.
            Thread helper=Thread.ofPlatform().daemon().unstarted(()->{
                try(DesktopFrames second=new DesktopFrames(f.display,area.width,area.height,width,height)){
                    produce(p,area,api,pipe,second,timeline);
                }catch(Exception|LinkageError e){p.destroyForcibly();}
            });
            try{
                if(target>45)helper.start();
                produce(p,area,api,pipe,grab,timeline);
            }finally{
                timeline.done=true;
                helper.join();
            }
        }catch(Exception|LinkageError failed){if(!f.closed&&!f.compatibility)System.err.println(failed);p.destroyForcibly();}
        finally{api.CloseHandle(pipe);}
    }
    static final class Timeline {
        volatile boolean done;
        final long step;
        long next,last=Long.MIN_VALUE;
        Timeline(long start,long step){this.next=start;this.step=step;}
        synchronized long reserve(){
            long now=System.nanoTime();
            if(next<now-step)next=now;
            long time=next;next+=step;return time;
        }
    }
    void produce(Process p,Rectangle area,Pipes api,com.sun.jna.Pointer pipe,DesktopFrames grab,Timeline clock)throws Exception{
        int[] written={0};
        int size=width*height*4,count=0;
        long read=0;
        while(!clock.done&&!f.closed&&!f.compatibility&&p.isAlive()){
            if(f.paused){Thread.sleep(50);continue;}
            long due=clock.reserve(),left;
            while((left=due-System.nanoTime())>0)java.util.concurrent.locks.LockSupport.parkNanos(left);
            if(clock.done||f.closed||f.compatibility)return;
            long start=System.nanoTime();
            var bits=grab.raw(area);
            read+=System.nanoTime()-start;
            if(++count==120)System.out.println("VDD capture ms "+read/120e6);
            synchronized(api){
                if(start<=clock.last||f.paused||f.closed||f.compatibility)continue;
                clock.last=start;
                if(api.WriteFile(pipe,bits,size,written,null)==0||written[0]!=size)throw new IOException("Frame write");
            }
        }
    }
    void capturePipe(boolean gpu,boolean raw,int sw,int sh)throws Exception{
        dxgi=gpu;
        Rectangle area=f.display==null?new Rectangle(0,0,sw,sh):f.display.area;
        String scale=(width==sw&&height==sh?"":"scale="+width+":"+height+":flags=fast_bilinear,")+"format=yuv420p";
        ArrayList<String> cmd=new ArrayList<>();
        String path="\\\\.\\pipe\\flowly-"+UUID.randomUUID();
        if(raw)Collections.addAll(cmd,"-filter_threads","2","-f","rawvideo","-pixel_format","bgra","-video_size",width+"x"+height,
            "-framerate",""+target,"-i","file:"+path,"-vf","format=yuv420p");
        else if(gpu)Collections.addAll(cmd,"-filter_complex_threads","2","-filter_complex",
            "ddagrab=output_idx=0:framerate="+target+":draw_mouse=1,hwdownload,format=bgra,"+scale);
        else Collections.addAll(cmd,"-filter_threads","2","-thread_queue_size","2","-probesize","32","-analyzeduration","0","-f","gdigrab","-framerate",""+target,"-draw_mouse","1",
            "-offset_x",Integer.toString(area.x),"-offset_y",Integer.toString(area.y),"-video_size",sw+"x"+sh,"-i","desktop","-vf",scale);
        Collections.addAll(cmd,"-an","-fps_mode","passthrough","-c:v","libx264","-profile:v","baseline",
            "-threads","4","-preset","ultrafast","-tune","zerolatency","-crf",target>=45?"25":"23","-maxrate",width>1500?"11M":"7M","-bufsize","2M",
            "-x264-params","aud=1:repeat-headers=1:keyint="+Math.max(10,target/2)+":scenecut=0:bframes=0",
            "-flush_packets","1","-f","h264","pipe:1");
        Pipes api=raw?com.sun.jna.Native.load("kernel32",Pipes.class):null;
        var pipe=raw?api.CreateNamedPipeW(new com.sun.jna.WString(path),0x80002,9,1,width*height*4,0,0,null):null;
        if(raw&&com.sun.jna.Pointer.nativeValue(pipe)==-1)throw new IOException("CreateNamedPipe");
        Process p;
        try{p=run(cmd.toArray(String[]::new));}
        catch(IOException e){if(raw)api.CloseHandle(pipe);throw e;}
        if(raw)work(()->feedDisplay(p,area,api,pipe));
        if(f.compatibility){p.destroyForcibly();return;}
        if(gpu)work(()->{
            try{Thread.sleep(4000);}catch(InterruptedException ignored){}
            if(!shown&&f.process==p)p.destroyForcibly();
        });
        try(InputStream stream=p.getInputStream()){
            byte[] buf=new byte[Link.MAX_FRAME],chunk=new byte[65536];int n=0,zeros=0;boolean header=false;
            int len;
            while(!f.closed&&!f.compatibility&&(len=stream.read(chunk))!=-1){
                for(int j=0;j<len;j++){
                    int v=chunk[j]&255;
                    if(header&&(v&31)==9&&n>6){
                        int cut=n-3;if(cut>0&&buf[cut-1]==0)cut--;
                        if(cut>0){accessUnit(buf,cut);System.arraycopy(buf,cut,buf,0,n-cut);n-=cut;}
                    }
                    header=v==1&&zeros>=2;zeros=v==0?zeros+1:0;
                    f.check(n<buf.length);buf[n++]=(byte)v;
                }
            }
        }finally{p.destroyForcibly();}
    }
    volatile boolean needKey=true;
    void validateDisplay()throws IOException{
        // Never allow a changed desktop layout to silently substitute a physical screen.
        if(f.display!=null&&!f.display.canStream()){
            try{f.link.signal(Link.MONITOR_ERROR);}finally{f.stop("Изменились параметры второго монитора. Подключитесь ещё раз.");}
            throw new IOException("Display changed");
        }
    }
    void accessUnit(byte[] a,int n)throws Exception{
        validateDisplay();
        if(f.compatibility)return;
        int pos=-1,kind=-1;byte[] sps=null,pps=null;boolean key=false;
        for(int i=0;i<=n;i++){
            if(i==n||i+3<n&&a[i]==0&&a[i+1]==0&&a[i+2]==1){
                int end=i;if(i<n&&i>0&&a[i-1]==0)end--;
                if(kind==7)sps=Arrays.copyOfRange(a,pos,end);
                if(kind==8)pps=Arrays.copyOfRange(a,pos,end);
                if(i==n)break;
                pos=end;kind=a[i+3]&31;if(kind==5)key=true;i+=2;
            }
        }
        if(!shown){
            if(sps==null||pps==null)return;
            f.link.config(width,height,sps,pps);shown=true;sample=System.nanoTime();f.publishControl();
        }
        if(f.paused){needKey=true;return;}
        if(needKey&&!key)return;
        needKey=false;
        f.link.frame(a,n,System.nanoTime()/1000,key?1:0);
        frames++;long now=System.nanoTime();
        if(now-sample>=1000000000L){
            long fps=Math.round(frames*1e9/(now-sample));sample=now;frames=0;
            f.status((dxgi?"DXGI":"GDI")+"   ·   "+width+" × "+height+"   ·   "+fps+" / "+target+" кадр/с   ·   "+(f.controlApproved?"Управление включено":"Только показ"));
        }
    }
}
