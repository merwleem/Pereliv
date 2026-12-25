package ru.pereliv.flow;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import java.awt.Rectangle;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;

/** A single Windows extended desktop output. Coordinates here are physical pixels, like gdigrab. */
final class DisplayTarget implements AutoCloseable {
    interface Displays extends StdCallLibrary {
        int EnumDisplayDevicesW(WString adapter,int index,Pointer device,int flags);
        int EnumDisplaySettingsW(WString name,int mode,Pointer settings);
        int ChangeDisplaySettingsExW(WString name,Pointer settings,Pointer hwnd,int flags,Pointer param);
        int SetPhysicalCursorPos(int x,int y);
    }
    private static final Displays win=Native.load("user32",Displays.class);
    private static final int ATTACHED=1,PRIMARY=4,MIRROR_DRIVER=8;
    private static final int POSITION=0x20,WIDTH=0x80000,HEIGHT=0x100000,UPDATE_REGISTRY=1;
    private static final int CURRENT=-1,REGISTRY=-2;
    private static final String SETUP="В настройках flowly откройте «Второй монитор» и установите Virtual Display Driver.";
    private static final String ENABLE="В параметрах дисплея Windows выберите «Расширить» для одного виртуального экрана.";
    // Offsets are for the Unicode DISPLAY_DEVICEW and DEVMODEW structures on Windows.
    private static final class Buffers {
        final Memory dd=new Memory(840),dm=new Memory(220);
        boolean device(WString adapter,int i){
            dd.clear();dd.setInt(0,840);
            return win.EnumDisplayDevicesW(adapter,i,dd,0)!=0;
        }
        void reset(){dm.clear();dm.setShort(68,(short)220);}
        Rectangle mode(WString name,int number){
            reset();
            if(win.EnumDisplaySettingsW(name,number,dm)==0)return null;
            return new Rectangle(dm.getInt(76),dm.getInt(80),dm.getInt(172),dm.getInt(176));
        }
        boolean configure(WString name,Rectangle r){
            reset();
            dm.setInt(72,POSITION|WIDTH|HEIGHT);
            dm.setInt(76,r.x);dm.setInt(80,r.y);dm.setInt(172,r.width);dm.setInt(176,r.height);
            return win.ChangeDisplaySettingsExW(name,dm,null,UPDATE_REGISTRY,null)==0;
        }
        boolean virtual(){
            String id=dd.getWideString(328).toUpperCase(Locale.ROOT);
            String desc=dd.getWideString(68).toLowerCase(Locale.ROOT);
            return id.contains("MTTVDD")||id.startsWith("MONITOR\\MTT1337\\")
                    ||desc.equals("vdd by mtt")||desc.startsWith("virtual display driver")
                    ||desc.equals("mtt virtual display");
        }
        Output output(int index){
            if(!device(null,index))return null;
            WString name=new WString(dd.getWideString(4));
            String key=dd.getWideString(584);
            int flags=dd.getInt(324);
            boolean vdd=virtual();
            int active=0,monitors=0;
            for(int j=0;device(name,j);j++){
                monitors++;
                vdd|=virtual();
                if((dd.getInt(324)&ATTACHED)!=0)active++;
            }
            boolean attached=(flags&ATTACHED)!=0;
            return new Output(index,name,key,attached,attached?mode(name,CURRENT):null,
                    vdd&&(flags&(PRIMARY|MIRROR_DRIVER))==0&&monitors<=1&&active<=1);
        }
    }
    private record Output(int index,WString name,String key,boolean attached,Rectangle bounds,boolean eligible){
        boolean matches(Output other){
            return other!=null&&other.eligible&&name.equals(other.name)&&key.equals(other.key);
        }
    }
    private static final ThreadLocal<Buffers> buffers=ThreadLocal.withInitial(Buffers::new);
    private static DisplayTarget current;
    final Rectangle area;
    private final Output output;
    private final boolean attachedHere;
    private volatile boolean closed;
    private final Thread shutdown=new Thread(this::close,"flowly-screen-cleanup");

    private DisplayTarget(Output output,Rectangle area,boolean attachedHere){
        this.output=output;this.area=area;this.attachedHere=attachedHere;
    }
    static java.util.Map<String,String> list(){
        var choices=new java.util.LinkedHashMap<String,String>();
        Buffers b=buffers.get();
        for(int i=0;;i++){
            Output out=b.output(i);if(out==null)break;
            if(out.eligible)choices.put(out.name.toString(),out.bounds==null?"отключён":out.bounds.width+" × "+out.bounds.height);
        }
        return choices;
    }
    WString name(){return output.name;}
    static synchronized DisplayTarget open(int width,int height)throws IOException {
        if(current!=null)throw new IOException("Предыдущий сеанс ещё завершается. Повторите подключение.");
        Buffers b=buffers.get();
        ArrayList<Output> choices=new ArrayList<>();
        ArrayList<Rectangle> desktop=new ArrayList<>();
        Rectangle edge=null;
        for(int i=0;;i++){
            Output out=b.output(i);if(out==null)break;
            if(out.eligible)choices.add(out);
            if(!out.attached)continue;
            Rectangle r=out.bounds;
            if(r==null||r.isEmpty())throw new IOException(ENABLE);
            desktop.add(r);
            if(edge==null||r.getMaxX()>edge.getMaxX())edge=r;
        }
        if(choices.isEmpty())throw new IOException(SETUP);
        String selected=App.pref.get("vddOutput","");
        if(!selected.isEmpty())choices.removeIf(o->!o.name.toString().equals(selected));
        else if(choices.size()>1)choices.removeIf(o->!o.attached);
        if(choices.size()!=1)throw new IOException("Выберите виртуальный экран в менеджере мониторов flowly.");
        if(edge==null||choices.size()!=1)throw new IOException(ENABLE);
        Output choice=choices.get(0);
        Rectangle target=choice.bounds;
        if(!choice.attached){
            Rectangle r=b.mode(choice.name,REGISTRY);
            if(width>0&&height>0){
                double best=Double.POSITIVE_INFINITY;
                for(int i=0;i<512;i++){
                    Rectangle candidate=b.mode(choice.name,i);if(candidate==null)break;
                    if(candidate.width<800||candidate.width>1920||candidate.height<480||candidate.height>1200)continue;
                    double score=Math.abs(Math.log((double)candidate.width*height/(candidate.height*(double)width)))*6+
                            Math.abs(Math.log(candidate.width/(double)Math.min(width,1920)));
                    if(score<best){best=score;r=candidate;}
                }
            }
            if(r==null||r.isEmpty())r=b.mode(choice.name,0);
            if(r==null||r.isEmpty())throw new IOException(ENABLE);
            target=new Rectangle(edge.x+edge.width,edge.y,r.width,r.height);
        }
        for(Rectangle r:desktop)if(r!=choice.bounds&&r.intersects(target))throw new IOException(ENABLE);
        DisplayTarget result=new DisplayTarget(choice,target,!choice.attached);
        Runtime.getRuntime().addShutdownHook(result.shutdown);
        current=result;
        boolean ready=false;
        try{
            if(result.attachedHere){
                Output before=b.output(choice.index);
                if(!choice.matches(before)||before.attached||!b.configure(choice.name,target))throw new IOException(ENABLE);
                result.changed=true;
                for(int attempt=0;attempt<24&&!result.valid();attempt++){
                    try{Thread.sleep(100);}catch(InterruptedException ex){
                        Thread.currentThread().interrupt();throw new IOException(ENABLE,ex);
                    }
                }
            }
            if(!result.valid())throw new IOException(ENABLE);
            ready=true;
            return result;
        }finally{if(!ready)result.close();}
    }
    private boolean changed;
    boolean valid(){
        if(closed)return false;
        Output now=buffers.get().output(output.index);
        return output.matches(now)&&now.attached&&area.equals(now.bounds);
    }
    void move(int x,int y){
        if(!area.contains(x,y)||win.SetPhysicalCursorPos(x,y)==0)
            throw new IllegalStateException("Cannot position pointer on virtual output");
    }
    @Override public void close(){
        synchronized(DisplayTarget.class){
            if(closed)return;
            try{
                // Leave existing screens and any manual changes made during the session alone.
                if(changed&&valid())buffers.get().configure(output.name,new Rectangle());
            }finally{
                closed=true;
                if(current==this)current=null;
                try{Runtime.getRuntime().removeShutdownHook(shutdown);}catch(IllegalStateException ignored){}
            }
        }
    }
}
