package ru.pereliv.flow;

import java.io.*;
import java.util.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

// Android emulator only. The production selector is -d (physical USB), the test uses -e.
public class AdbCheck {
    public static void main(String[] args)throws Exception{
        int wanted=Integer.parseInt(args[0]);
        var peer=UsbBridge.forward(Path.of(args[1]),"-e");
        boolean host=peer.host();
        if(host!=(wanted!=1))throw new AssertionError("Unexpected USB role");
        try(var socket=peer.socket();var link=new Link(socket,host?Net.identity():null,System.getenv("FLOWLY_PIN"))){
            link.names("\u200bWindowsTest");
            link.screenKey(host,"33333333333333333333333333333333",Map.of(),"");
            link.tls.setSoTimeout(15000);
            if(!host){
                if(link.in.readUnsignedByte()!=Link.WAIT)throw new AssertionError("Android did not wait for consent");
                System.out.println("Android sender connected over ADB, waiting for consent");return;
            }
            link.signal(Link.WAIT);
            int mode=link.in.readUnsignedByte();
            if(mode!=(wanted==2?Link.MIRROR:Link.EXTEND))throw new AssertionError("Wrong screen mode "+mode);
            int w=link.in.readInt(),h=link.in.readInt();link.in.readBoolean();
            System.out.println("ADB desktop mode "+mode+" requested "+w+"x"+h);
            int height=wanted==2?360:480;
            link.desktopStart(640,height);
            var im=new BufferedImage(640,height,BufferedImage.TYPE_INT_RGB);
            var g=im.createGraphics();g.setColor(java.awt.Color.MAGENTA);g.fillRect(0,0,640,height);g.dispose();
            var bytes=new ByteArrayOutputStream();ImageIO.write(im,"jpg",bytes);
            for(int i=0;i<60;i++){
                link.still(bytes.toByteArray());
                Thread.sleep(100);
                while(link.in.available()>0){
                    int t=link.in.readUnsignedByte();
                    if(t==Link.PAINTED){System.out.println("Android painted the USB frame");return;}
                    if(t==Link.PING)link.signal(Link.PING);
                }
            }
            throw new AssertionError("No visible frame");
        }
    }
}
