import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import javax.imageio.ImageIO;
import java.io.*;
class Logo{
 public static void main(String[] args)throws Exception{
 BufferedImage img=new BufferedImage(256,256,2);Graphics2D g=img.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
 g.scale(256d/86,256d/86);Color violet=new Color(0x4531A5);g.setColor(violet);g.fillRoundRect(0,0,86,86,47,47);g.translate(-11,-11);
 g.setColor(new Color(0xD8CBFF));g.fillRoundRect(32,33,48,38,19,19);g.setColor(violet);g.fillRoundRect(38,39,36,26,6,6);
 g.setColor(new Color(0xCCF580));for(int i=0;i<3;i++){int b=55-11*i,a=48+11*i;Path2D p=new Path2D.Float();p.moveTo(26,a);p.quadTo(b,a,b,77);p.lineTo(b-7,77);p.quadTo(b-7,a+7,26,a+7);p.closePath();g.fill(p);}
 g.setColor(new Color(0xFFB889));Path2D p=new Path2D.Float();p.moveTo(61,41);p.quadTo(62,50,71,51);p.quadTo(62,52,61,61);p.quadTo(60,52,51,51);p.quadTo(60,50,61,41);g.fill(p);
 ImageIO.write(img,"PNG",new File(args[0]));
 }}
