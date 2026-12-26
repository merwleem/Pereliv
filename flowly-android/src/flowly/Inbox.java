package ru.merwleem.flowly;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.concurrent.ConcurrentHashMap;

/** Only explicitly received files have a readable URI, valid while the card is open. */
public final class Inbox extends ContentProvider {
    static final ConcurrentHashMap<Uri,File> items=new ConcurrentHashMap<>();
    static File dir(Context c){return new File(c.getCacheDir(),"incoming");}
    @Override public boolean onCreate(){
        File[] old=dir(getContext()).listFiles();
        if(old!=null)for(File f:old)f.delete();
        return true;
    }
    static Uri create(Context c,String name)throws IOException{
        File folder=dir(c);folder.mkdirs();
        File file=File.createTempFile("in-",name.endsWith(".apk")?".apk":".tmp",folder);
        Uri uri=new Uri.Builder().scheme("content").authority(c.getPackageName()+".inbox").appendPath(Drop.token()).appendPath(name).build();
        items.put(uri,file);return uri;
    }
    static void discard(Uri u){
        if(u==null)return;
        File f=items.remove(u);if(f!=null)f.delete();
    }
    @Override public String getType(Uri u){return items.containsKey(u)?MediaFile.type(u.getLastPathSegment()):null;}
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        File f=items.get(u);
        if(f==null||!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u,String[] cols,String sel,String[] args,String order){
        File f=items.get(u);if(f==null)return null;
        if(cols==null)cols=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(cols);
        MatrixCursor.RowBuilder row=c.newRow();
        for(String col:cols)row.add(OpenableColumns.SIZE.equals(col)?Long.valueOf(f.length()):OpenableColumns.DISPLAY_NAME.equals(col)?u.getLastPathSegment():null);
        return c;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String sel,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String sel,String[] args){throw new UnsupportedOperationException();}
}
