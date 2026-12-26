package ru.merwleem.flowly;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;

/** A private, view-only window for one authenticated invitation. */
public final class MonitorActivity extends Activity implements SurfaceHolder.Callback {
    static final String EXTRA="monitor_session";
    private Session session;
    private FrameLayout stage;
    private SurfaceView video;
    private ImageView image;
    void picture(Bitmap frame){
        if(!valid()||image==null)return;
        image.setImageBitmap(frame);session.painted();
    }
    private TextView status;
    private boolean resumed,started;
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    static Intent intent(Session s){
        return new Intent(s.app,MonitorActivity.class).putExtra(EXTRA,s.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }
    private boolean valid(){
        return session!=null&&session==Session.active&&!session.closed&&session.monitor&&session.joined&&
            !session.host&&session.id==getIntent().getLongExtra(EXTRA,~session.id)&&
            Trusted.monitor(session.app,session.trusted);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        session=Session.active;
        if(!valid()||session.window!=null){session=null;finish();return;}
        session.window=this;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true);}
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
        stage=new FrameLayout(this);stage.setBackgroundColor(Color.BLACK);
        video=new SurfaceView(this);video.setSecure(true);video.getHolder().addCallback(this);
        stage.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        stage.addView(image,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->fit());
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER);
        box.addView(new Art(this,Art.PULSE,0xffd0f68b),new LinearLayout.LayoutParams(dp(84),dp(84)));
        status=new TextView(this);status.setTextSize(20);status.setTextColor(Color.WHITE);
        status.setGravity(Gravity.CENTER);status.setPadding(dp(20),dp(16),dp(20),dp(12));
        status.setText("Беспроводной монитор\nОжидаем разрешение на показ");
        box.addView(status);
        stage.addView(box,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
        FrameLayout close=new FrameLayout(this);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xe83e344d);bg.setCornerRadius(dp(26));close.setBackground(bg);
        close.addView(new Art(this,Art.CLOSE,Color.WHITE),new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER));
        close.setContentDescription("Завершить просмотр");close.setOnClickListener(v->stopViewing());
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(52),dp(52),Gravity.TOP|Gravity.END);
        lp.topMargin=dp(24);lp.rightMargin=dp(16);stage.addView(close,lp);
        setContentView(stage);
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,()->moveTaskToBack(true));
    }
    private void ready(){
        if(!resumed||started||!valid()||session.surface==null||!session.surface.isValid())return;
        started=true;ViewerService.keep(session);session.foreground.countDown();
    }
    void fit(){
        if(stage==null||!valid()||session.width<=0||session.height<=0||stage.getWidth()==0||stage.getHeight()==0)return;
        float scale=Math.min(stage.getWidth()/(float)session.width,stage.getHeight()/(float)session.height);
        int w=Math.round(scale*session.width),h=Math.round(scale*session.height);
        FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)video.getLayoutParams();
        if(p.width!=w||p.height!=h){p.width=w;p.height=h;video.setLayoutParams(p);}
        if(session.awaitingPicture)status.setText("Получаем изображение с ПК…");
        ((View)status.getParent()).setVisibility(session.awaitingPicture?View.VISIBLE:View.GONE);
    }
    @Override public void surfaceCreated(SurfaceHolder holder){
        if(valid()){session.attach(holder.getSurface());if(Build.VERSION.SDK_INT>=30&&session.extended)try{holder.getSurface().setFrameRate(120f,Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);}catch(RuntimeException ignored){}ready();}
    }
    @Override public void surfaceChanged(SurfaceHolder h,int f,int w,int height){surfaceCreated(h);}
    @Override public void surfaceDestroyed(SurfaceHolder h){
        if(session!=null&&session.window==this){session.detach(h.getSurface());}
    }
    @Override public void onResume(){
        super.onResume();resumed=true;
        if(!valid()){finish();return;}
        ready();fit();
    }
    @Override public void onPause(){resumed=false;super.onPause();}

    @Override public void onBackPressed(){moveTaskToBack(true);}
    private void stopViewing(){
        if(session!=null&&session.window==this&&!session.closed)session.end(Session.ENDED,Link.END);
        if(!isFinishing())finish();
    }
    @Override public void onDestroy(){
        if(session!=null&&session.window==this){
            session.window=null;session.detach(video.getHolder().getSurface());
        }
        super.onDestroy();
    }
}
