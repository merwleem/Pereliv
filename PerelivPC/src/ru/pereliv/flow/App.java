package ru.pereliv.flow;

import com.formdev.flatlaf.FlatLightLaf;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.security.MessageDigest;
import javax.swing.*;
import javax.swing.border.*;
import static ru.pereliv.flow.Net.*;

public final class App extends JFrame {
    static final Color BG=new Color(0xf7f5ff),INK=new Color(0x261e3c),FAINT=new Color(0x6a627e),PURPLE=new Color(0x5641bd),SOFT=new Color(0xe9e3ff),LIME=new Color(0xd1f690),WHITE=Color.WHITE,RED=new Color(0xffddd8);
    final Screen canvas=new Screen(this);
    final JCheckBox audio=new JCheckBox("Передавать звук компьютера");
    final JLabel status=label("В одной сети Wi-Fi",14,FAINT);
    final JTextField pin=new JTextField(),ip=new JTextField();
    final JPanel root=new JPanel(new BorderLayout()),body=new JPanel(new BorderLayout()),bar=row();
    final JLabel caption=label("",15,INK);
    final JButton remember=button("Доверять",SOFT,INK,this::remember);
    final JButton mute=button("Звук",SOFT,INK,()->toggleAudio());
    volatile Flow job;
    boolean max,listening;
    int tab;
    DatagramSocket listener;
    final Map<Path,Long> seen=new ConcurrentHashMap<>();
    static Font font(int n,boolean bold){return new Font("Segoe UI",bold?Font.BOLD:Font.PLAIN,n);}
    static JLabel label(String s,int size,Color c){
        JLabel l=new JLabel(s);l.putClientProperty("html.disable",true);l.setFont(font(size,size>=19));l.setForeground(c);return l;
    }
    static void pad(JComponent c,int y,int x){c.setBorder(new EmptyBorder(y,x,y,x));}
    static JPanel row(){JPanel p=new JPanel(new FlowLayout(FlowLayout.LEFT,7,5));p.setOpaque(false);return p;}
    static JPanel col(){JPanel p=new JPanel();p.setOpaque(false);p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));return p;}
    static void add(JPanel p,JComponent c,int gap){
        if(gap>0)p.add(Box.createVerticalStrut(gap));
        c.setAlignmentX(0);c.setMaximumSize(new Dimension(2000,c.getPreferredSize().height));p.add(c);
    }
    static JButton button(String name,Color bg,Color fg,Runnable r){
        JButton b=new JButton(name);b.setBackground(bg);b.setForeground(fg);b.setFont(font(15,true));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));b.setMargin(new Insets(10,18,10,18));
        b.setFocusPainted(false);b.addActionListener(e->r.run());return b;
    }
    static JPanel card(Color color){
        JPanel p=new JPanel(){protected void paintComponent(Graphics g){
            Graphics2D a=(Graphics2D)g.create();a.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            a.setColor(color);a.fillRoundRect(0,0,getWidth(),getHeight(),48,48);a.dispose();
        }};
        p.setOpaque(false);p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));pad(p,24,26);return p;
    }
    static final class Hero extends JPanel {
        Hero(){setOpaque(false);setPreferredSize(new Dimension(300,144));}
        protected void paintComponent(Graphics g){
            var a=(Graphics2D)g.create();a.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            a.translate(getWidth()*.48,73);double k=Math.min(1,getWidth()/280d);a.scale(k,k);
            a.setColor(new Color(0xc9bbfa));a.fillRoundRect(-100,-53,164,101,22,22);
            a.setColor(PURPLE);a.fillRoundRect(-93,-46,150,87,16,16);
            a.setColor(INK);a.fillRoundRect(27,-28,57,95,19,19);
            a.setColor(LIME);a.fillRoundRect(32,-23,47,85,14,14);
            a.setColor(INK);a.fillRoundRect(49,54,14,3,3,3);
            double t=System.currentTimeMillis()*.0015;
            for(int i=0;i<5;i++){
                double u=(t*.42+i*.2)%1;
                a.setColor(u<.77?WHITE:PURPLE);
                a.fillOval((int)(-71+120*u),(int)(9-34*Math.sin(Math.PI*u)),8,8);
            }
            a.translate(-92,34);a.rotate(t*.3);a.setColor(new Color(0xffb889));
            for(int i=0;i<6;i++){a.rotate(Math.PI/3);a.fillRoundRect(-6,-25,12,50,12,12);}
            a.dispose();
        }
    }
    App(){
        super("Перелив");setIconImage(new ImageIcon("mark.png").getImage());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent e){
            if(job!=null)job.stop("Завершено");close(listener);dispose();System.exit(0);
        }});
        root.setBackground(BG);body.setOpaque(false);setContentPane(root);root.add(body);
        var foot=new JPanel(new BorderLayout());foot.setOpaque(false);pad(foot,12,28);foot.add(status);
        foot.add(label("devoped by merwleem :P",12,FAINT),BorderLayout.EAST);root.add(foot,BorderLayout.SOUTH);
        pin.putClientProperty("JTextField.placeholderText","000 000");pin.setFont(font(28,true));pin.setMargin(new Insets(8,14,8,14));
        ip.putClientProperty("JTextField.placeholderText","IP устройства · необязательно");ip.setMargin(new Insets(10,14,10,14));
        pin.addActionListener(e->join());ip.addActionListener(e->join());
        audio.setOpaque(false);audio.setFont(font(14,false));
        setMinimumSize(new Dimension(825,620));setSize(960,705);setLocationRelativeTo(null);
        home(0);setVisible(true);
    }
    void home(int page){
        tab=page;body.removeAll();pin.setText("");
        JPanel top=new JPanel(new BorderLayout());top.setOpaque(false);pad(top,14,24);
        JLabel brand=label(" Перелив",25,INK);
        brand.setIcon(new ImageIcon(new ImageIcon("mark.png").getImage().getScaledInstance(42,42,Image.SCALE_SMOOTH)));top.add(brand,BorderLayout.WEST);
        JPanel tabs=row();String[] names={"Экран","Файлы","Устройства"};
        for(int i=0;i<3;i++){int j=i;tabs.add(button(names[i],j==page?PURPLE:SOFT,j==page?WHITE:INK,()->home(j)));}
        top.add(tabs,BorderLayout.EAST);body.add(top,BorderLayout.NORTH);
        if(page==2){devices();refresh();return;}
        boolean files=page==1;
        JPanel columns=new JPanel(new GridLayout(1,2,16,0));columns.setOpaque(false);pad(columns,4,24);
        JPanel a=card(SOFT),b=card(WHITE);columns.add(a);columns.add(b);body.add(columns);
        add(a,label(files?"Отправить файл":"Показать экран",27,INK),0);
        add(a,label(files?"С компьютера на телефон":"С компьютера на другое устройство",15,FAINT),6);
        Hero hero=new Hero();add(a,hero,10);
        javax.swing.Timer ticker=new javax.swing.Timer(32,e->hero.repaint());
        hero.addHierarchyListener(e->{if(hero.isShowing())ticker.start();else ticker.stop();});
        if(!files)add(a,audio,10);
        add(a,button(files?"Выбрать файл":"Создать код",PURPLE,WHITE,()->offer(files)),16);
        add(a,label("Адрес ПК   "+ips(),13,FAINT),16);
        add(b,label(files?"Получить файл":"Смотреть экран",27,INK),0);
        add(b,label("Введите код со второго устройства",15,FAINT),7);
        add(b,pin,26);add(b,ip,9);
        add(b,button(files?"Получить по коду":"Подключиться",LIME,INK,this::join),16);
        add(b,label("Телефон и ПК должны быть в одной сети.",14,FAINT),24);
        add(b,label(files?"Сохранение в выбранную папку":"Для мыши выберите «Показ и управление»",14,FAINT),5);
        refresh();
    }
    void refresh(){root.revalidate();root.repaint();}
    void offer(boolean files){
        File path=null;
        if(files){JFileChooser c=new JFileChooser();if(c.showOpenDialog(this)!=JFileChooser.APPROVE_OPTION)return;path=c.getSelectedFile();if(!path.isFile())return;}
        begin(new Flow(this,true,files,path,"","",null,null,null));
    }
    void join(){
        String code=pin.getText().replace(" ",""),addr=ip.getText().trim();
        if(!code.matches("[0-9]{6}")||(!addr.isBlank()&&!addr.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))){status.setText("Проверьте код и локальный IPv4-адрес");return;}
        begin(new Flow(this,false,tab==1,null,code,addr,null,null,null));
    }
    void begin(Flow f){
        if(job!=null)return;
        job=f;status.setText("Соединяемся…");body.removeAll();
        JPanel panel=card(SOFT);
        add(panel,label(f.files?"Передача файла":f.host?"Показ рабочего стола":"Просмотр экрана",30,INK),8);
        if(f.host&&f.trusted==null){
            add(panel,label(f.code.substring(0,3)+" "+f.code.substring(3),58,PURPLE),34);
            add(panel,label("Введите этот код на втором устройстве",17,INK),8);
            add(panel,label("IP компьютера   "+ips(),15,FAINT),14);
        }else add(panel,label(f.trusted==null?"Проверяем код…":"Устройство   "+f.trusted.name(),21,PURPLE),26);
        add(panel,button("Отмена",WHITE,INK,this::disconnect),36);
        JPanel wrap=new JPanel(new BorderLayout());wrap.setOpaque(false);pad(wrap,48,70);wrap.add(panel);body.add(wrap);refresh();f.start();
    }
    void later(Flow f,Runnable action){SwingUtilities.invokeLater(()->{if(job==f)action.run();});}
    void active(Flow f){
        body.removeAll();bar.removeAll();caption.setText(f.host?"Рабочий стол":"Просмотр");
        bar.add(caption);
        if(f.pair!=null){remember.setVisible(true);bar.add(remember);}
        if(!f.host){bar.add(mute);bar.add(button("F11",SOFT,INK,this::maximize));}
        bar.add(button("Отключиться",RED,INK,this::disconnect));body.add(bar,BorderLayout.NORTH);
        if(!f.host){body.add(canvas);control(f);canvas.requestFocusInWindow();}
        else{
            JPanel a=card(SOFT);add(a,label("Вы показываете экран",31,INK),40);
            add(a,label(f.peer,24,PURPLE),14);
            add(a,label("Можно свернуть это окно. Закрытие завершит показ.",16,FAINT),20);
            body.add(a);status.setText(f.sound?"Рабочий стол и звук":"Только рабочий стол");
        }
        mute.setText(f.sound?"Без звука":"Включить звук");refresh();
    }
    void control(Flow f){
        status.setText(f.peer+(f.grant==0?"   ·   Только просмотр":"   ·   Мышь и колесо   ·   Назад — ПКМ   ·   Домой — Home   ·   Стрелки — прокрутка"));
    }
    void toggleAudio(){if(job!=null){job.sound=!job.sound;mute.setText(job.sound?"Без звука":"Включить звук");}}
    void maximize(){
        max=!max;bar.setVisible(!max);setExtendedState(max?MAXIMIZED_BOTH:NORMAL);refresh();
    }
    void disconnect(){if(job!=null)job.stop("Отключено");}
    void finish(String msg){
        if(max)maximize();
        canvas.release();canvas.frame=null;job=null;status.setText(msg);home(tab);
    }
    void remember(){
        if(job==null||job.pair==null)return;
        try{job.pair.save();job.pair=null;remember.setVisible(false);status.setText("Сохранено. Включите доверие и на телефоне для этой пары.");}
        catch(Exception e){status.setText("Не удалось сохранить устройство");}
    }
    <T>T dialog(Flow f,Callable<T> action)throws Exception{
        FutureTask<T> t=new FutureTask<>(()->{if(job!=f||f.closed)throw new IOException();return action.call();});
        SwingUtilities.invokeLater(t);return t.get();
    }
    boolean confirm(Flow f,String title,String detail)throws Exception{
        return dialog(f,()->JOptionPane.showConfirmDialog(this,new Object[]{label(title,18,INK),label(detail,14,FAINT)},"Перелив",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION);
    }
    File destination(Flow f,String name)throws Exception{
        return dialog(f,()->{
            JFileChooser c=new JFileChooser();c.setSelectedFile(new File(name));
            while(c.showSaveDialog(this)==JFileChooser.APPROVE_OPTION){
                File a=c.getSelectedFile();if(!a.exists())return a;
                JOptionPane.showMessageDialog(this,"Файл уже существует. Выберите другое имя.");
            }
            return null;
        });
    }
    void devices(){
        JPanel page=card(WHITE);
        add(page,label("Доверенные устройства",26,INK),0);
        add(page,label("При первом подключении по коду нажмите «Доверять» на ПК и телефоне.",15,FAINT),7);
        add(page,button(listening?"Прекратить ожидание":"Ждать приглашения",listening?LIME:SOFT,INK,this::standby),16);
        add(page,label("Ожидание работает, пока приложение открыто. Для показа ПК потребуется ваше согласие.",14,FAINT),8);
        for(Device d:Net.devices()){
            add(page,label(d.name(),19,INK),20);
            JPanel buttons=row();
            buttons.add(button("Показать мой экран",PURPLE,WHITE,()->begin(new Flow(this,true,false,null,"","",d,null,null))));
            buttons.add(button("Запросить экран",SOFT,INK,()->begin(new Flow(this,false,false,null,"","",d,null,null))));
            buttons.add(button("Забыть",RED,INK,()->{
                try{Files.deleteIfExists(d.file());home(2);}catch(Exception e){status.setText("Ошибка удаления");}
            }));
            add(page,buttons,4);
        }
        JScrollPane sc=new JScrollPane(page);sc.setBorder(new EmptyBorder(10,25,10,25));sc.getVerticalScrollBar().setUnitIncrement(21);
        sc.getViewport().setBackground(BG);sc.setBackground(BG);body.add(sc);
    }
    void standby(){
        if(listening){listening=false;close(listener);home(2);return;}
        try{listener=new DatagramSocket(TRUST);}catch(IOException e){status.setText("Порт ожидания недоступен");return;}
        DatagramSocket sock=listener;listening=true;home(2);
        work(()->{
            try{
                while(!sock.isClosed()){
                    byte[] data=new byte[61];DatagramPacket packet=new DatagramPacket(data,61);sock.receive(packet);
                    if(job!=null||packet.getLength()!=60||!local(packet.getAddress()))continue;
                    byte[] nonce=Arrays.copyOf(data,28);ByteBuffer b=ByteBuffer.wrap(nonce);
                    int kind=b.getInt();long when=b.getLong(),now=System.currentTimeMillis();
                    if((kind!=SEND&&kind!=REQUEST)||when<now-90000||when>now+90000)continue;
                    for(Device dev:Net.devices()){
                        if(when<=seen.getOrDefault(dev.file(),0L)||!MessageDigest.isEqual(Arrays.copyOfRange(data,28,60),dev.tag(1,nonce)))continue;
                        seen.put(dev.file(),when);
                        SwingUtilities.invokeLater(()->{
                            if(job!=null||listener!=sock||sock.isClosed()||!Files.exists(dev.file()))return;
                            setState(NORMAL);toFront();
                            begin(new Flow(this,kind==REQUEST,false,null,"","",dev,nonce,(InetSocketAddress)packet.getSocketAddress()));
                        });
                        break;
                    }
                }
            }catch(Exception ignored){}
            finally{close(sock);SwingUtilities.invokeLater(()->{if(listener==sock){listening=false;if(tab==2&&job==null)home(2);}});}
        });
    }
    public static void main(String[] args){
        FlatLightLaf.setup();UIManager.put("Button.arc",44);UIManager.put("Component.arc",22);
        UIManager.put("TextComponent.arc",22);UIManager.put("Component.focusWidth",1);
        UIManager.put("Component.focusColor",PURPLE);UIManager.put("defaultFont",font(15,false));
        SwingUtilities.invokeLater(App::new);
    }
}
