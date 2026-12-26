package ru.merwleem.flowly;
public class ReleaseCheck {
    static String item(String v,String suffix,boolean preview){
        return "{\"tag_name\":\"v"+v+"\",\"draft\":false,\"prerelease\":"+preview+
            ",\"assets\":[{\"digest\":\"sha256:"+"a".repeat(64)+"\",\"browser_download_url\":\"https://github.com\",\"name\":\"flowly-"+v+suffix+"\"}],\"body\":\"{hello}\"}";
    }
    public static void main(String[] args)throws Exception{
        String exe="-Windows-x64-Setup.exe";
        String json="["+item("2.14",".apk",false)+","+item("3.0",".apk",true)+","+item("2.14.2",exe,false)+","+item("2.14.1",exe,false)+"]";
        if(!"2.14.2".equals(Release.parse(json,true).version)||!"2.14".equals(Release.parse(json,false).version))throw new AssertionError();
        if(Release.parse(item("2.13",".apk",false),false)!=null)throw new AssertionError();
        if(Release.parse(item("2.14","-unsigned.apk",false),false)!=null)throw new AssertionError();
        System.out.println("Release selection OK");
    }
}
