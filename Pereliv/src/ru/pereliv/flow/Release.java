package ru.pereliv.flow;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;

final class Release {
    static final String page="https://github.com/merwleem/Pereliv/releases/latest";
    final String version,filename,digest,url;
    Release(String v,String n,String h){version=v;filename=n;digest=h;url="https://github.com/merwleem/Pereliv/releases/download/v"+v+"/"+n;}
    static InputStream get(String url)throws Exception{
        for(int i=0;i<6;i++){
            URL u=new URL(url);String host=u.getHost();
            if(!u.getProtocol().equals("https")||!(host.equals("github.com")||host.equals("api.github.com")||host.endsWith(".githubusercontent.com")))throw new IOException();
            HttpURLConnection c=(HttpURLConnection)u.openConnection();
            c.setRequestProperty("User-Agent","flowly/2.8.1");c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);c.setReadTimeout(25000);
            int code=c.getResponseCode();
            if(code==200)return c.getInputStream();
            if(code<300||code>=400){c.disconnect();throw new IOException("GitHub "+code);}
            url=new URL(u,c.getHeaderField("Location")).toString();c.disconnect();
        }
        throw new IOException();
    }
    static String field(String data,String key)throws IOException{
        Matcher m=Pattern.compile("\""+key+"\"\\s*:\\s*\"([^\"]+)\"").matcher(data);
        if(!m.find())throw new IOException();return m.group(1);
    }
    static Release latest(boolean pc)throws Exception{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(InputStream s=get("https://api.github.com/repos/merwleem/Pereliv/releases/latest")){
            copy(s,buf,2097152);
        }
        return parse(buf.toString("UTF-8"),pc);
    }
    static Release parse(String json,boolean pc)throws IOException{
        String tag=field(json,"tag_name");
        if(!tag.matches("v[0-9]{1,5}([.][0-9]{1,5}){1,2}"))return null;
        String v=tag.substring(1);String[] a=v.split("[.]");int[] base={2,8,1};
        for(int i=0;i<3;i++){int n=i<a.length?Integer.parseInt(a[i]):0;if(n>base[i])break;if(n<base[i]||i==2)return null;}
        String file="flowly-"+v+(pc?"-Windows-x64-Setup.exe":".apk");
        Matcher m=Pattern.compile("\"name\"\\s*:\\s*\""+Pattern.quote(file)+"\"").matcher(json);
        if(!m.find())return null;
        String asset=json.substring(m.end(),json.indexOf("\"browser_download_url\"",m.end()));
        String h=field(asset,"digest");
        if(!h.matches("sha256:[a-f0-9]{64}"))throw new IOException();
        return new Release(v,file,h.substring(7));
    }
    static void copy(InputStream s,OutputStream out,int limit)throws IOException{
        byte[] b=new byte[65536];int n;while((n=s.read(b))!=-1){if((limit-=n)<0)throw new IOException();out.write(b,0,n);}
    }
    void download(File file)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try{
            try(InputStream s=get(url);OutputStream out=new DigestOutputStream(new FileOutputStream(file),md)){copy(s,out,300000000);}
            if(!digest.equals(String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,md.digest()))))throw new IOException();
        }catch(Exception e){file.delete();throw e;}
    }
}
