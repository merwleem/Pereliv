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
    OutputStream feed;
    boolean shown;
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
        Process p=run("-probesize","32","-analyzeduration","0","-flags","low_delay","-threads","2","-f","h264","-i","pipe:0","-an","-vf","scale="+w+":"+h+":flags=fast_bilinear","-pix_fmt","bgr24","-fps_mode","passthrough","-f","rawvideo","pipe:1");
        decoder=p;feed=new BufferedOutputStream(p.getOutputStream(),65536);
        work(()->{
            try(InputStream video=p.getInputStream()){
                BufferedImage[] frames=new BufferedImage[3];
                for(int i=0;i<3;i++)frames[i]=new BufferedImage(w,h,BufferedImage.TYPE_3BYTE_BGR);
                int i=0;
                while(!f.closed&&decoder==p){
                    BufferedImage img=frames[i++%3];byte[] b=((DataBufferByte)img.getRaster().getDataBuffer()).getData();
                    if(video.readNBytes(b,0,b.length)!=b.length)break;
                    if(decoder==p&&!f.closed)f.ui.canvas.present(f,img);
                }
            }catch(Exception ignored){}
            if(!f.closed&&decoder==p)f.stop("Не удалось декодировать видео");
        });
        annex(sps);annex(pps);feed.flush();
    }
    void annex(byte[] b)throws IOException{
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
            int size=d.readInt();d.readLong();d.readInt();
            annex(bytes(size,Link.MAX_FRAME));feed.flush();
        }
    }
    void capture()throws Exception{
        Rectangle bounds=new Rectangle();
        for(GraphicsDevice gd:GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices())
            bounds=bounds.union(gd.getDefaultConfiguration().getBounds());
        double ratio=Math.min(1,1440.0/Math.max(bounds.width,bounds.height));
        width=Math.max(32,(int)(bounds.width*ratio)/2*2);height=Math.max(32,(int)(bounds.height*ratio)/2*2);
        Process p=run("-f","gdigrab","-framerate","30","-draw_mouse","1","-i","desktop","-an",
            "-vf","scale="+width+":"+height+":flags=fast_bilinear","-pix_fmt","yuv420p","-c:v","libx264","-profile:v","baseline",
            "-preset","ultrafast","-tune","zerolatency","-crf","23","-maxrate","7M","-bufsize","3M",
            "-x264-params","aud=1:repeat-headers=1:keyint=30:scenecut=0:bframes=0","-f","h264","pipe:1");
        if(f.sound)work(()->Loopback.capture(f));
        try(InputStream stream=new BufferedInputStream(p.getInputStream(),131072)){
            byte[] buf=new byte[Link.MAX_FRAME];int n=0,zeros=0;boolean header=false;
            while(!f.closed){
                int v=stream.read();if(v<0)break;
                if(header&&(v&31)==9&&n>6){
                    int cut=n-3;if(cut>0&&buf[cut-1]==0)cut--;
                    if(cut>0){accessUnit(buf,cut);System.arraycopy(buf,cut,buf,0,n-cut);n-=cut;}
                }
                header=v==1&&zeros>=2;zeros=v==0?zeros+1:0;
                f.check(n<buf.length);buf[n++]=(byte)v;
            }
        }
        if(!f.closed)f.stop("Не удалось захватить рабочий стол Windows");
    }
    boolean needKey=true;
    void accessUnit(byte[] a,int n)throws Exception{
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
            f.link.config(width,height,sps,pps);shown=true;
        }
        if(f.paused){needKey=true;return;}
        if(needKey&&!key)return;
        needKey=false;
        f.link.frame(a,n,System.nanoTime()/1000,key?1:0);
    }
}
