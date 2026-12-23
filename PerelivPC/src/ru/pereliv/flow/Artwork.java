package ru.pereliv.flow;

import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;
import static ru.pereliv.flow.App.*;

/** Vector artwork in the same 326 x 188 coordinate system as Android. */
final class Artwork extends JPanel {
    final boolean animate=pref.getBoolean("motion",true);
    final Timer clock=new Timer(16,e->repaint());
    static final Color plum=new Color(0x282044);
    final long start=System.nanoTime();
    final int phase=java.util.concurrent.ThreadLocalRandom.current().nextInt(6);
    static final int[][] pairs={{0,1},{0,2},{1,2},{1,0},{2,0},{2,1}};
    final boolean files;
    Artwork(){this(false);}
    Artwork(boolean transfer){files=transfer;setOpaque(false);setPreferredSize(new Dimension(320,184));clock.setCoalesce(true);}
    public void addNotify(){super.addNotify();if(animate)clock.start();}
    public void removeNotify(){clock.stop();super.removeNotify();}
    static void rect(Graphics2D g,Color c,double x,double y,double w,double h,double r){
        g.setColor(c);g.fill(new RoundRectangle2D.Double(x,y,w,h,2*r,2*r));
    }
    static void bloom(Graphics2D g,Color c,double x,double y,double radius,int lobes,double phase){
        Path2D p=new Path2D.Double();
        for(int i=0;i<180;i++){
            double a=i*Math.PI/90,r=radius*(1+.075*Math.cos(lobes*a+phase));
            if(i==0)p.moveTo(x+r,y);else p.lineTo(x+r*Math.cos(a),y+r*Math.sin(a));
        }
        p.closePath();g.setColor(c);g.fill(p);
    }
    static void star(Graphics2D g,double x,double y,double r,Color color){
        Path2D p=new Path2D.Double();p.moveTo(x,y-r);p.quadTo(x,y,x+r,y);p.quadTo(x,y,x,y+r);p.quadTo(x,y,x-r,y);p.quadTo(x,y,x,y-r);g.setColor(color);g.fill(p);
    }
    static void scene(Graphics2D base,double x,double y,double w,double h,double t,boolean phone){
        Graphics2D g=(Graphics2D)base.create();g.translate(x,y);
        g.clip(new RoundRectangle2D.Double(0,0,w,h,20,20));
        g.setPaint(new GradientPaint(0,0,new Color(0xffa496),0,(float)h,mix(PURPLE,Color.WHITE,50)));g.fillRect(0,0,180,140);
        double r=(phone?19:23)+Math.sin(t),sx=w*(.65+.045*Math.sin(t)),sy=h*(.34-.045*Math.sin(t));
        g.setColor(new Color(0xffec9e));g.fill(new Ellipse2D.Double(sx-r,sy-r,r*2,r*2));
        for(int j=0;j<3;j++){
            double a=Math.sin(t+j),b=h*(.45+j*.16);
            Path2D path=new Path2D.Double();path.moveTo(-2,b);
            path.curveTo(w*(.3+a*.09),b-h*.38,w*(.66-a*.07),b+h*.3,w+2,b-h*.07);
            path.lineTo(w+2,h+2);path.lineTo(-2,h+2);path.closePath();
            g.setColor(j==0?mix(PURPLE,Color.WHITE,50):j==1?mix(PURPLE,plum,20):mix(PURPLE,plum,73));g.fill(path);
        }
        g.dispose();
    }
    static void device(Graphics2D g,int side,int kind,double k,double t){
        boolean phone=kind==0,pc=kind==2;
        double w=phone?62:pc?132:119,h=phone?119:pc?77:89;
        Graphics2D a=(Graphics2D)g.create();
        a.translate(side==0?-68:68,(side==0?-4:4)*Math.sin(t)+(pc?-7:4)+20*(1-k));
        a.rotate(Math.toRadians((side==0?-1:1)*((phone?11:pc?2:6)+Math.cos(t)*2+(1-k)*16)));
        a.scale(k,.55+.45*k);
        if(pc){
            rect(a,plum,-8,h/2,16,21,3);rect(a,plum,-28,h/2+17,56,6,3);
        }
        double r=phone?17:pc?10:14;
        rect(a,mix(plum,PURPLE,40),-w/2-4,-h/2-1,w+10,h+10,r);
        rect(a,plum,-w/2-5,-h/2-5,w+10,h+10,r);
        scene(a,-w/2,-h/2,w,h,t,phone);
        if(phone)rect(a,plum,-10,-56,20,4,2);
        if(!pc)rect(a,Color.WHITE,-10,h/2-6,20,2,1);
        a.dispose();
    }
    static void transfer(Graphics2D g,double t){
        double wave=Math.sin(t);
        bloom(g,mix(SOFT,PURPLE,17),0,0,76,10,t*2);
        for(int i=0;i<2;i++){
            Graphics2D a=(Graphics2D)g.create();a.translate(i==0?-99:99,10+(i==0?wave:-wave)*4);
            a.rotate(i==0?-.12:.12);rect(a,plum,-41,-29,35,23,9);rect(a,plum,-41,-21,82,54,10);
            rect(a,i==0?mix(PURPLE,Color.WHITE,40):new Color(0xd0f68b),-42,-13,84,47,11);
            if(i==1){a.setColor(plum);a.setStroke(new BasicStroke(3,1,1));a.drawPolyline(new int[]{-9,-2,11},new int[]{9,16,3},3);}
            a.dispose();
        }
        for(int i=0;i<3;i++){
            double u=(t/Math.PI+i/3.)%1,k=Math.sin(u*Math.PI);if(k<.01)continue;
            Graphics2D a=(Graphics2D)g.create();a.translate(177*u-88.5,6-41*k);a.scale(k,k);a.rotate(.56*u-.28);
            rect(a,new Color(i==0?0xffeb9b:i==1?0xffb095:0xefe7ff),-14,-18,28,36,5);
            a.setColor(plum);a.setStroke(new BasicStroke(2,1,1));a.drawLine(-8,-5,8,-5);a.drawLine(-8,2,4,2);a.dispose();
        }
        star(g,-136,-34,10+wave*2,new Color(0xffb095));star(g,132,-36,10-wave*2,PURPLE);
    }
    protected void paintComponent(Graphics graphics){
        super.paintComponent(graphics);
        Graphics2D g=(Graphics2D)graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
        double t=animate?(System.nanoTime()%66000000000L)*2*Math.PI/5500000000L:0;
        double scale=Math.min(getWidth()/326.,getHeight()/188.),dy=Math.sin(t)*4,drift=Math.cos(t);
        g.translate(getWidth()*.5,getHeight()*.50);g.scale(scale,scale);
        if(files){transfer(g,t);g.dispose();return;}
        bloom(g,mix(SOFT,PURPLE,26),0,0,81,10,t*2);
        double cycle=animate?(System.nanoTime()-start)/3.2e9:0;
        int n=(int)cycle;
        double u=Math.max(0,(cycle-n-.73)/.27);u=u*u*(3-2*u);
        int[] from=pairs[(phase+n)%6],to=pairs[(phase+n+1)%6];
        for(int i=1;i>=0;i--){
            double k=from[i]==to[i]?1:Math.abs(Math.cos(Math.PI*u));
            if(k>.01)device(g,i,u<.5?from[i]:to[i],k,t);
        }
        for(int i=0;i<5;i++){
            double progress=(t/Math.PI+i*.2)%1,r=3*Math.sin(progress*Math.PI);
            g.setColor(Color.WHITE);g.fill(new Ellipse2D.Double(-61+145*progress-r,10-22*Math.sin(progress*Math.PI)-r,r*2,r*2));
        }
        bloom(g,new Color(0xd4f79a),-18,5,28+1.5*Math.cos(t*2),10,-t*3);
        g.setColor(plum);g.setStroke(new BasicStroke(2.6f,1,1));
        g.drawRoundRect(-32,-5,28,21,6,6);
        for(int r:new int[]{7,13,19})g.drawArc(-32-r,16-r,2*r,2*r,0,90);
        Color ink=mix(PURPLE,INK,24);
        star(g,-119,-43+dy,14+2*drift,ink);star(g,122,-57-dy,15-3*drift,new Color(0xff9358));
        star(g,99,-71-dy,8+drift,ink);star(g,-125,43,9-2*drift,ink);
        Path2D wave=new Path2D.Double();
        for(int i=0;i<=65;i++){double y=74+4*Math.sin(i*.27+t);if(i==0)wave.moveTo(6,y);else wave.lineTo(6+i,y);}
        g.setColor(ink);g.draw(wave);g.dispose();
    }
    static Icon tab(int type){
        return new Icon(){
            public int getIconWidth(){return 24;}public int getIconHeight(){return 24;}
            public void paintIcon(Component c,Graphics gg,int x,int y){
                Graphics2D g=(Graphics2D)gg.create();g.translate(x,y);g.setColor(c.getForeground());
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setStroke(new BasicStroke(1.9f,1,1));
                switch(type){
                    case 0 -> {g.drawRoundRect(2,4,20,14,4,4);g.drawLine(8,21,16,21);g.drawLine(12,18,12,21);}
                    case 1 -> {g.drawRoundRect(2,7,20,13,4,4);g.drawPolyline(new int[]{2,2,9,12},new int[]{12,4,4,7},4);}
                    case 2 -> {g.drawRoundRect(2,3,14,15,4,4);g.setColor(c.getBackground());g.fillRoundRect(10,8,13,15,4,4);g.setColor(c.getForeground());g.drawRoundRect(12,9,10,13,3,3);g.drawLine(16,19,18,19);}
                    default -> {for(int j=0;j<3;j++){int a=j==1?8:16,b=5+7*j;g.drawLine(2,b,a-3,b);g.drawLine(a+3,b,22,b);g.drawOval(a-3,b-3,6,6);}}
                }
                g.dispose();
            }
        };
    }
}
