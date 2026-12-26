package ru.pereliv.flow;

import com.sun.jna.*;
import java.awt.GraphicsEnvironment;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public class Check23 {
    public static void main(String[] args)throws Exception{
        var addr=NetworkInterface.networkInterfaces().flatMap(n->n.inetAddresses()).filter(a->a instanceof Inet4Address&&a.isSiteLocalAddress()).findFirst().orElseThrow();
        CountDownLatch invite=new CountDownLatch(1);
        try(Near n=new Near(Near.token(),"WinTest","pc",new Near.Events(){
            public void changed(){}
            public void invite(Near.Peer p,String key){if(key.equals("R")&&p.name.equals("TestTablet"))invite.countDown();}
        })){
            for(int i=0;i<50&&n.socket==null;i++)Thread.sleep(50);
            if(n.socket==null)throw new AssertionError("UDP bind failed");
            byte[] b=("PL22|"+Near.token()+"|tablet|TestTablet|R").getBytes(StandardCharsets.UTF_8);
            n.socket.send(new DatagramPacket(b,b.length,addr,Near.PORT));
            if(!invite.await(3,TimeUnit.SECONDS))throw new AssertionError("No invite");
            System.out.println("Request delivered to PC listener");
        }
        var dm=GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDisplayMode();
        int w=dm.getWidth(),h=dm.getHeight();
        try(var grab=new DesktopFrames(null,w,h,w,h)){
            var u=Native.load("user32",DesktopFrames.Cursor.class);
            var bits=grab.raw(new java.awt.Rectangle(0,0,w,h));
            var system=DesktopFrames.class.getDeclaredMethod("systemCursor",int.class,int.class);
            system.setAccessible(true);
            if(!(boolean)system.invoke(grab,100,100))throw new AssertionError("System cursor unavailable");
            System.out.println("System cursor rendered");
            int[] hash=new int[2];
            for(int i=0;i<2;i++){
                bits.setMemory(0,w*h*4L,(byte)80);
                var icon=u.LoadCursorW(null,Pointer.createConstant(i==0?32512:32515));
                if(!grab.drawCursor(icon,100,100))throw new AssertionError("DrawIconEx failed");
                hash[i]=java.util.Arrays.hashCode(bits.getByteArray(0,w*h*4));
            }
            if(hash[0]==hash[1])throw new AssertionError("No shape change");
            System.out.println("Arrow and crosshair have distinct pixels");
        }
        Release.latest(true);
        System.out.println("Live GitHub release list parsed");
    }
}
