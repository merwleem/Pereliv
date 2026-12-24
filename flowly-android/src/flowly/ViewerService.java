package ru.merwleem.flowly;

import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;

public final class ViewerService extends Service {
    static final String CHANNEL="watch";
    private static volatile ViewerService instance;
    private static final int NOTICE=320;
    private Session owner;
    static void channels(Context c){
        NotificationManager m=c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(CHANNEL,"Просмотр экрана",NotificationManager.IMPORTANCE_LOW));
        m.createNotificationChannel(new NotificationChannel("listen","Ожидание устройств",NotificationManager.IMPORTANCE_LOW));
        m.createNotificationChannel(new NotificationChannel("invite","Приглашения на просмотр",NotificationManager.IMPORTANCE_HIGH));
        m.createNotificationChannel(new NotificationChannel("show_screen","Показ экрана",NotificationManager.IMPORTANCE_LOW));
    }
    static String blocked(Context c){
        NotificationManager m=c.getSystemService(NotificationManager.class);
        if(!m.areNotificationsEnabled())return "";
        for(String id:new String[]{"invite","listen",CHANNEL,"show_screen"}){
            NotificationChannel ch=m.getNotificationChannel(id);
            if(ch!=null&&ch.getImportance()==NotificationManager.IMPORTANCE_NONE)return id;
        }
        return null;
    }
    static void settings(Activity a,String id){
        Intent i=new Intent(id==null||id.isEmpty()?Settings.ACTION_APP_NOTIFICATION_SETTINGS:Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName());
        if(id!=null&&!id.isEmpty())i.putExtra(Settings.EXTRA_CHANNEL_ID,id);
        try{a.startActivity(i);}catch(RuntimeException ignored){}
    }
    static void keep(Session s){
        if(s==null||s.closed||s.host||Session.active!=s)return;
        if(instance!=null&&instance.owner==s){instance.publish(s);return;}
        try{s.app.startForegroundService(new Intent(s.app,ViewerService.class).putExtra("id",s.id));}
        catch(RuntimeException ignored){}
    }
    static void stop(Session s){
        if(instance!=null&&instance.owner==s){instance.stopForeground(STOP_FOREGROUND_REMOVE);instance.stopSelf();}
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        Session s=Session.active;
        if(intent==null||s==null||s.host||s.closed||s.id!=intent.getLongExtra("id",~s.id)){
            if(owner==null||owner.closed)stopSelf(startId);
            return START_NOT_STICKY;
        }
        if("disconnect".equals(intent.getAction())){
            s.end(Session.ENDED,Link.END);stopSelf(startId);return START_NOT_STICKY;
        }
        instance=this;owner=s;channels(this);publish(s);
        return START_NOT_STICKY;
    }
    private void publish(Session s){
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        Intent view=s.monitor?MonitorActivity.intent(s):new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open=PendingIntent.getActivity(this,41,view,flags);
        PendingIntent stop=PendingIntent.getService(this,42,new Intent(this,ViewerService.class).setAction("disconnect").putExtra("id",s.id),flags);
        Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_cast)
            .setContentTitle(s.monitor?"Беспроводной монитор":"flowly · Просмотр")
            .setContentText((s.peer.isEmpty()?"":s.peer+" · ")+"Нажмите, чтобы вернуться")
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open).setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Отключиться",stop).build());
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        startForeground(NOTICE,b.build());
    }
    @Override public void onDestroy(){if(instance==this)instance=null;super.onDestroy();}
}
