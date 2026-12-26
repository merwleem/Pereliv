package ru.pereliv.flow;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Only the USB transport (-d). Never run shell commands on Android or change ADB settings. */
final class UsbBridge {
    record Peer(Socket socket,boolean host){}
    static Path find(String selected){
        var paths=new ArrayList<Path>();
        if(!selected.isBlank())paths.add(Path.of(selected));
        for(String env:List.of("ANDROID_HOME","ANDROID_SDK_ROOT")){
            String sdk=System.getenv(env);
            if(sdk!=null)paths.add(Path.of(sdk,"platform-tools","adb.exe"));
        }
        String local=System.getenv("LOCALAPPDATA");
        if(local!=null)paths.add(Path.of(local,"Android","Sdk","platform-tools","adb.exe"));
        for(String entry:System.getenv().getOrDefault("PATH","").split(File.pathSeparator)){
            try{
                Path dir=Path.of(entry.replace("\"",""));
                if(dir.isAbsolute())paths.add(dir.resolve("adb.exe"));
            }catch(InvalidPathException ignored){}
        }
        for(Path path:paths)if(path.isAbsolute()&&path.getFileName().toString().equalsIgnoreCase("adb.exe")&&Files.isRegularFile(path))return path;
        return null;
    }
    static String run(Path exe,String... args)throws IOException{
        var cmd=new ArrayList<String>();cmd.add(exe.toString());cmd.addAll(List.of(args));
        Process process=new ProcessBuilder(cmd).redirectErrorStream(true).start();
        try{
            if(!process.waitFor(12,TimeUnit.SECONDS))throw new IOException("ADB не отвечает. Проверьте отладку по USB.");
            String out=new String(process.getInputStream().readNBytes(4096),StandardCharsets.UTF_8).trim();
            if(process.exitValue()!=0){
                if(out.contains("unauthorized"))throw new IOException("Разрешите отладку на Android и повторите подключение.");
                if(out.contains("more than one"))throw new IOException("Оставьте подключённым одно устройство USB.");
                throw new IOException("ADB не видит устройство. Проверьте кабель, отладку и драйвер USB.");
            }
            return out.substring(out.lastIndexOf('\n')+1).trim();
        }catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IOException("Подключение отменено",ex);}
        finally{process.destroyForcibly();}
    }
    static Peer open(Path exe)throws IOException{
        if(!run(exe,"-d","get-state").equals("device"))throw new IOException("Подтвердите отладку на Android.");
        return forward(exe,"-d");
    }
    static Peer forward(Path exe,String selector)throws IOException{
        String raw=run(exe,selector,"forward","tcp:0","tcp:42782");
        if(!raw.matches("[0-9]{1,5}"))throw new IOException("Обновите Platform-Tools.");
        try{return acceptRole(Integer.parseInt(raw));}
        finally{
            try{run(exe,selector,"forward","--remove","tcp:"+raw);}
            catch(IOException ignored){/* ADB also releases the mapping when the cable is removed. */}
        }
    }
    static Peer acceptRole(int port)throws IOException{
        Socket s=new Socket();
        try{
            s.connect(new InetSocketAddress("127.0.0.1",port),3000);
            s.setSoTimeout(5000);
            var in=new DataInputStream(s.getInputStream());
            if(in.readInt()!=0x46555331)throw new IOException();
            int role=in.readUnsignedByte();
            if(role!=1&&role!=2)throw new IOException();
            return new Peer(s,role==2);
        }catch(IOException e){
            s.close();throw new IOException("На Android нажмите «Подключиться по USB» и оставьте код открытым.",e);
        }
    }
}
