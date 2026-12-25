package ru.merwleem.flowly;

import android.media.*;
import android.view.Surface;
import android.util.Log;
import java.nio.ByteBuffer;

/** The stream outlives each individual Surface. All codec lifecycle calls run on the reader. */
final class Player {
    final Session session;
    private volatile MediaCodec codec;
    private Thread renderer;
    private MediaFormat format;
    private volatile int generation;
    private volatile boolean restart;
    private int errors;
    private volatile boolean rendered;
    private int stalls;
    private long stalledSince;
    private boolean needKey;
    // A busy codec may return INFO_TRY_AGAIN_LATER while its output thread
    // is still being scheduled. Never drop a reference frame and feed its deltas.
    private int acquire(MediaCodec current,int epoch,Surface display){
        long deadline=android.os.SystemClock.elapsedRealtime()+(rendered?320:1200);
        do{
            if(session.closed||restart||session.surfaceEpoch!=epoch||!display.isValid()||session.switching())return -1;
            int idx=current.dequeueInputBuffer(20000);
            if(idx>=0)return idx;
        }while(android.os.SystemClock.elapsedRealtime()<deadline);
        return -1;
    }
    Player(Session s){session=s;}
    void prepare(int w,int h,byte[] sps,byte[] pps){
        release();
        format=MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC,w,h);
        format.setByteBuffer("csd-0",ByteBuffer.wrap(sps));
        if(pps.length>0)format.setByteBuffer("csd-1",ByteBuffer.wrap(pps));
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,Math.max(1024*1024,w*h));
        errors=0;stalls=0;needKey=false;stalledSince=0;
    }
    private void start(Surface display,int epoch)throws Exception{
        generation=epoch;restart=false;rendered=false;
        MediaCodec decoder=MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        codec=decoder;
        if(android.os.Build.VERSION.SDK_INT>=30&&session.desktop()){
            try{
                if(decoder.getCodecInfo().getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_LowLatency))
                    format.setInteger(MediaFormat.KEY_LOW_LATENCY,1);
            }catch(RuntimeException ignored){}
        }
        decoder.configure(format,display,null,0);
        if(session.desktop()){
            decoder.setOnFrameRenderedListener((source,pts,nanos)->{
                if(codec==source&&!session.closed&&session.surfaceEpoch==epoch&&display.isValid()&&!session.switching()){
                    rendered=true;session.painted();
                }
            },Session.main);
        }
        decoder.start();
        renderer=new Thread(()->{
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            try{
                while(codec==decoder&&!session.closed&&session.surfaceEpoch==epoch){
                    int idx=decoder.dequeueOutputBuffer(info,5000);
                    if(idx>=0){
                        boolean render=session.surfaceEpoch==epoch&&display.isValid();
                        decoder.releaseOutputBuffer(idx,render);
                        if(render&&!session.desktop())session.videoStarted();
                    }
                }
            }catch(Exception e){if(codec==decoder&&session.surfaceEpoch==epoch)restart=true;}
        },"Pereliv-display");
        renderer.start();
    }
    void idle(){
        if(codec!=null&&(restart||generation!=session.surfaceEpoch||session.surface==null))release();
    }
    void put(byte[] data,int size,long pts,int flags){
        idle();
        if(session.switching())return;
        if(needKey){
            if((flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)==0)return;
            needKey=false;
        }
        if(session.desktop()&&session.surface==null&&(flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)!=0)session.waitForSurface();
        int epoch=session.surfaceEpoch;
        Surface display=session.surface;
        if(format==null||display==null||!display.isValid()||session.closed)return;
        try{
            if(codec==null){
                if((flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)==0)return;
                start(display,epoch);
            }
            int idx=session.desktop()?acquire(codec,epoch,display):codec.dequeueInputBuffer(150000);
            if(idx<0&&session.desktop()){
                if(session.closed||session.switching()||epoch!=session.surfaceEpoch||!display.isValid())return;
                long now=android.os.SystemClock.elapsedRealtime();
                if(now-stalledSince>4000)stalls=0;
                stalledSince=now;
                if(++stalls==1){
                    // Drain already queued output. Resume only from a new IDR.
                    needKey=true;session.signalDisplay();return;
                }
                if(stalls==2){
                    release();needKey=true;session.signalDisplay();return;
                }
                if(session.adaptive()){session.fallback();release();return;}
            }
            if(idx<0)throw new IllegalStateException("Decoder timeout");
            ByteBuffer input=codec.getInputBuffer(idx);
            if(input==null||input.capacity()<size)throw new IllegalStateException("Frame too large");
            input.clear();input.put(data,0,size);
            codec.queueInputBuffer(idx,0,size,pts,flags&MediaCodec.BUFFER_FLAG_KEY_FRAME);
            errors=0;
        }catch(Exception e){
            release();
            if(epoch!=session.surfaceEpoch||!display.isValid()||session.closed)return;
            Log.w("Pereliv","Decoder",e);
            if(session.adaptive()){session.fallback();return;}
            if(++errors>=4)session.fail("Не удалось восстановить изображение. Попробуйте качество «Лёгкое».");
            else session.signalDisplay();
        }
    }
    void release(){
        MediaCodec old=codec;codec=null;
        if(renderer!=null){
            try{renderer.join(450);}catch(InterruptedException ignored){}
            renderer=null;
        }
        if(old!=null){
            try{old.stop();}catch(Exception ignored){}
            try{old.release();}catch(Exception ignored){}
        }
    }
}
