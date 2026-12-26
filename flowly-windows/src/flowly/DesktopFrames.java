package ru.pereliv.flow;

import com.sun.jna.*;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import java.awt.image.*;
import java.io.*;
import javax.imageio.ImageIO;

/** Independent of ffmpeg and the tablet's AVC codec. One reusable top-down GDI buffer. */
final class DesktopFrames implements AutoCloseable {
    interface Gdi extends StdCallLibrary {
        Pointer CreateDCW(WString driver,WString device,Pointer output,Pointer mode);
        Pointer CreateCompatibleDC(Pointer source);
        Pointer CreateDIBSection(Pointer dc,Pointer info,int usage,PointerByReference data,Pointer section,int offset);
        Pointer SelectObject(Pointer dc,Pointer object);
        int SetStretchBltMode(Pointer dc,int mode);
        int BitBlt(Pointer dst,int x,int y,int w,int h,Pointer src,int sx,int sy,int op);
        int StretchBlt(Pointer dst,int x,int y,int w,int h,Pointer src,int sx,int sy,int sw,int sh,int op);
        int GetDeviceCaps(Pointer dc,int index);
        int GdiFlush();
        int DeleteDC(Pointer dc);
        int DeleteObject(Pointer object);
    }
    private static final Gdi g=Native.load("gdi32",Gdi.class);
    private Pointer source,buffer,dib,previous,bits;
    private final BufferedImage image;
    private final int sw,sh,w,h;
    private final ByteArrayOutputStream data=new ByteArrayOutputStream(256*1024);
    DesktopFrames(DisplayTarget target,int sw,int sh,int w,int h)throws IOException{
        this.sw=sw;this.sh=sh;this.w=w;this.h=h;
        image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        boolean ok=false;
        try(Memory info=new Memory(40)){
            WString name=target==null?new WString("DISPLAY"):target.name();
            source=g.CreateDCW(name,target==null?null:name,null,null);
            if(source==null||g.GetDeviceCaps(source,8)!=sw||g.GetDeviceCaps(source,10)!=sh)
                throw new IOException("Unexpected display dimensions");
            buffer=g.CreateCompatibleDC(source);
            if(buffer==null)throw new IOException("CreateCompatibleDC");
            info.clear();info.setInt(0,40);info.setInt(4,w);info.setInt(8,-h);
            info.setShort(12,(short)1);info.setShort(14,(short)32);
            PointerByReference ref=new PointerByReference();
            dib=g.CreateDIBSection(source,info,0,ref,null,0);bits=ref.getValue();
            if(dib==null||bits==null)throw new IOException("CreateDIBSection");
            previous=g.SelectObject(buffer,dib);
            if(previous==null)throw new IOException("SelectObject");
            g.SetStretchBltMode(buffer,3);ok=true;
        }finally{if(!ok)close();}
    }
    interface Cursor extends StdCallLibrary {
        int GetCursorInfo(Pointer info);
        int DrawIconEx(Pointer dc,int x,int y,Pointer icon,int w,int h,int step,Pointer brush,int flags);
    }
    private static final Cursor cursor=Native.load("user32",Cursor.class);
    private final Memory ci=new Memory(24);
    Pointer raw(java.awt.Rectangle area)throws IOException{
        int copied=w==sw&&h==sh?g.BitBlt(buffer,0,0,w,h,source,0,0,0x00CC0020):
                g.StretchBlt(buffer,0,0,w,h,source,0,0,sw,sh,0x00CC0020);
        if(copied==0)throw new IOException("Display capture failed");
        ci.setInt(0,24);
        if(cursor.GetCursorInfo(ci)!=0&&ci.getInt(4)==1){
            int x=ci.getInt(16),y=ci.getInt(20);
            if(area.contains(x,y))cursor.DrawIconEx(buffer,(x-area.x)*w/sw,(y-area.y)*h/sh,ci.getPointer(8),0,0,0,null,3);
        }
        g.GdiFlush();
        return bits;
    }
    byte[] next()throws IOException{
        if(g.StretchBlt(buffer,0,0,w,h,source,0,0,sw,sh,0x40CC0020)==0&&
           g.StretchBlt(buffer,0,0,w,h,source,0,0,sw,sh,0x00CC0020)==0)throw new IOException("StretchBlt");
        g.GdiFlush();
        bits.read(0,((DataBufferInt)image.getRaster().getDataBuffer()).getData(),0,w*h);
        data.reset();
        try(var out=new javax.imageio.stream.MemoryCacheImageOutputStream(data)){
            if(!ImageIO.write(image,"jpg",out))throw new IOException("JPEG unavailable");
        }
        return data.toByteArray();
    }
    public void close(){
        ci.close();
        if(previous!=null)g.SelectObject(buffer,previous);
        if(dib!=null)g.DeleteObject(dib);
        if(buffer!=null)g.DeleteDC(buffer);
        if(source!=null)g.DeleteDC(source);
    }
}
