package ru.pereliv.flow;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.util.ArrayList;
import static ru.pereliv.flow.App.*;

public final class Setup {
    final JFrame window=new JFrame("flowly  ·  2.14.1");
    final JPanel root=new JPanel(new BorderLayout(0,12));
    final Path dest;
    final boolean uninstall;
    boolean busy;
    Setup(Path path,boolean remove){
        dest=path;uninstall=remove;
        window.setIconImage(new ImageIcon("mark.png").getImage());
        window.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        window.addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent e){if(!busy)System.exit(1);}});
        window.setContentPane(root);root.setBackground(BG);pad(root,20,22);
        window.setResizable(false);window.setSize(582,596);
        window.setLocationRelativeTo(null);screen(0);window.setVisible(true);
    }
    void screen(int step){
        root.removeAll();busy=step==1;
        MotionPane pane=new MotionPane();pane.setOpaque(false);root.add(pane);
        JPanel box=card(surface);pane.add(box);
        JLabel brand=label("  flowly    /    2.14.1",16,INK);
        brand.setIcon(bunnyIcon(36));App.add(box,brand,0);
        JPanel art=card(SOFT);pad(art,0,0);
        Artwork picture=new Artwork(step==1);
        picture.setPreferredSize(new Dimension(446,167));App.add(art,picture,0);App.add(box,art,14);
        String title=uninstall?"Удалить flowly?":switch(step){case 0->"Один экран на двоих";case 1->"Устанавливаем flowly";case 2->"Всё готово";default->"Не удалось установить";};
        App.add(box,label(title,27,INK),18);
        String sub=uninstall?"Приложение, ярлыки и доверенные пары будут удалены.":switch(step){
            case 0->"Показывайте экран и делитесь файлами по Wi-Fi.";
            case 1->"Копируем файлы приложения и компоненты видео.";
            case 2->"Откройте flowly на втором устройстве в одной сети.";
            default->"Закройте flowly и проверьте свободное место.";
        };
        App.add(box,label(sub,15,FAINT),7);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,8,2));actions.setOpaque(false);
        if(step==1){
            JProgressBar progress=new JProgressBar(0,100);progress.setForeground(PURPLE);progress.setBackground(SOFT);
            progress.setPreferredSize(new Dimension(400,12));App.add(box,progress,21);
            JLabel percent=label("0 %",14,FAINT);actions.add(percent);
            new Thread(()->{
                try{copy(progress,percent);SwingUtilities.invokeLater(()->screen(2));}
                catch(Exception e){SwingUtilities.invokeLater(()->screen(3));}
            },"Install").start();
        }else if(step==2){
            App.add(box,button("Установить драйвер второго монитора",SOFT,INK,()->Driver.offer(window)),12);
            App.add(box,label("По желанию · потребуется разрешение Windows",13,FAINT),4);
            actions.add(button("Закрыть",SOFT,INK,()->System.exit(0)));
            actions.add(button("Открыть flowly",PURPLE,onPrimary,()->System.exit(2)));
        }else{
            JLabel path=label(dest.toString(),13,FAINT);path.setToolTipText(dest.toString());App.add(box,path,14);
            if(!uninstall)App.add(box,label("Перед обновлением закройте запущенную версию.",13,FAINT),6);
            actions.add(button("Отмена",SOFT,INK,()->System.exit(1)));
            actions.add(button(uninstall?"Удалить":step==3?"Повторить":"Установить",uninstall?RED:PURPLE,uninstall?INK:onPrimary,()->{
                if(uninstall)System.exit(0);else screen(1);
            }));
        }
        root.add(actions,BorderLayout.SOUTH);pane.enter(1);root.revalidate();root.repaint();
    }
    void copy(JProgressBar progress,JLabel label)throws Exception{
        Path source=Path.of("").toAbsolutePath();
        Files.createDirectories(dest);
        Path staging=Files.createTempDirectory(dest,".install-");
        Path backup=staging.resolve("old"),next=staging.resolve("new");
        ArrayList<Path> replaced=new ArrayList<>(),created=new ArrayList<>();
        boolean clean=true;
        try{
            java.util.List<Path> list;
            try(var walk=Files.walk(source)){list=walk.filter(Files::isRegularFile).toList();}
            long total=0,done=0;for(Path p:list)total+=Files.size(p);
            for(Path p:list){
                Path rel=source.relativize(p),out=next.resolve(rel);
                Files.createDirectories(out.getParent());Files.copy(p,out);
                done+=Files.size(p);int pct=(int)(done*95/Math.max(1,total));
                SwingUtilities.invokeLater(()->{progress.setValue(pct);label.setText(pct+" %");});
            }
            for(Path p:list){
                Path rel=source.relativize(p),out=dest.resolve(rel);
                Files.createDirectories(out.getParent());
                if(Files.exists(out)){
                    if(!Files.isRegularFile(out))throw new IOException();
                    Files.createDirectories(backup.resolve(rel).getParent());
                    Files.move(out,backup.resolve(rel));replaced.add(rel);
                }
                Files.move(next.resolve(rel),out);created.add(rel);
            }
            SwingUtilities.invokeLater(()->{progress.setValue(100);label.setText("100 %");});
        }catch(Exception e){
            clean=false;
            for(Path file:created)Files.deleteIfExists(dest.resolve(file));
            for(Path file:replaced)Files.move(backup.resolve(file),dest.resolve(file));
            clean=true;throw e;
        }finally{
            if(clean)try(var files=Files.walk(staging)){
                for(Path p:files.sorted(java.util.Comparator.reverseOrder()).toList())Files.deleteIfExists(p);
            }catch(IOException ignored){}
        }
    }
    public static void main(String[] args){
        System.setProperty("flatlaf.useWindowDecorations","true");
        App.appearance();UIManager.put("ProgressBar.arc",22);
        SwingUtilities.invokeLater(()->{try{new Setup(Path.of(args[0]),args.length>1);}catch(Throwable e){System.exit(4);}});
    }
}
