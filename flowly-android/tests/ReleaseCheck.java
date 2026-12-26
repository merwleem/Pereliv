package ru.merwleem.flowly;
public class ReleaseCheck {
    static String item(String v,String suffix,boolean preview){
        return "{\"tag_name\":\"v"+v+"\",\"draft\":false,\"prerelease\":"+preview+
            ",\"assets\":[{\"digest\":\"sha256:"+"a".repeat(64)+"\",\"browser_download_url\":\"https://github.com\",\"name\":\"flowly-"+v+suffix+"\"}],\"body\":\"{hello}\"}";
    }
    public static void main(String[] args)throws Exception{
        String exe="-Windows-x64-Setup.exe";
        String json="["+item("2.16","-stable.apk",false)+","+item("3.0","-stable.apk",true)+","+item("2.16.2",exe,false)+","+item("2.16.1",exe,false)+"]";
        if(!"2.16.2".equals(Release.parse(json,true).version)||!"2.16".equals(Release.parse(json,false).version))throw new AssertionError();
        if(Release.parse(item("2.13","-stable.apk",false),false)!=null)throw new AssertionError();
        if(Release.parse(item("2.16","-unsigned.apk",false),false)!=null)throw new AssertionError();
        if(Release.parse(item("2.16",".apk",false),false)!=null)throw new AssertionError("Wrong Android package");
        if(Release.parse(item("2.15","-stable.apk",false),false)!=null)throw new AssertionError("Same version");
        System.out.println("Release selection OK");
    }
}
