package ru.merwleem.flowly;

import android.media.*;
import android.media.projection.MediaProjection;
import android.os.*;
import android.util.Log;
import android.widget.Toast;
import java.io.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** PCM stereo at 48 kHz on the authenticated media link. Capture never falls
 * back to a microphone. Playout is independent of the video decoder. */
final class Sound {
    static final int RATE=48000,FORMAT=AudioFormat.ENCODING_PCM_16BIT;
    static final int BLOCK=3840; // 20 ms, stereo, 16-bit
    private final Session session;
    private final ArrayBlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(6);
    private volatile AudioTrack track;
    private volatile boolean running,failed;
    Sound(Session s){session=s;}
    private static void notice(Session s,String text){
        s.post(()->Toast.makeText(s.app,text,Toast.LENGTH_LONG).show());
    }
    private boolean mutedByUs,capturing;
    void localPolicy(){
        if(!session.receiverOnly){restoreLocal();return;}
        if(!capturing||!session.host||!session.sendAudio||session.closed||mutedByUs)return;
        AudioManager a=session.app.getSystemService(AudioManager.class);
        try{
            if(a.isStreamMute(AudioManager.STREAM_MUSIC)||a.getStreamVolume(AudioManager.STREAM_MUSIC)==0)return;
            if(!a.isVolumeFixed()){
                a.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_MUTE,0);
                mutedByUs=true;
                Session.main.postDelayed(()->{
                    if(!mutedByUs||session.closed)return;
                    try{
                        if(!a.isStreamMute(AudioManager.STREAM_MUSIC)&&a.getStreamVolume(AudioManager.STREAM_MUSIC)>0){
                            mutedByUs=false;
                            notice(session,"Громкость на отправителе включена. При необходимости убавьте её вручную.");
                        }
                    }catch(RuntimeException ignored){}
                },450);
                return;
            }
        }catch(RuntimeException ignored){}
        notice(session,"Android не разрешил отключить местный звук. Проверьте громкость медиа.");
    }
    void restoreLocal(){
        if(!mutedByUs)return;
        mutedByUs=false;
        try{
            AudioManager a=session.app.getSystemService(AudioManager.class);
            if(a.isStreamMute(AudioManager.STREAM_MUSIC))
                a.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_UNMUTE,0);
        }catch(RuntimeException e){
            Toast.makeText(session.app,"Включите громкость медиа на этом устройстве вручную.",Toast.LENGTH_LONG).show();
        }
    }
    void mute(boolean silent){
        session.muted=silent;
        if(silent)queue.clear();
        AudioTrack t=track;
        if(t!=null)try{t.setVolume(silent?0f:1f);}catch(RuntimeException ignored){}
    }
    void close(){
        running=false;queue.clear();
        AudioTrack t=track;
        if(t!=null)try{t.pause();t.flush();}catch(RuntimeException ignored){}
    }
    void packet(DataInputStream d)throws IOException{
        int size=d.readUnsignedShort();
        if(size>BLOCK||size%4!=0)throw new IOException("Invalid PCM packet");
        if(size==0){
            session.remoteAudio=false;
            close();session.post(session::soundChanged);return;
        }
        byte[] part=new byte[size];d.readFully(part);
        if(!session.remoteAudio){
            session.remoteAudio=true;
            session.post(session::soundChanged);
        }
        if(failed||session.muted||session.closed)return;
        if(!running){
            running=true;
            Lan.work("speaker",this::play);
        }
        if(!queue.offer(part)){queue.poll();queue.offer(part);}
    }
    private void play(){
        AudioTrack output=null;
        try{
            int mask=AudioFormat.CHANNEL_OUT_STEREO;
            int min=AudioTrack.getMinBufferSize(RATE,mask,FORMAT);
            AudioFormat f=new AudioFormat.Builder().setChannelMask(mask).setSampleRate(RATE).setEncoding(FORMAT).build();
            AudioAttributes a=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build();
            output=new AudioTrack.Builder().setAudioAttributes(a).setAudioFormat(f)
                    .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(min,BLOCK*3)).build();
            if(output.getState()!=AudioTrack.STATE_INITIALIZED)throw new IllegalStateException();
            track=output;
            output.setVolume(session.muted?0f:1f);output.play();
            while(running&&!session.closed){
                byte[] part=queue.poll(150,TimeUnit.MILLISECONDS);
                if(part==null||session.muted)continue;
                int at=0;
                while(at<part.length&&running&&!session.closed){
                    int n=output.write(part,at,part.length-at,AudioTrack.WRITE_BLOCKING);
                    if(n<=0)throw new IllegalStateException();
                    at+=n;
                }
            }
        }catch(Exception e){
            if(running&&!session.closed){
                failed=true;
                Log.w("Pereliv","Sound output unavailable",e);
                notice(session,"Не удалось воспроизвести звук. Видео продолжится.");
            }
        }finally{
            track=null;
            if(output!=null)try{output.release();}catch(RuntimeException ignored){}
        }
    }

    // Isolate references to Android 10 playback capture types on older Android versions.
    static final class Capture {
        static void run(Session s,MediaProjection projection){
            AudioRecord recorder=null;
            try{
                if(s.closed||!s.sendAudio||Build.VERSION.SDK_INT<29||projection==null)return;
                AudioPlaybackCaptureConfiguration config=new AudioPlaybackCaptureConfiguration.Builder(projection)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build();
                int mask=AudioFormat.CHANNEL_IN_STEREO;
                AudioFormat format=new AudioFormat.Builder().setSampleRate(RATE).setChannelMask(mask).setEncoding(FORMAT).build();
                recorder=new AudioRecord.Builder().setAudioPlaybackCaptureConfig(config)
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(Math.max(BLOCK*6,AudioRecord.getMinBufferSize(RATE,mask,FORMAT)*2)).build();
                if(recorder.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("Recorder init");
                if(!s.sendAudio||s.closed)return;
                recorder.startRecording();
                if(recorder.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Recorder start");
                s.post(()->{s.sound.capturing=true;s.sound.localPolicy();});
                byte[] buf=new byte[BLOCK];
                boolean quiet=false;
                while(s.sendAudio&&!s.closed){
                    int size=recorder.read(buf,0,buf.length,AudioRecord.READ_BLOCKING);
                    if(size<0)throw new IllegalStateException("Playback capture failed");
                    if(size==0){SystemClock.sleep(10);continue;}
                    boolean zero=true;
                    for(int i=0;i<size;i++)if(buf[i]!=0){zero=false;break;}
                    if(!zero||!quiet){
                        synchronized(s.link){
                            if(s.sendAudio&&!s.closed)s.link.audio(buf,size);
                        }
                    }
                    quiet=zero;
                }
            }catch(IOException e){
                if(!s.closed)s.fail(Session.DISCONNECTED);
            }catch(RuntimeException e){
                if(!s.closed&&s.sendAudio){
                    Log.w("Pereliv","Playback capture unavailable",e);
                    notice(s,"Android не разрешил захват звука. Показ продолжится без звука.");
                    s.post(s::stopSound);
                }
            }finally{
                s.post(()->{s.sound.capturing=false;s.sound.restoreLocal();});
                if(recorder!=null){
                    try{recorder.stop();}catch(Exception ignored){}
                    try{recorder.release();}catch(Exception ignored){}
                }
            }
        }
    }
}
