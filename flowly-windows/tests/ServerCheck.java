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
  InetAddress local=Net.adapters().stream().map(InterfaceAddress::getAddress).findFirst().orElseThrow();
  SwingUtilities.invokeAndWait(()->{
   App.pref.putBoolean("updates",false);App.pref.putBoolean("motion",false);App.pref.put("bunnyTour","2.12.1");App.pref.putBoolean("near",false);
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
  try(DisplayTarget again=DisplayTarget.open(1600,1000)){
   if(!again.valid())throw new AssertionError("Reconnect failed");
   System.out.println("Reconnect OK "+again.area);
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
    panel.setBounds(b.x+b.width/4-90,b.y+b.height/4-90,180,180);panel.setAlwaysOnTop(true);panel.setVisible(true);return;
   }throw new AssertionError("No device");
  });
 }
}
