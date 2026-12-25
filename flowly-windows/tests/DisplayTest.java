package ru.pereliv.flow;

import java.awt.*;
import java.io.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Windows only. Run on a disposable desktop with the packaged VDD installed. */
public class DisplayTest {
    static JWindow panel;
    static final Color MARKER=new Color(225,35,162);
    static void check(BufferedImage image,String path)throws Exception{
        if(image==null)throw new IOException("No frame via "+path);
        int passed=0;
        for(int i=-4;i<=4;i++)for(int j=-4;j<=4;j++){
            Color c=new Color(image.getRGB(image.getWidth()/2+5*i,image.getHeight()/2+5*j));
            if(c.getRed()>190&&c.getGreen()<75&&c.getBlue()>125)passed++;
        }
        if(passed<75)throw new AssertionError(path+" failed to show the window on display 2: "+passed+"/81");
        System.out.println(path+" verified "+passed+"/81 pixels in test window");
    }
    static void run()throws Exception{
        System.out.println("Eligible VDD outputs: "+DisplayTarget.list());
        try(DisplayTarget target=DisplayTarget.open(1920,1200)){
            Rectangle r=target.area;
            System.out.println("Extended desktop "+r);
            if(!target.valid()||r.contains(0,0))throw new AssertionError("Not extended");
            Thread.sleep(2500);
            SwingUtilities.invokeAndWait(()->{
                for(GraphicsDevice d:GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()){
                    GraphicsConfiguration gc=d.getDefaultConfiguration();Rectangle b=gc.getBounds();
                    System.out.println("AWT "+b);
                    if(b.x!=r.x||b.y!=r.y)continue;
                    panel=new JWindow(gc);panel.getContentPane().setBackground(MARKER);
                    panel.setBounds(b.x+b.width/2-160,b.y+b.height/2-120,320,240);
                    panel.setAlwaysOnTop(true);panel.setVisible(true);return;
                }
                throw new AssertionError("No matching virtual desktop in AWT");
            });
            Thread.sleep(1600);
            try(DesktopFrames frames=new DesktopFrames(target,r.width,r.height,960,540)){
                check(ImageIO.read(new ByteArrayInputStream(frames.next())),"GDI/JPEG");
            }
            Process ff=new ProcessBuilder(new File("ffmpeg.exe").getAbsolutePath(),"-v","error","-f","gdigrab","-offset_x",""+r.x,"-offset_y",""+r.y,
                "-video_size",r.width+"x"+r.height,"-i","desktop","-frames:v","1","-c:v","libx264","-profile:v","baseline",
                "-pix_fmt","yuv420p","-preset","ultrafast","-tune","zerolatency","-f","h264","pipe:1").redirectError(ProcessBuilder.Redirect.INHERIT).start();
            byte[] avc=ff.getInputStream().readAllBytes();
            if(ff.waitFor()!=0||avc.length==0)throw new AssertionError("No H.264 image");
            Process decode=new ProcessBuilder(new File("ffmpeg.exe").getAbsolutePath(),"-v","error","-f","h264","-i","pipe:0","-frames:v","1","-f","image2pipe","-vcodec","png","pipe:1")
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
            try(var out=decode.getOutputStream()){out.write(avc);}
            byte[] png=decode.getInputStream().readAllBytes();
            if(decode.waitFor()!=0)throw new AssertionError("Decode error");
            check(ImageIO.read(new ByteArrayInputStream(png)),"gdigrab/H.264");
            if(!target.valid())throw new AssertionError("Display lost");
        }finally{if(panel!=null)SwingUtilities.invokeAndWait(()->panel.dispose());}
    }
    public static void main(String[] args){
        try{run();System.exit(0);}catch(Throwable e){e.printStackTrace();System.exit(1);}
    }
}
