package ru.pereliv.flow;

import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.Shell32;
import com.sun.jna.platform.win32.ShellAPI;
import com.sun.jna.ptr.IntByReference;
import java.awt.Component;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.swing.*;

final class Driver {
    private static boolean busy;
    static void offer(Component parent){
        if(busy)return;
        if(JOptionPane.showConfirmDialog(parent,
            "Virtual Display Driver 26.12.3 добавит виртуальный экран в Windows.\n"+
            "Драйвер доступен всем приложениям и останется после удаления flowly.\n"+
            "Windows запросит права администратора только для этого шага.\n\nУстановить драйвер?",
            "Второй монитор",JOptionPane.OK_CANCEL_OPTION,JOptionPane.QUESTION_MESSAGE)!=JOptionPane.OK_OPTION)return;
        busy=true;
        Net.work(()->{
            String result;
            try{result=install();}
            catch(Exception|LinkageError e){result="Не удалось открыть установщик. Переустановите flowly или установите драйвер с сайта проекта.";}
            final String message=result;
            SwingUtilities.invokeLater(()->{
                busy=false;
                if(parent.isDisplayable())JOptionPane.showMessageDialog(parent,message,"Второй монитор",JOptionPane.INFORMATION_MESSAGE);
            });
        });
    }
    private static String install()throws Exception{
        Path helper=Path.of("flowly-display.exe").toAbsolutePath();
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(helper));
        if(!HexFormat.of().formatHex(digest).equals(DriverDigest.SHA256))return "Установщик драйвера изменён. Установите flowly заново.";
        ShellAPI.SHELLEXECUTEINFO info=new ShellAPI.SHELLEXECUTEINFO();
        info.cbSize=info.size();info.lpVerb="runas";info.lpFile=helper.toString();
        info.fMask=0x40;info.nShow=1;
        if(!Shell32.INSTANCE.ShellExecuteEx(info)||info.hProcess==null)return "Установка отменена или недоступна.";
        try{
            IntByReference status=new IntByReference();
            if(Kernel32.INSTANCE.WaitForSingleObject(info.hProcess,-1)!=0||
               !Kernel32.INSTANCE.GetExitCodeProcess(info.hProcess,status))return "Проверьте состояние драйвера в диспетчере устройств.";
            return switch(status.getValue()){
                case 0 -> "Драйвер установлен. Выберите «Расширить» в параметрах дисплея Windows.";
                case 2 -> "Для завершения установки перезагрузите компьютер.";
                case 3 -> "Windows уже выбрала подходящий драйвер. Проверьте параметры дисплея.";
                case 10 -> "Установщик уже открыт.";
                default -> "Не удалось установить драйвер. Код "+status.getValue()+".\nОткройте настройки flowly и перейдите на сайт драйвера.";
            };
        }finally{Kernel32.INSTANCE.CloseHandle(info.hProcess);}
    }
}
