package ru.pereliv.flow;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import java.awt.Rectangle;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;

/** A single Windows extended desktop output. Coordinates here are physical pixels, like gdigrab. */
final class DisplayTarget implements AutoCloseable {
    interface Displays extends StdCallLibrary {
        int EnumDisplayDevicesW(WString adapter,int index,Pointer device,int flags);
        int EnumDisplaySettingsW(WString name,int mode,Pointer settings);
        int ChangeDisplaySettingsExW(WString name,Pointer settings,Pointer hwnd,int flags,Pointer param);
        Pointer SetThreadDpiAwarenessContext(Pointer context);
        int GetDisplayConfigBufferSizes(int flags,Pointer paths,Pointer modes);
        int QueryDisplayConfig(int flags,Pointer paths,Pointer pathData,Pointer modes,Pointer modeData,Pointer topology);
        int DisplayConfigGetDeviceInfo(Pointer request);
        int SetDisplayConfig(int paths,Pointer pathArray,int modes,Pointer modeArray,int flags);
        int SetPhysicalCursorPos(int x,int y);
    }
    private static final Displays win=Native.load("user32",Displays.class);
    private static final int ATTACHED=1,PRIMARY=4,MIRROR_DRIVER=8;
    private static final int POSITION=0x20,WIDTH=0x80000,HEIGHT=0x100000,UPDATE_REGISTRY=1;
    private static final int CURRENT=-1,REGISTRY=-2;
    private static final String SETUP="В настройках flowly откройте «Второй монитор» и установите Virtual Display Driver.";
    private static final String ENABLE="Windows не удалось включить второй экран. Проверьте драйвер виртуального дисплея.";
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
        boolean configure(WString name,Rectangle r){return configure(name,r,0);}
        boolean configure(WString name,Rectangle r,int hz){
            reset();
            dm.setInt(72,POSITION|WIDTH|HEIGHT|(hz>0?0x400000:0));
            if(hz>0)dm.setInt(184,hz);
            dm.setInt(76,r.x);dm.setInt(80,r.y);dm.setInt(172,r.width);dm.setInt(176,r.height);
            return win.ChangeDisplaySettingsExW(name,dm,null,UPDATE_REGISTRY,null)==0;
        }
        // Win+P /internal can hide the entire VDD source from EnumDisplayDevices.
        // Inspect available targets before asking Windows to rebuild its GDI sources.
        boolean hiddenPair(){
            try(Memory np=new Memory(4);Memory nm=new Memory(4);Memory info=new Memory(420)){
                if(win.GetDisplayConfigBufferSizes(1,np,nm)!=0)return false;
                int n=np.getInt(0),m=nm.getInt(0);
                if(n<1||n>65536||m<1||m>65536)return false;
                try(Memory paths=new Memory(72L*n);Memory modes=new Memory(64L*m)){
                    if(win.QueryDisplayConfig(1,np,paths,nm,modes,null)!=0)return false;
                    var targets=new java.util.LinkedHashMap<String,Long>();
                    var active=new java.util.HashSet<String>();
                    for(int i=0;i<np.getInt(0);i++){
                        long off=72L*i;
                        boolean on=(paths.getInt(off+68)&1)!=0;
                        if(!on&&paths.getInt(off+60)==0)continue;
                        String key=paths.getLong(off+20)+":"+paths.getInt(off+28);
                        targets.put(key,off+20);
                        if(on)active.add(key);
                    }
                    System.out.println("DisplayConfig connected="+targets.size()+" active="+active.size());
                    if(targets.size()!=2||active.size()!=1)return false;
                    for(var entry:targets.entrySet()){
                        if(active.contains(entry.getKey()))continue;
                        info.clear();info.setInt(0,2);info.setInt(4,420);
                        info.write(8,paths.getByteArray(entry.getValue(),12),0,12);
                        if(win.DisplayConfigGetDeviceInfo(info)!=0)return false;
                        String path=info.getWideString(164).toUpperCase(Locale.ROOT);
                        String label=info.getWideString(36).toUpperCase(Locale.ROOT);
                        System.out.println("Inactive target: "+label+" product="+Integer.toHexString(info.getShort(30)&65535));
                        return path.contains("#MTT1337#")||label.equals("VDD BY MTT")||label.equals("MTT VIRTUAL DISPLAY");
                    }
                }
            }
            return false;
        }
        boolean wakeHidden(){
            if(!hiddenPair())return false;
            int rc=win.SetDisplayConfig(0,null,0,null,0x80|0x4);
            System.out.println("Hidden VDD Windows Extend rc="+rc);
            if(rc!=0)return false;
            for(int i=0;i<30;i++){
                try{Thread.sleep(100);}catch(InterruptedException ex){Thread.currentThread().interrupt();break;}
                if(!list().isEmpty())break;
            }
            return true;
        }
        // A GPU can expose unused sources. Count monitors, not adapter slots.
        boolean simplePair(Output out){
            boolean primary=false, virtual=false;
            for(int i=0;;i++){
                Output o=output(i);
                if(o==null)break;
                if(out.matches(o)){virtual=true;continue;}
                if(o.attached){
                    if(primary||o.bounds==null||!o.bounds.contains(0,0)||device(o.name,1))return false;
                    primary=true;
                }else if(o.eligible||device(o.name,0))return false;
            }
            return primary&&virtual;
        }
        Output find(Output out){
            for(int i=0;;i++){
                Output o=output(i);
                if(o==null||out.matches(o))return o;
            }
        }
        boolean extendPair(Output out){
            if(!simplePair(out))return false;
            // Apply the Windows Extend topology silently, without opening Win+P.
            for(int attempt=0;attempt<2;attempt++){
                if(attempt>0&&!simplePair(out))return false;
                int rc=win.SetDisplayConfig(0,null,0,null,0x80|0x4);
                System.out.println("Request Windows Extend topology: "+rc);
                Rectangle last=null;
                for(int i=0;i<(rc==0?24:4);i++){
                    try{Thread.sleep(100);}catch(InterruptedException ex){Thread.currentThread().interrupt();return false;}
                    Output o=find(out);
                    if(o!=null&&o.attached&&o.bounds!=null&&!o.bounds.isEmpty()&&!o.bounds.contains(0,0)){
                        if(o.bounds.equals(last))return true;
                        last=o.bounds;
                    }else last=null;
                }
            }
            return false;
        }
        boolean attach(Output out,Rectangle target,int hz,boolean onlyPair){
            // Prefer the Windows equivalent of Win+P > Extend. On multi-monitor
            // setups leave the other outputs alone and enable only this VDD.
            if(onlyPair&&extendPair(out)){
                Output active=find(out);
                if(!out.matches(active)||!active.attached||active.bounds==null)return false;
                if(!configure(out.name,target,hz))target.setBounds(active.bounds);
                return true;
            }
            for(int i=0;i<512;i++){
                Rectangle r=mode(out.name,i);if(r==null)break;
                if(r.width!=target.width||r.height!=target.height||dm.getInt(168)!=32||
                        (hz>0&&dm.getInt(184)!=hz))continue;
                dm.setInt(72,POSITION|WIDTH|HEIGHT|0x400000|0x40000);
                dm.setInt(76,target.x);dm.setInt(80,target.y);
                if(win.ChangeDisplaySettingsExW(out.name,dm,null,UPDATE_REGISTRY,null)==0)return true;
                break;
            }
            return configure(out.name,target,hz)||configure(out.name,target);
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
    private volatile Output output;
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
        boolean woke=list().isEmpty()&&buffers.get().wakeHidden();
        IOException failure=null;
        for(int attempt=0;attempt<3;attempt++){
            if(attempt>0){
                try{Thread.sleep(350L*attempt);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
            }
            try{return connect(width,height,woke);}catch(IOException e){
                if(!ENABLE.equals(e.getMessage())&&!SETUP.equals(e.getMessage()))throw e;
                failure=e;
            }
        }
        throw failure;
    }
    private static DisplayTarget connect(int width,int height,boolean woke)throws IOException {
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
        if(!selected.isEmpty()&&choices.size()>1)choices.removeIf(o->!o.name.toString().equals(selected));
        else if(choices.size()>1)choices.removeIf(o->!o.attached);
        if(choices.size()!=1)throw new IOException("Выберите виртуальный экран в менеджере мониторов flowly.");
        if(edge==null||choices.size()!=1)throw new IOException(ENABLE);
        Output choice=choices.get(0);
        Rectangle target=choice.bounds;
        boolean optimize=width>0&&height>0;
        int hz=0;
        int preferred=App.monitorFPS()>60?240:App.monitorFPS()==60?144:60;
        if(!choice.attached||optimize){
            Rectangle r=b.mode(choice.name,REGISTRY);
            if(width>0&&height>0){
                double best=Double.POSITIVE_INFINITY;
                int cap=new int[]{960,1280,1920}[App.pref.getInt("quality",1)];
                for(int i=0;i<512;i++){
                    Rectangle candidate=b.mode(choice.name,i);if(candidate==null)break;
                    if(candidate.width<800||candidate.width>1920||candidate.height<480||candidate.height>1200)continue;
                    int rate=b.dm.getInt(184);
                    if(rate<60||b.dm.getInt(168)!=32)continue;
                    if(choice.attached){
                        Rectangle proposed=new Rectangle(target.x,target.y,candidate.width,candidate.height);
                        boolean blocked=false;
                        for(Rectangle other:desktop)if(other!=choice.bounds&&other.intersects(proposed)){blocked=true;break;}
                        if(blocked)continue;
                    }
                    double aspect=Math.abs(Math.log((double)candidate.width*height/(candidate.height*(double)width)));
                    double score=(aspect<.01?0:2)+aspect*5+
                            Math.abs(Math.log(candidate.width/(double)Math.min(width,cap)))+(rate==preferred?0:rate>=144?.008:rate==120?.01:rate==60?.05:.1);
                    if(score<best){best=score;r=candidate;hz=rate;}
                }
            }
            if(r==null||r.isEmpty())r=b.mode(choice.name,0);
            if(r==null||r.isEmpty()){
                if(choice.attached)throw new IOException(ENABLE);
                // Some disconnected adapters expose modes only after extension.
                r=new Rectangle(0,0,1280,720);
            }
            if(!choice.attached)target=new Rectangle(edge.x+edge.width,edge.y,r.width,r.height);
            else if(hz>0)target=new Rectangle(choice.bounds.x,choice.bounds.y,r.width,r.height);
        }
        for(Rectangle r:desktop)if(r!=choice.bounds&&r.intersects(target))throw new IOException(ENABLE);
        DisplayTarget result=new DisplayTarget(choice,target,!choice.attached);
        result.woken=woke;Runtime.getRuntime().addShutdownHook(result.shutdown);
        current=result;
        boolean ready=false;
        try{
            if(!result.attachedHere&&(!target.equals(choice.bounds)||hz>=120)){
                Output before=b.output(choice.index);
                if(!choice.matches(before)||!choice.bounds.equals(before.bounds))throw new IOException(ENABLE);
                if(!b.configure(choice.name,target,hz))target.setBounds(choice.bounds);
                else result.changed=true;
            }
            if(result.attachedHere){
                Output before=b.output(choice.index);
                if(!choice.matches(before)||before.attached)throw new IOException(ENABLE);
                result.changed=true;
                if(!b.attach(choice,target,hz,desktop.size()==1&&choices.size()==1))throw new IOException(ENABLE);
            }
            if(result.changed){
                for(int attempt=0;attempt<24&&!result.valid();attempt++){
                    try{Thread.sleep(100);}catch(InterruptedException ex){
                        Thread.currentThread().interrupt();throw new IOException(ENABLE,ex);
                    }
                }
            }
            if(!result.valid()&&result.attachedHere){
                Output actual=result.activeTarget();
                if(actual==null&&desktop.size()==1&&b.extendPair(choice))actual=result.activeTarget();
                if(actual!=null)target.setBounds(actual.bounds);
            }
            // Do not start capturing until the same independent desktop survives mode settlement.
            for(int i=0;i<3;i++){
                if(!result.valid()||result.activeTarget()==null)throw new IOException(ENABLE);
                if(i<2)try{Thread.sleep(100);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException(e);}
            }
            b.mode(choice.name,CURRENT);
            System.out.println("VDD mode "+target+" at "+b.dm.getInt(184)+" Hz");
            result.started=true;ready=true;
            return result;
        }finally{if(!ready)result.close();}
    }
    private boolean changed,started,woken;
    private final boolean disconnect=App.pref.getBoolean("detachVdd",true);
    // Index, position and resolution can change while a session is open.
    // Re-identify only the exact adapter and never touch a primary or cloned output.
    private Output activeTarget(){
        Buffers b=buffers.get();
        Output match=null;
        ArrayList<Rectangle> others=new ArrayList<>();
        for(int i=0;;i++){
            Output o=b.output(i);if(o==null)break;
            if(!o.attached||o.bounds==null||o.bounds.isEmpty())continue;
            if(output.matches(o))match=o;
            else others.add(o.bounds);
        }
        if(match==null||others.isEmpty())return null;
        for(Rectangle r:others)if(r.intersects(match.bounds))return null;
        return match;
    }
    private void detach(){
        Pointer old=null;
        try{
            try{old=win.SetThreadDpiAwarenessContext(Pointer.createConstant(-4));}catch(UnsatisfiedLinkError ignored){}
            Output now=activeTarget();if(now==null)return;
            Rectangle from=now.bounds;
            User32 u=User32.INSTANCE;
            ArrayList<WinDef.HWND> windows=new ArrayList<>();
            u.EnumWindows((h,unused)->{
                WinDef.RECT r=new WinDef.RECT();
                if(u.IsWindowVisible(h)&&u.GetWindowRect(h,r)&&r.right>r.left&&r.bottom>r.top
                    &&from.contains((r.left+r.right)/2,(r.top+r.bottom)/2))windows.add(h);
                return true;
            },null);
            // Move before detaching, even when Windows remembers window locations.
            recover(windows,from);
            Buffers b=buffers.get();
            for(int i=0;i<4;i++){
                Output current=activeTarget();
                if(current==null)return;
                Rectangle r=current.bounds;
                if(i==2){
                    b.reset();b.dm.setInt(72,POSITION|WIDTH|HEIGHT);
                    if(win.ChangeDisplaySettingsExW(current.name,b.dm,null,UPDATE_REGISTRY|0x10000000,null)==0)
                        win.ChangeDisplaySettingsExW(null,null,null,0,null);
                }else b.configure(current.name,i%2==0?new Rectangle():new Rectangle(r.x,r.y,0,0));
                try{Thread.sleep(250L*(i+1));}catch(InterruptedException ignored){}
                recover(windows,from);
            }
            if(activeTarget()!=null)javax.swing.SwingUtilities.invokeLater(()->javax.swing.JOptionPane.showMessageDialog(null,
                "Windows не отключила виртуальный экран. Выберите его в параметрах дисплея и нажмите «Отключить этот дисплей».","flowly",javax.swing.JOptionPane.WARNING_MESSAGE));
        }finally{if(old!=null)win.SetThreadDpiAwarenessContext(old);}
    }
    private void recover(ArrayList<WinDef.HWND> windows,Rectangle from){
        User32 u=User32.INSTANCE;
        int offset=20;
        for(WinDef.HWND h:windows){
            WinDef.RECT r=new WinDef.RECT();
            if(!u.IsWindowVisible(h)||!u.GetWindowRect(h,r)||!from.contains((r.left+r.right)/2,(r.top+r.bottom)/2))continue;
            u.SetWindowPos(h,null,offset,offset,0,0,0x4015);
            offset=offset%140+20;
        }
    }
    boolean valid(){
        if(closed)return false;
        Buffers b=buffers.get();
        Output now=b.output(output.index);
        if(!started&&!output.matches(now)){
            now=b.find(output);
            if(now!=null)output=now;
        }
        return output.matches(now)&&now.attached&&area.equals(now.bounds);
    }
    // Avoid re-enumerating all child monitors on every packet. Still validate
    // adapter identity, primary flag and exact capture bounds for each frame.
    boolean canStream(){
        if(closed)return false;
        Buffers b=buffers.get();
        if(!b.device(null,output.index)||(b.dd.getInt(324)&(PRIMARY|ATTACHED|MIRROR_DRIVER))!=ATTACHED)return false;
        return output.name.toString().equals(b.dd.getWideString(4))&&output.key.equals(b.dd.getWideString(584))
                &&(b.virtual()||valid())&&area.equals(b.mode(output.name,CURRENT));
    }
    void move(int x,int y){
        if(!area.contains(x,y)||win.SetPhysicalCursorPos(x,y)==0)
            throw new IllegalStateException("Cannot position pointer on virtual output");
    }
    @Override public void close(){
        synchronized(DisplayTarget.class){
            if(closed)return;
            try{
                // Only detach our verified, non-primary VDD. Never disable a physical adapter.
                if(woken||(!started&&changed)||(started&&(disconnect||attachedHere)))detach();
            }finally{
                closed=true;
                if(current==this)current=null;
                try{Runtime.getRuntime().removeShutdownHook(shutdown);}catch(IllegalStateException ignored){}
            }
        }
    }
}
