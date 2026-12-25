package ru.merwleem.flowly;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

public class MonitorTest extends Instrumentation {
    public void onCreate(Bundle b){super.onCreate(b);start();}
    static View find(View view,String label){
        if(label.contentEquals(String.valueOf(view.getContentDescription())))return view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                View found=find(group.getChildAt(i),label);if(found!=null)return found;
            }
        }
        return null;
    }
    void test(Activity app,boolean extend)throws Exception{
        InetAddress local=InetAddress.getByName("127.0.0.1");
        try(ServerSocket server=new ServerSocket()){
            server.setReuseAddress(true);server.bind(new InetSocketAddress(local,Lan.PORT));
            server.setSoTimeout(20000);
            Session s=new Session(app,false,"123456","127.0.0.1",1);
            runOnMainSync(s::start);
            try(Socket peer=server.accept();Link pc=new Link(peer,Lan.identity(),"123456")){
                pc.tls.setSoTimeout(20000);
                pc.names("\u200bWindows");
                pc.screenKey(true,"11111111111111111111111111111111",Collections.emptyMap(),"");
                pc.signal(Link.WAIT);
                for(int i=0;i<100&&s.phase!=Session.Phase.DESKTOP;i++)SystemClock.sleep(100);
                AtomicReference<String> result=new AtomicReference<>("Missing mode chooser");
                runOnMainSync(()->{
                    View root=app.getWindow().getDecorView();
                    View mirror=find(root,"Повтор экрана"),second=find(root,"Второй монитор");
                    if(mirror!=null&&second!=null&&(extend?second:mirror).performClick())result.set("");
                });
                if(!result.get().isEmpty())throw new AssertionError(result.get());
                if(pc.in.readUnsignedByte()!=(extend?Link.EXTEND:Link.MIRROR))throw new AssertionError("Wrong mode");
                int w=pc.in.readInt(),h=pc.in.readInt();
                if(w<h||h<32||pc.in.readBoolean())throw new AssertionError("Wrong display profile");
                pc.desktopStart(640,360);
                // One 640x360 baseline Annex B cyan key frame (x264, AUD and repeated headers).
                // Force the first IDR to race surface creation, then interrupt the stream.
                byte[] key=android.util.Base64.decode("AAAAAQkQAAAAAWdCwBbaAoC/5cBEAAADAAQAAAMAejxYuoAAAAABaM4PyAAAAWWIhDoRigACFZHAAEDyOAAIecnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJyddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddeAAAAFlAZIiEOhGKAAIVkcAAQPI4AAh5ycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJ1111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111114AAAAFlALSIhDoRigACFZHAAEDyOAAIecnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJyddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddeAAAAFlAEYiIQ6EYoAAhWRwABA8jgACHnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXgAAAFlAFoiIQ6EYoAAhWRwABA8jgACHnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnJycnXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXg=",0);
                pc.config(640,360,android.util.Base64.decode("AAAAAWdCwBbaAoC/5cBEAAADAAQAAAMAejxYuoA=",0),android.util.Base64.decode("AAAAAWjOD8g=",0));
                for(int n=0;n<12;n++){
                    pc.frame(key,key.length,1000000+66667L*n,1);
                    SystemClock.sleep(66);
                }
                boolean visible=false,painted=false,fallback=false,avc=false;
                Bitmap tile=Bitmap.createBitmap(640,360,Bitmap.Config.ARGB_8888);
                tile.eraseColor(extend?Color.MAGENTA:Color.GREEN);
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                tile.compress(Bitmap.CompressFormat.JPEG,90,data);
                for(int i=0;i<22&&!painted;i++){
                    int event=pc.in.readUnsignedByte();
                    if(event==Link.PING)pc.signal(Link.PING);
                    else if(event==Link.SHOW)visible=true;
                    else if(event==Link.COMPAT){fallback=true;pc.still(data.toByteArray());}
                    else if(event==Link.PAINTED){
                        if(fallback)painted=true;
                        else if(!avc){
                            SystemClock.sleep(500);
                            Bitmap shot=getUiAutomation().takeScreenshot();
                            Color tint=Color.valueOf(shot.getPixel(shot.getWidth()/2,shot.getHeight()/2));
                            if(tint.red()>.2f||tint.green()<.8f||tint.blue()<.8f)throw new AssertionError("AVC screenshot "+tint);
                            avc=true;
                        }
                    }
                    else if(event!=Link.HIDE)throw new AssertionError("Unexpected packet "+event);
                }
                if(!avc||!visible||!fallback||!painted||!s.compatibility||s.extended!=extend)throw new AssertionError("No first frame, extend="+extend+" visible="+visible+" avc="+avc+" fallback="+fallback+" painted="+painted+" jpeg="+s.compatibility);
                SystemClock.sleep(850);
                Bitmap screen=getUiAutomation().takeScreenshot();
                Color c=Color.valueOf(screen.getPixel(screen.getWidth()/2,screen.getHeight()/2));
                if(extend?(c.red()<.8f||c.blue()<.8f||c.green()>.2f):(c.green()<.8f||c.red()>.2f))throw new AssertionError("extend="+extend+" wrong screenshot "+c);
                runOnMainSync(()->{s.end(Session.ENDED);Session.active=null;});
            }
        }
    }
    public void onStart(){
        Bundle out=new Bundle();
        try{
            Context ctx=getTargetContext();
            History.prefs(ctx).edit().putBoolean("updates",false).putBoolean("motion",false).putInt("tourVersion",28).commit();
            Activity app=startActivitySync(new Intent(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            test(app,true);test(app,false);
            out.putString("result","EXTEND_MIRROR_PIXELS_OK AVC_AND_JPEG");finish(Activity.RESULT_OK,out);
        }catch(Throwable failure){
            out.putString("failure",android.util.Log.getStackTraceString(failure));finish(Activity.RESULT_CANCELED,out);
        }
    }
}
