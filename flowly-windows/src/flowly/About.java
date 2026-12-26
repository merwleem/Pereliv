package ru.pereliv.flow;

import java.awt.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import javax.swing.*;
import java.util.LinkedHashMap;

final class About {
    private static String content(String path){
        try{return new String(Files.readAllBytes(Path.of(path)),StandardCharsets.UTF_8);}
        catch(Exception e){return "Документ недоступен. Переустановите flowly.\n"+path;}
    }
    static void show(App app){
        JDialog dialog=new JDialog(app,"О программе",true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JPanel box=App.card(App.surface);dialog.setContentPane(box);
        App.add(box,App.label("flowly 2.12.2  ·  Windows x64",25,App.INK),0);
        App.add(box,App.label("Разработчик — merwleem",15,App.FAINT),6);
        LinkedHashMap<String,String> pages=new LinkedHashMap<>();
        pages.put("Обзор и исходники","legal/components.txt");
        pages.put("Сертификаты драйвера и подписи","legal/driver-certificates.txt");
        pages.put("Virtual Display Driver · MIT","legal/VDD-LICENSE.txt");
        pages.put("Bouncy Castle","BouncyCastle-LICENSE.txt");
        pages.put("FlatLaf и JNA · Apache 2.0","Apache-2.0");
        pages.put("JNA · LGPL 2.1","LGPL-2.1");
        pages.put("JNA и FlatLaf · уведомления","legal/notices.txt");
        pages.put("FFmpeg · GPL 3","GPL-3");
        pages.put("ImageIO FFmpeg","ImageIO-license.txt");
        pages.put("OpenJDK · GPL 2 с Classpath Exception","runtime/legal/java.base/LICENSE");
        pages.put("NSIS и компоненты установщика","legal/NSIS.txt");
        pages.put("MinGW-w64","legal/MinGW.txt");
        JComboBox<String> list=new JComboBox<>(pages.keySet().toArray(String[]::new));App.add(box,list,14);
        JTextArea text=new JTextArea(14,48);
        text.setEditable(false);text.setLineWrap(true);text.setWrapStyleWord(true);text.setFont(App.font(14,false));
        text.setMargin(new Insets(14,14,14,14));text.setForeground(App.INK);text.setBackground(App.SOFT);
        Runnable update=()->{
            String file=pages.get(list.getSelectedItem());
            String value=content(file);
            if(file.endsWith("driver-certificates.txt"))value="Установщик flowly и его вспомогательная программа не подписаны Authenticode. Ниже приведены сертификаты подписанного каталога Virtual Display Driver. Это отдельный компонент Windows.\n\n"+value+"\n\nСертификат APK flowly 2.12 · SHA-256\n"+content("legal/android.sha256");
            text.setText(value);text.setCaretPosition(0);
        };
        list.addActionListener(e->update.run());update.run();
        App.add(box,new JScrollPane(text),12);
        JPanel links=App.row();
        links.add(App.button("Документы",App.SOFT,App.INK,()->open(app,"legal")));
        links.add(App.button("Лицензии Java",App.SOFT,App.INK,()->open(app,"runtime/legal")));
        links.add(App.button("Готово",App.PURPLE,App.onPrimary,dialog::dispose));
        App.add(box,links,14);
        dialog.pack();dialog.setLocationRelativeTo(app);dialog.setVisible(true);
    }
    static void open(App app,String folder){
        try{Desktop.getDesktop().open(Path.of(folder).toAbsolutePath().toFile());}
        catch(Exception e){JOptionPane.showMessageDialog(app,"Папка документов недоступна.");}
    }
}
