package ru.pereliv.flow;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;

final class Release {
    static final String page="https://github.com/merwleem/flowly/releases/latest";
    final String version,filename,digest,url;
    Release(String v,String n,String h){version=v;filename=n;digest=h;url="https://github.com/merwleem/flowly/releases/download/v"+v+"/"+n;}
    static InputStream get(String url)throws Exception{
        for(int i=0;i<6;i++){
            URL u=new URL(url);String host=u.getHost();
            if(!u.getProtocol().equals("https")||!(host.equals("github.com")||host.equals("api.github.com")||host.endsWith(".githubusercontent.com")))throw new IOException();
            HttpURLConnection c=(HttpURLConnection)u.openConnection();
            c.setRequestProperty("User-Agent","flowly/2.14.1");c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);c.setConnectTimeout(10000);c.setReadTimeout(25000);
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
        Exception failure=null;
        for(String url:new String[]{"https://api.github.com/repos/merwleem/flowly/releases?per_page=50",
                page+"/download/flowly-updates.json"}){
            ByteArrayOutputStream buf=new ByteArrayOutputStream();
            try(InputStream s=get(url)){
                copy(s,buf,8388608);
                String response=buf.toString("UTF-8").trim();
                if(!response.startsWith("[")||!response.endsWith("]"))throw new IOException("Invalid release list");
                return parse(response,pc);
            }catch(Exception e){failure=e;}
        }
        throw new IOException("Cannot check GitHub",failure);
    }
    // Split only top-level objects, respecting quoted strings in release notes.
    static java.util.List<String> objects(String json)throws IOException{
        java.util.List<String> list=new java.util.ArrayList<>();
        boolean quoted=false;int depth=0,start=0;
        for(int i=0;i<json.length();i++){
            char c=json.charAt(i);
            if(quoted&&c=='\\'){i++;continue;}
            if(c=='"'){quoted=!quoted;continue;}
            if(quoted)continue;
            if(c=='{'&&depth++==0)start=i;
            if(c=='}'&&--depth==0)list.add(json.substring(start,i+1));
        }
        if(quoted||depth!=0)throw new IOException("Incomplete GitHub response");
        return list;
    }
    static long number(String version){
        long n=0;String[] parts=version.split("[.]");
        for(int i=0;i<3;i++)n=n*100000+(i<parts.length?Integer.parseInt(parts[i]):0);
        return n;
    }
    static Release parse(String json,boolean pc)throws IOException{
        long best=number("2.14.1");Release found=null;
        Pattern preview=Pattern.compile("\"(?:draft|prerelease)\"\\s*:\\s*true");
        Pattern assets=Pattern.compile("\"assets\"\\s*:\\s*\\[");
        for(String item:objects(json)){
            if(preview.matcher(item).find())continue;
            String tag=field(item,"tag_name");
            if(!tag.matches("v[0-9]{1,5}([.][0-9]{1,5}){1,2}"))continue;
            String v=tag.substring(1);if(number(v)<=best)continue;
            String file="flowly-"+v+(pc?"-Windows-x64-Setup.exe":"-stable.apk");
            Matcher m=assets.matcher(item);if(!m.find())continue;
            for(String asset:objects(item.substring(m.end(),item.length()-1))){
                if(!asset.contains("\"browser_download_url\"")||!file.equals(field(asset,"name")))continue;
                String h=field(asset,"digest");
                if(!h.matches("sha256:[a-f0-9]{64}"))throw new IOException("Missing checksum");
                found=new Release(v,file,h.substring(7));best=number(v);break;
            }
        }
        return found;
    }
    static void copy(InputStream s,OutputStream out,int limit)throws IOException{
        byte[] b=new byte[65536];int n;while((n=s.read(b))!=-1){if((limit-=n)<0)throw new IOException();out.write(b,0,n);}
    }
    boolean verified(File file)throws Exception{
        if(!file.isFile())return false;
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new DigestInputStream(new FileInputStream(file),md)){
            byte[] buf=new byte[65536];while(in.read(buf)!=-1){}
        }
        return digest.equals(String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,md.digest())));
    }
    void download(File file)throws Exception{
        if(verified(file))return;
        for(int i=0;;i++){
            try{fetch(file);return;}catch(IOException e){if(i>=1)throw e;Thread.sleep(1200);}
        }
    }
    private void fetch(File file)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try{
            try(InputStream s=get(url);OutputStream out=new DigestOutputStream(new FileOutputStream(file),md)){copy(s,out,300000000);}
            if(!digest.equals(String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,md.digest()))))throw new IOException();
        }catch(Exception e){file.delete();throw e;}
    }
}
