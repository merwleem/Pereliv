package ru.merwleem.flowly;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.concurrent.*;
import java.util.*;
public class PairTest {
    public static void main(String[] args) throws Exception {
        if(FrameRate.RATES[0]!=60||FrameRate.index(-1)!=0||FrameRate.index(3)!=0)throw new AssertionError();
        for(int target:FrameRate.RATES){
            FrameRate counter=new FrameRate();
            for(int i=0;i<=target*5;i++)counter.frame(Math.round(i*1000f/target));
            if(counter.fps(5000)!=target||counter.fps(8000)!=0)throw new AssertionError("FPS");
        }
        System.out.println("60, 30 and 20 fps timing and idle display verified");
        if(new Touch(1,Touch.STROKE,60,new float[]{1.1f,0}).valid()||
                new Touch(1,Touch.STROKE,60,new float[]{0,Float.NaN}).valid()||
                new Touch(0,Touch.HOME,0,new float[0]).valid()||
                new Touch(1,Touch.BACK,200,new float[0]).valid()||
                new Touch(1,Touch.STROKE,5000,new float[]{1,1}).valid())throw new AssertionError("Invalid input accepted");
        float x=Touch.unit(450,90,720);
        if(x!=.5f||Touch.map(x,1080,640,640f/1080)!=540f)throw new AssertionError("Coordinate transform");
        KeyStore ks=KeyStore.getInstance("PKCS12");
        char[] pass="testpass".toCharArray();
        try(InputStream f=new FileInputStream(args[0])){ks.load(f,pass);}
        Link.Identity id=new Link.Identity((PrivateKey)ks.getKey("test",pass),(X509Certificate)ks.getCertificate("test"));
        for(boolean correct:new boolean[]{true,false}){
            try(ServerSocket listen=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
                CompletableFuture<Boolean> phone=CompletableFuture.supplyAsync(()->{
                    try(Socket peer=listen.accept(); Link link=new Link(peer,id,"013094")){
                        if(!"Планшет".equals(link.names("Телефон")))throw new AssertionError();
                        if(!link.controlsSupported)throw new AssertionError();
                        link.signal(Link.WAIT);
                        if(link.in.readUnsignedByte()!=Link.PING)throw new AssertionError();
                        byte[] sample=new byte[200000];
                        new Random(11).nextBytes(sample);
                        link.frame(sample,sample.length,13579,1);
                        link.control(3297L);
                        if(link.in.readUnsignedByte()!=Link.GESTURE)throw new AssertionError();
                        Touch t=Touch.read(link.in);
                        if(t.grant!=3297L||t.duration!=200||t.kind!=Touch.STROKE||t.xy.length!=4||
                            Math.abs(t.xy[0]-.2f)>.0001f||Math.abs(t.xy[3]-.6f)>.0001f)throw new AssertionError();
                        byte[] audio=new byte[3840];
                        new Random(28).nextBytes(audio);
                        link.audio(audio,audio.length);
                        // One second of synthetic traffic at the highest configured bitrate.
                        int bytes=FrameRate.bitrate(2,60)/(8*60);
                        int sound=0;
                        for(int i=0;i<60;i++){
                            link.frame(sample,bytes,1000000L*i/60,i==0?1:0);
                            while(sound*60<(i+1)*50){link.audio(audio,audio.length);sound++;}
                        }
                        link.control(0);link.audio(null,0);
                        link.signal(Link.END);
                        return true;
                    } catch(org.bouncycastle.crypto.CryptoException wrong){return false;}
                    catch(Exception ex){throw new CompletionException(ex);}
                });
                boolean ok=false;
                try(Socket peer=new Socket(listen.getInetAddress(),listen.getLocalPort());
                    Link link=new Link(peer,null,correct?"013094":"913094")){
                    if(!"Телефон".equals(link.names("Планшет")))throw new AssertionError();
                    if(link.in.readUnsignedByte()!=Link.WAIT)throw new AssertionError();
                    link.signal(Link.PING);
                    if(link.in.readUnsignedByte()!=Link.FRAME || link.in.readInt()!=200000 || link.in.readLong()!=13579 || link.in.readInt()!=1)throw new AssertionError();
                    byte[] data=new byte[200000],expected=new byte[200000];
                    link.in.readFully(data);new Random(11).nextBytes(expected);
                    if(!Arrays.equals(data,expected)||link.in.readUnsignedByte()!=Link.CONTROL||link.in.readLong()!=3297L)
                        throw new AssertionError();
                    link.touch(new Touch(3297L,Touch.STROKE,200,new float[]{.2f,.3f,.4f,.6f}));
                    if(link.in.readUnsignedByte()!=Link.AUDIO||link.in.readUnsignedShort()!=3840)throw new AssertionError();
                    byte[] pcm=new byte[3840],reference=new byte[3840];new Random(28).nextBytes(reference);
                    link.in.readFully(pcm);
                    if(!Arrays.equals(pcm,reference))throw new AssertionError();
                    int bytes=FrameRate.bitrate(2,60)/(8*60);
                    byte[] picture=new byte[bytes],gold=Arrays.copyOf(expected,bytes);
                    int sound=0;
                    for(int i=0;i<60;i++){
                        if(link.in.readUnsignedByte()!=Link.FRAME||link.in.readInt()!=bytes||
                                link.in.readLong()!=1000000L*i/60||link.in.readInt()!=(i==0?1:0))throw new AssertionError();
                        link.in.readFully(picture);
                        if(!Arrays.equals(picture,gold))throw new AssertionError();
                        while(sound*60<(i+1)*50){
                            if(link.in.readUnsignedByte()!=Link.AUDIO||link.in.readUnsignedShort()!=pcm.length)
                                throw new AssertionError();
                            link.in.readFully(pcm);
                            if(!Arrays.equals(pcm,reference))throw new AssertionError();
                            sound++;
                        }
                    }
                    if(sound!=50)throw new AssertionError();
                    System.out.println("60 synthetic video packets with timestamps and 50 stereo PCM packets verified");
                    if(link.in.readUnsignedByte()!=Link.CONTROL||link.in.readLong()!=0||
                        link.in.readUnsignedByte()!=Link.AUDIO||link.in.readUnsignedShort()!=0||
                        link.in.readUnsignedByte()!=Link.END)throw new AssertionError();
                    ok=true;
                }catch(org.bouncycastle.crypto.CryptoException wrong){}
                if(phone.get()!=correct||ok!=correct)throw new AssertionError();
                System.out.println(correct?"Verified peers, 200 kB frame, grant, stroke, PCM data, revoke and stop over TLS":"Both peers rejected wrong PIN");
            }
        }
    }
}
