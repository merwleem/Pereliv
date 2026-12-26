package ru.merwleem.flowly;
import java.net.*;import java.io.*;import java.util.*;import javax.imageio.ImageIO;
public class TabletCheck {
 public static volatile double measured;
 static void check(byte[] data,String format)throws Exception{
  var im=ImageIO.read(new ByteArrayInputStream(data));if(im==null)throw new AssertionError("Empty frame");
  if(Math.abs(im.getWidth()*9-im.getHeight()*16)>32)throw new AssertionError("Expected 16:9");
  var c=new java.awt.Color(im.getRGB(im.getWidth()/4,im.getHeight()/4));
  if(c.getRed()<220||c.getGreen()>30||c.getBlue()<220)throw new AssertionError(format+" missing marker "+c);
  int white=0,black=0;
  for(int x=im.getWidth()/4+20;x<im.getWidth()/4+44;x++)for(int y=im.getHeight()/4+20;y<im.getHeight()/4+50;y++){
   int rgb=im.getRGB(x,y);
   if(((rgb>>8)&255)>170)white++;
   if(((rgb>>16)&255)<90&&(rgb&255)<90)black++;
  }
  if(white<20||black<5)throw new AssertionError(format+" cursor not visible "+white+" "+black);
  System.out.println(format+" cursor verified "+white+" "+black);
  System.out.println("Tablet received "+format+" magenta window from VDD "+im.getWidth()+" x "+im.getHeight());
 }
 public static void connect(InetAddress addr,int port,String pin)throws Exception{
  try(Socket s=new Socket(addr,port);Link pc=new Link(s,null,pin)){
   pc.tls.setSoTimeout(15000);pc.names("\u200cTabletTest");assert pc.adaptive&&pc.peerType.equals("pc");
   pc.screenKey(false,"22222222222222222222222222222222",Map.of(),"");var in=pc.in;
   if(in.readUnsignedByte()!=Link.WAIT)throw new IOException();
   pc.out.writeByte(Link.EXTEND);pc.out.writeInt(1920);pc.out.writeInt(1080);pc.out.writeBoolean(false);pc.out.flush();
   System.out.println("Authenticated, requested EXTEND");
   int frames=0;long measure=0;boolean avc=false,requested=false;long start=System.nanoTime();
   while(System.nanoTime()-start<25000000000L){
    int t=in.readUnsignedByte();
    if(t==Link.DESKTOP_START){System.out.println("Desktop start "+in.readInt()+" x "+in.readInt());ru.pereliv.flow.ServerCheck.marker();pc.signal(Link.SHOW);start=System.nanoTime();}
    else if(t==Link.CONFIG){in.readInt();in.readInt();in.skipNBytes(in.readInt());in.skipNBytes(in.readInt());}
    else if(t==Link.FRAME){int size=in.readInt();in.readLong();int flags=in.readInt();byte[] frame=in.readNBytes(size);
     if(!avc&&(flags&1)!=0&&System.nanoTime()-start>1200000000L){
      var dec=new ProcessBuilder(new File("ffmpeg.exe").getAbsolutePath(),"-v","error","-f","h264","-i","pipe:0","-frames:v","1","-f","image2pipe","-vcodec","png","pipe:1").start();
      try(var sink=dec.getOutputStream()){sink.write(frame);}check(dec.getInputStream().readAllBytes(),"H264");avc=true;pc.signal(Link.PAINTED);measure=System.nanoTime()+1000000000L;
     }else if(avc&&!requested){
      if(System.nanoTime()<measure)continue;
      if(++frames%30==0)pc.signal(Link.PAINTED);
      long elapsed=System.nanoTime()-measure;
      if(elapsed>=6000000000L){
       double fps=frames*1e9/elapsed;
       System.out.printf(Locale.ROOT,"H264 received %.2f fps over %.2f seconds%n",fps,elapsed/1e9);
       measured=fps;
       requested=true;pc.signal(Link.COMPAT);
      }
     }
    }else if(t==Link.STILL){if(!requested)throw new AssertionError("No AVC");check(in.readNBytes(in.readInt()),"JPEG");pc.signal(Link.PAINTED);pc.signal(Link.END);return;}
    else if(t!=Link.PING)throw new IOException("unexpected packet "+t);
   }throw new AssertionError("No image");
  }
 }
}
