package ru.merwleem.flowly;

import android.content.*;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.util.Locale;

final class MediaFile {
    static final String APK="application/vnd.android.package-archive";
    static String type(String name){
        String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        if("apk".equals(ext))return APK;
        String t=MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        if(t!=null)return t;
        switch(ext){
            case "mkv":return "video/x-matroska";
            case "m4a":return "audio/mp4";
            case "opus":return "audio/opus";
            case "avif":return "image/avif";
            default:return "application/octet-stream";
        }
    }
    static Bitmap thumbnail(Context c,Uri uri,boolean video)throws Exception{
        if(Build.VERSION.SDK_INT>=29){
            try{
                Bitmap result=c.getContentResolver().loadThumbnail(uri,new android.util.Size(512,512),null);
                if(result!=null)return result;
            }catch(Exception ignored){}
        }
        return poster(c,uri,video,720);
    }
    static Bitmap poster(Context c,Uri uri,boolean video,int max)throws Exception{
        if(video){
            MediaMetadataRetriever r=new MediaMetadataRetriever();
            try{
                r.setDataSource(c,uri);
                int w=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                int h=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                if(w<=0||h<=0||w>16384||h>16384)return null;
                if(Build.VERSION.SDK_INT>=27){
                    float ratio=Math.min(1f,(float)max/Math.max(w,h));
                    return r.getScaledFrameAtTime(-1,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,Math.max(1,Math.round(w*ratio)),Math.max(1,Math.round(h*ratio)));
                }
                if((long)w*h>9000000)return null;
                return r.getFrameAtTime();
            }finally{r.release();}
        }
        ContentResolver resolver=c.getContentResolver();
        if(Build.VERSION.SDK_INT>=28){
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri),(decoder,info,src)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                float ratio=Math.min(1f,(float)max/Math.max(w,h));
                decoder.setTargetSize(Math.max(1,Math.round(w*ratio)),Math.max(1,Math.round(h*ratio)));
            });
        }
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try(InputStream in=resolver.openInputStream(uri)){BitmapFactory.decodeStream(in,null,opts);}
        if(opts.outWidth<1||opts.outHeight<1)return null;
        opts.inJustDecodeBounds=false;
        opts.inSampleSize=1;
        while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>max)opts.inSampleSize*=2;
        try(InputStream in=resolver.openInputStream(uri)){return BitmapFactory.decodeStream(in,null,opts);}
    }
}
