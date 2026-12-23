package ru.pereliv.flow;

import com.sun.jna.*;
import com.sun.jna.ptr.*;
import com.sun.jna.platform.win32.*;
import java.util.*;

final class Loopback {
    static int call(Pointer ptr,int slot,Object... args){
        Object[] a=new Object[args.length+1];a[0]=ptr;System.arraycopy(args,0,a,1,args.length);
        int result=Function.getFunction(ptr.getPointer(0).getPointer(slot*(long)Native.POINTER_SIZE),Function.ALT_CONVENTION).invokeInt(a);
        if(result<0)throw new IllegalStateException(Integer.toHexString(result));
        return result;
    }
    static void capture(Flow f){
        Ole32 ole=Ole32.INSTANCE;boolean initialized=false;
        Pointer devices=null,endpoint=null,client=null,reader=null;
        try{
            initialized=ole.CoInitializeEx(null,0).intValue()>=0;
            if(!initialized)throw new IllegalStateException();
            PointerByReference ref=new PointerByReference();
            if(ole.CoCreateInstance(new Guid.CLSID("{BCDE0395-E52F-467C-8E3D-C4579291692E}"),null,1,new Guid.IID("{A95664D2-9614-4F35-A746-DE8DB63617E6}"),ref).intValue()<0)throw new IllegalStateException();
            devices=ref.getValue();
            call(devices,4,0,1,ref);endpoint=ref.getValue();
            call(endpoint,3,new Guid.IID("{1CB9AD4C-DBFA-4c32-B178-C2F568A703B2}"),1,null,ref);client=ref.getValue();
            Memory fmt=new Memory(18);fmt.clear();
            fmt.setShort(0,(short)1);fmt.setShort(2,(short)2);fmt.setInt(4,48000);fmt.setInt(8,192000);
            fmt.setShort(12,(short)4);fmt.setShort(14,(short)16);
            call(client,3,0,0x88020000,1000000L,0L,fmt,null);
            call(client,14,new Guid.IID("{C8ADBD64-E71E-48a0-A4DE-185C395CD317}"),ref);reader=ref.getValue();
            call(client,10);
            IntByReference count=new IntByReference(),flags=new IntByReference();
            byte[] data=new byte[3840];
            while(!f.closed&&f.sound){
                call(reader,5,count);
                if(count.getValue()==0){Thread.sleep(6);continue;}
                call(reader,3,ref,count,flags,null,null);
                int n=count.getValue();if(n==0)continue;
                try{
                    for(int offset=0;offset<n;offset+=960){
                        int bytes=4*Math.min(960,n-offset);
                        if((flags.getValue()&2)!=0)Arrays.fill(data,(byte)0);
                        else ref.getValue().read(offset*4L,data,0,bytes);
                        f.link.audio(data,bytes);
                    }
                }finally{call(reader,4,n);}
            }
        }catch(Exception e){if(!f.closed)f.status("Показ без звука · аудиовыход недоступен");}
        finally{
            if(client!=null)try{call(client,11);}catch(Exception ignored){}
            for(Pointer p:new Pointer[]{reader,client,endpoint,devices})if(p!=null)try{call(p,2);}catch(Exception ignored){}
            if(initialized)ole.CoUninitialize();
        }
    }
}
