package ru.pereliv.flow;
import java.awt.*;
import javax.swing.*;
import java.net.*;
public class ServerCheck {
 static App app; static Flow f; static JFrame panel;
 static boolean approve(Container c){
  for(Component x:c.getComponents()){
   if(x instanceof JButton b && b.getText().equals("Только показ")){ b.doClick();return true; }
   if(x instanceof Container p && approve(p))return true;
  }return false;
 }
 public static void main(String[] args){try{run();System.exit(0);}catch(Throwable e){e.printStackTrace();if(app!=null)System.err.println(app.status.getText());System.exit(1);}}
 static void run()throws Exception{
  var api=com.sun.jna.Native.load("user32",DisplayTarget.Displays.class);
  int single=api.SetDisplayConfig(0,null,0,null,0x80|0x1);
  Thread.sleep(1800);
  // Hyper-V may label the VDD as internal. Keep the actual VM desktop on.
  var device=new com.sun.jna.Memory(840);
  boolean virtualPrimary=false;
  for(int i=0;;i++){
   device.clear();device.setInt(0,840);
   if(api.EnumDisplayDevicesW(null,i,device,0)==0)break;
   if((device.getInt(324)&4)==0)continue;
   System.out.println("Primary: "+device.getWideString(68));
   var name=new com.sun.jna.WString(device.getWideString(4));
   virtualPrimary=device.getWideString(328).toUpperCase().contains("MTTVDD")||device.getWideString(68).toLowerCase().contains("virtual display driver");
   device.clear();device.setInt(0,840);
   if(api.EnumDisplayDevicesW(name,0,device,0)!=0)virtualPrimary|=device.getWideString(328).contains("MTT1337");
  }
  if(virtualPrimary){
   System.out.println("Hyper-V is the external target, selecting it alone");
   single=api.SetDisplayConfig(0,null,0,null,0x80|0x8);
   Thread.sleep(2000);
  }
  if(single!=0)throw new AssertionError("Cannot select single display");
  System.out.println("PC screen only rc="+single+" VDD="+DisplayTarget.list());
  if(GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices().length!=1)throw new AssertionError("Not primary only");
  InetAddress local=Net.adapters().stream().map(InterfaceAddress::getAddress).findFirst().orElseThrow();
  SwingUtilities.invokeAndWait(()->{
   App.pref.putBoolean("updates",false);App.pref.putBoolean("motion",true);App.pref.put("vddOutput","obsolete-device");App.pref.put("bunnyTour","2.15");App.pref.putBoolean("near",false);
   App.appearance();app=new App();app.audio.setSelected(false);
   f=new Flow(app,true,false,null,"","",null,null,null);app.begin(f);
   new javax.swing.Timer(160,e->{
    if(!f.extended||!f.peer.equals("TabletTest")||!local.equals(f.socket.getInetAddress()))return;
    for(Window w:Window.getWindows())if(w instanceof JDialog d&&d.isShowing()&&d.getTitle().equals("Показ экрана")&&approve(d))((javax.swing.Timer)e.getSource()).stop();
   }).start();
  });
  for(int i=0;i<200&&(f.server==null||!f.server.isBound());i++)Thread.sleep(100);
  ru.merwleem.flowly.TabletCheck.connect(local,Net.CAST,f.code);
  for(int i=0;i<80&&!f.closed;i++)Thread.sleep(100);
  if(!f.closed)throw new AssertionError("Disconnect");System.out.println("Session disconnected OK");
  Thread.sleep(2500);
  System.out.println("After disconnect: "+DisplayTarget.list());
  if(GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices().length!=1)throw new AssertionError("VDD still attached");
  SwingUtilities.invokeAndWait(()->{
   System.out.println("Window after disconnect: "+panel.getBounds());
   if(!GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getBounds().intersects(panel.getBounds()))throw new AssertionError("Window stranded");
   panel.dispose();
  });
  System.out.println("Primary-only confirmed, requesting automatic Extend");
  try(DisplayTarget again=DisplayTarget.open(1600,1200)){
   if(!again.valid())throw new AssertionError("Reconnect failed");
   Thread.sleep(800);
   if(GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices().length!=2||again.area.contains(0,0))throw new AssertionError("Windows did not extend");
   System.out.println("Reconnect OK "+again.area);
   if(again.area.width*3!=again.area.height*4)throw new AssertionError("Expected 4:3 "+again.area);
   var m=new com.sun.jna.Memory(220);m.clear();m.setShort(68,(short)220);m.setInt(72,0x20);
   m.setInt(76,-again.area.width);m.setInt(80,0);
   var win=com.sun.jna.Native.load("user32",DisplayTarget.Displays.class);
   int rc=win.ChangeDisplaySettingsExW(again.name(),m,null,1,null);
   if(rc!=0||again.valid())throw new AssertionError("VDD move "+rc);
   System.out.println("VDD moved to left before second disconnect");
  }
  Thread.sleep(1800);
  if(GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices().length!=1)throw new AssertionError("VDD still active on second disconnect");
  System.out.println("Window return and both disconnects verified");
  if(ru.merwleem.flowly.TabletCheck.measured<55)throw new AssertionError("Low throughput");
 }
 public static void marker()throws Exception{
  if(f.display==null||!f.extended||!f.display.valid()||f.display.area.contains(0,0))throw new AssertionError("Not extended");
  System.out.println("Server selected "+f.display.area);
  long start=System.nanoTime();
  for(int i=0;i<30;i++)if(!f.display.canStream())throw new AssertionError();
  System.out.println("Validation ms/frame "+(System.nanoTime()-start)/30e6);
  SwingUtilities.invokeAndWait(()->{
   for(GraphicsDevice d:GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()){
    var gc=d.getDefaultConfiguration();var b=gc.getBounds();if(b.x!=f.display.area.x||b.y!=f.display.area.y)continue;
    panel=new JFrame("flowly test",gc);panel.setUndecorated(true);panel.getContentPane().setBackground(Color.MAGENTA);
    panel.setBounds(b.x+b.width/4-90,b.y+b.height/4-90,180,180);panel.setAlwaysOnTop(true);panel.setVisible(true);
    f.display.move(b.x+b.width/4+24,b.y+b.height/4+24);
    new javax.swing.Timer(16,e->{
        if(f.closed){((javax.swing.Timer)e.getSource()).stop();return;}
        panel.setLocation(b.x+b.width/4-90+(int)(25*Math.sin(System.nanoTime()/1.0e8)),b.y+b.height/4-90);
    }).start();return;
   }throw new AssertionError("No device");
  });
 }
}
