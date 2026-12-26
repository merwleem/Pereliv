package ru.pereliv.flow;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import static ru.pereliv.flow.App.*;

final class Welcome extends JComponent {
    static final String VERSION="2.14.1";
    final App app;
    final JLabel target;
    long start;
    final Pulse clock=new Pulse(this::frame);
    double u;
    Welcome(App app,JLabel target){
        this.app=app;this.target=target;
        addMouseListener(new MouseAdapter(){public void mousePressed(MouseEvent e){finish();}});
    }
    void begin(){
        if(!pref.getBoolean("motion",true)){finish();return;}
        start=System.nanoTime();target.setVisible(false);
        app.setGlassPane(this);setVisible(true);clock.start();
    }
    boolean frame(){
        double p=Math.max(0,Math.min(1,((System.nanoTime()-start)/1e6-1000)/730));
        u=1-Math.pow(1-p,3);
        if(p>=1||!app.isShowing()||app.job!=null){finish();return false;}
        repaint();return true;
    }
    void finish(){
        clock.stop();setVisible(false);target.setVisible(true);
        SwingUtilities.invokeLater(()->{
            if(app.isShowing()&&app.job==null&&!VERSION.equals(pref.get("bunnyTour","")))guide(app);
            if(pref.getBoolean("updates",true)&&app.job==null)app.update(false);
        });
    }
    protected void paintComponent(Graphics graphics){
        Graphics2D g=(Graphics2D)graphics.create();
        g.setColor(new Color(BG.getRed(),BG.getGreen(),BG.getBlue(),(int)(255*Math.max(0,1-u*1.35))));g.fillRect(0,0,getWidth(),getHeight());
        Point dest=SwingUtilities.convertPoint(target,21,target.getHeight()/2,this);
        double size=156-114*u;
        double x=getWidth()*.5*(1-u)+dest.x*u-size/2;
        double y=getHeight()*.5*(1-u)+dest.y*u-size/2-160*u*(1-u);
        Bunny.draw(g,x,y,size,0,bunnyTile,bunnyFace,bunnySpark);g.dispose();
    }
    static void guide(App app){
        JDialog dialog=new JDialog(app,"Знакомство с flowly",true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JPanel box=new JPanel(new BorderLayout(0,16));box.setBackground(BG);pad(box,24,28);
        long born=System.nanoTime();
        boolean motion=pref.getBoolean("motion",true);
        JComponent host=new JComponent(){
            protected void paintComponent(Graphics g){
                Bunny.draw(g,(getWidth()-112)/2.,4,112,motion?(System.nanoTime()-born)/1e9:0,bunnyTile,bunnyFace,bunnySpark);
            }
        };
        host.setPreferredSize(new Dimension(384,120));box.add(host,BorderLayout.NORTH);
        String[] names={"Привет! Я зайчик flowly","Покажем экран?","Передай файл по Wi-Fi"};
        String[] tips={"Открой flowly на обоих устройствах и подключи их к одной сети Wi-Fi. Выбери второе устройство в списке рядом.",
            "Нажми «Создать код» и введи его на втором устройстве. Разрешай управление только тем, кому доверяешь.",
            "Открой «Файлы», выбери документ или фото и передай код получателю. Нажми на зайчика в шапке, чтобы снова открыть эти подсказки."};
        JLabel title=label("",22,INK);
        JTextArea text=new JTextArea(5,30);text.setEditable(false);text.setLineWrap(true);text.setWrapStyleWord(true);
        text.setFont(font(16,false));text.setOpaque(false);text.setForeground(FAINT);
        JPanel center=new JPanel(new BorderLayout(0,10));center.setOpaque(false);
        center.add(title,BorderLayout.NORTH);center.add(text);box.add(center);
        JPanel actions=row();int[] index={0};
        JButton skip=button("Пропустить",SOFT,INK,dialog::dispose);
        JButton next=button("Дальше",PURPLE,onPrimary,()->{});
        Runnable show=()->{
            int n=index[0];title.setText(names[n]);text.setText(tips[n]);text.setCaretPosition(0);
            next.setText(n==2?"Начать":"Дальше");skip.setVisible(n<2);
            dialog.setTitle("flowly · "+(n+1)+" из 3");
        };
        next.addActionListener(e->{if(++index[0]==3)dialog.dispose();else show.run();});
        actions.add(next);actions.add(skip);box.add(actions,BorderLayout.SOUTH);
        dialog.setContentPane(box);show.run();dialog.getRootPane().setDefaultButton(next);
        dialog.pack();dialog.setLocationRelativeTo(app);
        Pulse clock=new Pulse(()->{host.repaint();return true;});
        if(motion)clock.start();
        try{dialog.setVisible(true);}finally{clock.stop();pref.put("bunnyTour",VERSION);}
    }
}
