package ru.merwleem.flowly;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.projection.*;
import android.os.*;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.view.animation.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.Locale;
import static ru.merwleem.flowly.Session.Phase.*;

public final class MainActivity extends Activity implements Session.Ui {
    private static final int MATCH=-1, WRAP=-2, CAPTURE=51;
    private static final int HOME=0, ENTRY=1, GUIDE=2, SETTINGS=3, HISTORY=4;
    private static final String[] THEMES={"Как в системе","Светлая","Тёмная"};
    private static final String[] QUALITY={"Лёгкое · до 960 пикселей","Обычное · до 1280 пикселей","Чёткое · до 1920 пикселей"};
    private static final String[] RATES={"60 кадров/с · Плавно","30 кадров/с · Баланс","20 кадров/с · Экономия"};
    private static final String[] ORIENTATION={"Как в системе","По ориентации видео","Всегда горизонтально"};
    private LinearLayout navigation;
    private View floating;
    private Colors colors;
    private int chosenPalette=-1;
    private ScrollView pageScroll;
    private int lastScreen=-1;
    private String toggled;
    private boolean entering;
    private boolean driving,wheelUsed,manualRotation,inputSeen;
    private int page,previous;
    private int bg,ink,muted,primary,onPrimary,tonal,onTonal,soft,accent,green,onGreen,error,redBox;
    private int topInset,bottomInset,leftInset,rightInset;
    private int overlay,overlayText,overlayChip,overlayPanel;
    private boolean dark,wide,manual,full,initialFocus,asked;
    private int quality=1;
    private long consentId,permissionSession;
    private boolean permissionControl;
    private FrameLayout soundControl;
    private String digits="",address="";
    private float dp;
    private FrameLayout root,watch;
    private LinearLayout left,right,controls,topWatch;
    private TextView clock,pinError,resolution;
    private Art.Pin pin;
    private EditText ip;
    private FrameLayout display;
    private ImageView still;
    private TextView pictureStatus;
    void picture(Session s,Bitmap frame){
        if(Session.active!=s||watch==null||still==null)return;
        if(still.getDrawable()==null){
            still.setBackgroundColor(Color.BLACK);
            still.setImageAlpha(255);
        }
        still.setImageBitmap(frame);
        s.painted();
    }
    private SharedPreferences prefs;
    private static final int DEVICES=6,MONITOR=7;
    private String monitorKey="";
    boolean expecting(String key){return page==MONITOR&&monitorKey.equals(key);}
    private boolean resumed;
    boolean availableForInvite(){return drop==null&&!isFinishing();}
    boolean readyToWatch(){return resumed&&hasWindowFocus()&&getSystemService(PowerManager.class).isInteractive()&&!getSystemService(KeyguardManager.class).isKeyguardLocked();}
    void standbyChanged(){if(Session.active==null&&(page==DEVICES||page==HOME||page==MONITOR))redraw();}
    private void unlockViewer(){
        Session s=Session.active;
        if(s!=null&&s.host&&s.phase==ASK&&!s.trusted.isEmpty()&&!s.launching&&!s.closed&&readyToWatch()){
            if(Trusted.name(this,s.trusted).isEmpty()){s.end("Доверие отозвано.",Link.DENY);return;}
            s.launching=true;
            Standby.clear(s);
            consent(s,false);
            return;
        }
        if(s!=null&&!s.monitor&&!s.host&&s.joined&&!s.trusted.isEmpty()&&s.phase==CHECK&&readyToWatch())s.foreground.countDown();
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);if(focus)unlockViewer();
    }
    @Override protected void onPause(){resumed=false;super.onPause();}

    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable tick=new Runnable(){
        public void run(){
            Session s=Session.active;
            unlockViewer();
            if(clock!=null&&s!=null){
                long now=SystemClock.elapsedRealtime();
                if(s.phase==OFFER){
                    long left=Math.max(0,(s.expiry-now+999)/1000);
                    clock.setText("Код действует ещё "+time(left));
                }else if(s.phase==LIVE||s.phase==WATCH){
                    clock.setText(time((now-s.liveAt)/1000));
                    updateStats(s,now);
                }
            }
            handler.postDelayed(this,500);
        }
    };
    private static String time(long seconds){
        long n=Math.max(0,seconds);
        return (n>=3600?String.format(Locale.US,"%d:",n/3600):"")+String.format(Locale.US,"%02d:%02d",(n/60)%60,n%60);
    }

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("prefs",MODE_PRIVATE);
        ViewerService.channels(this);
        quality=prefs.getInt("quality",1);
        asked=prefs.getBoolean("asked",false);
        if(state!=null){consentId=state.getLong("consent");medium=state.getInt("medium");action=state.getInt("action");}
        Session.ui=this;
        root=new FrameLayout(this);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                topInset=bars.top;bottomInset=bars.bottom;leftInset=bars.left;rightInset=bars.right;
                inset();return insets;
            });
        }
        setContentView(root);
        if(Build.VERSION.SDK_INT>=33){
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        }
        redraw();handler.post(tick);welcome(state==null);
    }
    private void inset(){
        if(root!=null)root.setPadding(full?0:leftInset,full?0:topInset,full?0:rightInset,full?0:bottomInset);
    }
    @Override public void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putLong("consent",consentId);out.putInt("medium",medium);out.putInt("action",action);
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        colors=null;
        if(watch!=null){
            colors();
            if(Session.active!=null)controlBar(Session.active);
            root.post(this::fitVideo);return;
        }
        redraw();
    }
    @Override public void serviceChanged(){
        if(page==SETTINGS||(Session.active!=null&&Session.active.phase==ASK))redraw();
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;
        if(Standby.running==null&&Trusted.store(this).getBoolean("listen",true)&&!Trusted.keys(this).isEmpty()
            &&(Build.VERSION.SDK_INT<33||checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
            &&ViewerService.blocked(this)==null)startWaiting();
        if(near==null)discover();renderNear();
        handler.removeCallbacks(updateTick);handler.postDelayed(updateTick,2500);
        unlockViewer();
        Session active=Session.active;
        if(active!=null&&active.monitor){redraw();return;}
        if(active!=null&&!active.host&&(active.phase==WATCH||active.phase==PENDING))ViewerService.keep(active);
        if(active==null&&(page==DEVICES||page==MONITOR)){redraw();return;}
        if(prefs.getInt("palette",0)==0&&colors!=null&&colors.seed!=Colors.seed(this,0)&&watch==null){
            colors=null;redraw();
        }else serviceChanged();
    }
    @Override public void onBackPressed(){back();}
    @Override public void onStop(){
        super.onStop();stopDiscovery();
        if(playback!=null)playback.dismiss();
        driving=false;
        if(watch!=null&&Session.active!=null&&Session.active.phase==WATCH)controlBar(Session.active);
    }
    @Override public void onDestroy(){
        if(tour!=null)tour.dismiss();stopDrop();handler.removeCallbacksAndMessages(null);
        if(Session.ui==this){
            Session.ui=null;
            Session s=Session.active;
            if(isFinishing()&&s!=null&&!s.monitor&&s.phase!=WATCH&&s.phase!=LIVE&&s.phase!=PENDING)s.dismiss();
        }
        super.onDestroy();
    }
    private void back(){
        if(Session.active!=null&&Session.active.monitor){moveTaskToBack(true);return;}
        if(page==MONITOR&&Session.active==null){go(DEVICES);return;}
        if(page==FILES&&Session.active==null){leaveFiles();return;}
        if(full){fullscreen(false);return;}
        if(page==GUIDE){page=previous;redraw();return;}
        Session s=Session.active;
        if(s!=null&&(s.phase==LIVE||s.phase==WATCH)){moveTaskToBack(true);return;}
        if(s!=null||page!=HOME){home();return;}
        if(medium!=0){step(action==0?0:medium,0);return;}
        finish();
    }
    private void home(){
        Session s=Session.active;
        if(s!=null)s.dismiss();
        page=HOME;digits="";address="";manual=false;
        if(full)fullscreen(false);
        redraw();
    }
    private void colors(){
        Configuration c=getResources().getConfiguration();
        dp=getResources().getDisplayMetrics().density;
        dark=(c.uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        wide=c.screenWidthDp>=760;
        int theme=prefs.getInt("theme",0);
        if(theme!=0)dark=theme==2;
        int choice=prefs.getInt("palette",0);
        if(choice==0&&Build.VERSION.SDK_INT<27)choice=1;
        if(colors==null||chosenPalette!=choice||dark!=colors.scheme.isDark){
            colors=new Colors(this,choice,dark);chosenPalette=choice;
        }
        bg=colors.background;ink=colors.foreground;muted=colors.muted;
        primary=colors.primary;onPrimary=colors.onPrimary;
        tonal=colors.container;onTonal=colors.onContainer;soft=colors.soft;
        green=colors.other;onGreen=colors.onOther;accent=colors.accent;
        error=colors.scheme.getError();redBox=colors.scheme.getErrorContainer();
        overlay=(colors.scheme.neutralVariantPalette.tone(21)&0xffffff)|0xee000000;
        overlayPanel=(colors.scheme.neutralVariantPalette.tone(16)&0xffffff)|0xe6000000;
        overlayText=colors.scheme.primaryPalette.tone(17);
        overlayChip=colors.scheme.primaryPalette.tone(90);
    }
    private void systemBars(boolean black){
        int background=black?Color.BLACK:bg;
        root.setBackgroundColor(background);
        Window window=getWindow();
        window.setBackgroundDrawable(new ColorDrawable(background));
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController c=window.getInsetsController();
            if(c!=null){
                int light=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(!black&&!dark?light:0,light);
                if(!full)c.show(WindowInsets.Type.systemBars());
            }
            window.setNavigationBarContrastEnforced(false);
        }else{
            window.setStatusBarColor(background);
            window.setNavigationBarColor(background);
            window.getDecorView().setSystemUiVisibility(black||dark?0:
                    View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR|View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }
    private int d(float n){return Math.round(n*dp);}
    private static LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    private static LinearLayout.LayoutParams flex(){return new LinearLayout.LayoutParams(0,WRAP,1);}
    private LinearLayout column(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    private LinearLayout row(){
        LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    private void pad(View v,int h,int vert){v.setPadding(d(h),d(vert),d(h),d(vert));}
    private void add(LinearLayout to,View v,int gap){
        LinearLayout.LayoutParams a=lp(MATCH,WRAP);a.topMargin=d(gap);to.addView(v,a);
    }
    private void space(LinearLayout to,int w){to.addView(new Space(this),lp(d(w),1));}
    private TextView text(CharSequence body,int size,int color,int weight){
        TextView v=new TextView(this);
        v.setText(body);v.setTextSize(size);v.setTextColor(color);v.setIncludeFontPadding(false);
        Typeface base=Typeface.create("sans-serif",Typeface.NORMAL);
        if(Build.VERSION.SDK_INT>=28)v.setTypeface(Typeface.create(base,weight,false));
        else v.setTypeface(Typeface.create(weight>=500?"sans-serif-medium":"sans-serif",weight>=650?Typeface.BOLD:Typeface.NORMAL));
        if(size>=24)v.setLetterSpacing(-.026f);
        v.setLineSpacing(0,1.08f);
        return v;
    }
    private TextView center(String s,int size,int fg,int weight){
        TextView v=text(s,size,fg,weight);v.setGravity(Gravity.CENTER);return v;
    }
    private GradientDrawable shape(int color,float top,float bottom){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);
        float a=d(top),b=d(bottom);
        g.setCornerRadii(new float[]{a,a,a,a,b,b,b,b});return g;
    }
    private GradientDrawable round(int color,float radius){return shape(color,radius,radius);}
    private boolean motion(){
        return android.animation.ValueAnimator.areAnimatorsEnabled()&&prefs.getBoolean("motion",true);
    }
    private void appear(View v,int from,int delay,float scale){
        if(!motion()||v==null||v.getVisibility()!=View.VISIBLE)return;
        v.animate().cancel();
        v.setAlpha(.12f);v.setTranslationY(d(from));v.setScaleX(scale);v.setScaleY(scale);
        v.animate().alpha(1).translationY(0).scaleX(1).scaleY(1).setStartDelay(delay)
                .setDuration(365).setInterpolator(new PathInterpolator(.13f,.87f,.23f,1f)).start();
    }
    private void cascade(LinearLayout list,int delay){
        if(list==null||!motion())return;
        for(int i=0;i<Math.min(7,list.getChildCount());i++){
            View child=list.getChildAt(i);
            if(child instanceof Space)continue;
            appear(child,13,delay+i*31,.975f);
        }
    }
    private void clickable(View view,int color,float top,float bottom,Runnable action){
        view.setBackground(new RippleDrawable(ColorStateList.valueOf((primary&0x00ffffff)|0x23000000),shape(color,top,bottom),null));
        view.setFocusable(true);
        view.setOnClickListener(v->action.run());
        if(!motion())return;
        view.setOnTouchListener((v,e)->{
            int a=e.getActionMasked();
            if(a==MotionEvent.ACTION_DOWN)v.animate().alpha(1).translationY(0).scaleX(.968f).scaleY(.968f).setStartDelay(0).setDuration(95).setInterpolator(new DecelerateInterpolator()).start();
            else if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_UP)
                v.animate().scaleX(1).scaleY(1).setInterpolator(new OvershootInterpolator(1.65f)).setDuration(235).start();
            return false;
        });
    }
    private void icon(LinearLayout l,int type,int color,int size){
        l.addView(new Art(this,type,color),lp(d(size),d(size)));
    }
    private View circle(int type,int color,int background,String label,Runnable action){
        FrameLayout f=new FrameLayout(this);
        f.addView(new Art(this,type,color),new FrameLayout.LayoutParams(d(24),d(24),Gravity.CENTER));
        f.setContentDescription(label);f.setTooltipText(label);clickable(f,background,32,32,action);return f;
    }
    private LinearLayout button(String title,int type,int color,int fg,Runnable click){
        LinearLayout l=row();l.setGravity(Gravity.CENTER);l.setMinimumHeight(d(56));pad(l,16,14);
        if(type!=0){icon(l,type,fg,22);space(l,10);}
        TextView label=center(title,16,fg,600);
        l.addView(label,lp(WRAP,WRAP));clickable(l,color,48,48,click);
        l.setContentDescription(title);return l;
    }
    private LinearLayout note(int kind,String body,int fg,int color){
        LinearLayout row=row();pad(row,17,15);row.setBackground(round(color,22));
        icon(row,kind,fg,22);space(row,12);
        row.addView(text(body,14,fg,450),flex());return row;
    }
    private final class Bunny extends View {
        final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        final long birth=SystemClock.uptimeMillis();
        final boolean live;
        final int coat,face,spark;
        Bunny(boolean live){
            super(MainActivity.this);this.live=live&&motion();
            BunnyPalette palette=colors.bunny;
            coat=palette.tile;face=palette.face;spark=palette.spark;
        }
    final Path head=new Path();
    {
        head.moveTo(39f,47f);
        head.lineTo(35f,33f);
        head.cubicTo(32f,22f,48f,19f,50f,30f);
        head.lineTo(52f,42f);
        head.quadTo(54f,41.6f,56f,42f);
        head.lineTo(58f,30f);
        head.cubicTo(60f,19f,76f,22f,73f,33f);
        head.lineTo(69f,47f);
        head.cubicTo(76f,51f,80f,58f,80f,65f);
        head.cubicTo(80f,77f,68f,86f,54f,86f);
        head.cubicTo(40f,86f,28f,77f,28f,65f);
        head.cubicTo(28f,58f,32f,51f,39f,47f);
        head.close();
    }
    final Path eye=new Path();
    {
        eye.moveTo(40f,64f);
        eye.cubicTo(40f,56.5f,46.5f,56.5f,46.5f,64f);
        eye.cubicTo(46.5f,71.5f,40f,71.5f,40f,64f);
        eye.close();
    }
    final Path wink=new Path();
    {
        wink.moveTo(57f,64f);
        wink.cubicTo(60f,60f,65f,60f,68.5f,63f);
        wink.quadTo(70f,65f,67.5f,66f);
        wink.quadTo(67f,66.3f,66f,65.5f);
        wink.quadTo(63f,63f,59.5f,66.3f);
        wink.quadTo(56f,68f,57f,64f);
        wink.close();
    }
    final Path nose=new Path();
    {
        nose.moveTo(52f,70f);
        nose.lineTo(56f,70f);
        nose.quadTo(58f,70f,56.6f,72f);
        nose.lineTo(55f,74.2f);
        nose.quadTo(54f,75.5f,53f,74.2f);
        nose.lineTo(51.4f,72f);
        nose.quadTo(50f,70f,52f,70f);
        nose.close();
    }
    final Path star=new Path();
    {
        star.moveTo(72.5f,55f);
        star.quadTo(73f,53f,73.5f,55f);
        star.quadTo(74.5f,58f,77f,58.5f);
        star.quadTo(79f,59f,77f,59.7f);
        star.quadTo(74.5f,60.5f,73.5f,63f);
        star.quadTo(73f,65f,72.5f,63f);
        star.quadTo(71.5f,60.5f,69f,59.7f);
        star.quadTo(67f,59f,69f,58.5f);
        star.quadTo(71.5f,58f,72.5f,55f);
        star.close();
    }
        @Override protected void onDraw(Canvas c){
            float t=live?(SystemClock.uptimeMillis()-birth)*.001f:0;
            float bob=(float)Math.sin(t*3);
            float sz=Math.min(getWidth(),getHeight())/108f;
            c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(sz,sz);
            c.translate(-54,-54);
            brush.setColor(coat);c.drawRoundRect(0,0,108,108,34,34,brush);
            c.translate(0,-bob*3);c.rotate(bob*6,54,68);
            brush.setColor(face);c.drawPath(head,brush);
            brush.setColor(coat);c.drawPath(nose,brush);c.drawPath(wink,brush);
            float blink=Math.min(1,Math.abs(t%2.8f-1.6f)*9);
            c.save();c.scale(1,.12f+.88f*blink,43,64);c.drawPath(eye,brush);c.restore();
            float k=1+.22f*(float)Math.sin(t*5);
            c.scale(k,k,73,59);brush.setColor(spark);c.drawPath(star,brush);
            c.restore();if(live&&isShown())postInvalidateOnAnimation();
        }
    }
    private Bunny badge;
    private Dialog tour;
    private int installed(){
        try{return getPackageManager().getPackageInfo(getPackageName(),0).versionCode;}
        catch(PackageManager.NameNotFoundException e){return 24;}
    }
    private void welcome(boolean animate){
        if(page!=HOME||Session.active!=null||badge==null)return;
        final Bunny target=badge;
        Runnable done=()->{
            if(!isFinishing()&&!isDestroyed()&&resumed&&Session.active==null&&page==HOME
                &&medium==0&&prefs.getInt("tourVersion",-1)!=installed()&&tour==null) badge.setContentDescription("Зайчик flowly · Как подключиться");
        };
        if(!animate||!motion()){root.post(done);return;}
        FrameLayout layer=new FrameLayout(this);
        layer.setClickable(true);
        View sky=new View(this);sky.setBackgroundColor(bg);
        layer.addView(sky,new FrameLayout.LayoutParams(MATCH,MATCH));
        // Keep the real header view, including its palette, for the entire flight.
        FrameLayout slot=(FrameLayout)target.getParent();
        slot.removeView(target);
        int size=d(156);
        layer.addView(target,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
        target.setEnabled(false);
        root.addView(layer,new FrameLayout.LayoutParams(MATCH,MATCH));
        android.animation.ValueAnimator anim=android.animation.ValueAnimator.ofFloat(0,1);
        anim.setDuration(760);anim.setStartDelay(1000);
        anim.setInterpolator(new PathInterpolator(.32f,0,.15f,1));
        int[] origin=new int[2],end=new int[2];
        anim.addUpdateListener(a->{
            if(!layer.isAttachedToWindow()||slot.getWidth()==0)return;
            float u=(float)a.getAnimatedValue();
            layer.getLocationInWindow(origin);slot.getLocationInWindow(end);
            float dx=end[0]-origin[0]+slot.getWidth()*.5f-target.getLeft()-size*.5f;
            float dy=end[1]-origin[1]+slot.getHeight()*.5f-target.getTop()-size*.5f;
            float scale=slot.getWidth()/(float)size;
            sky.setAlpha(Math.max(0,1-u*1.35f));
            target.setTranslationX(dx*u);target.setTranslationY(dy*u-d(42)*4*u*(1-u));
            float z=1+(scale-1)*u;
            target.setScaleX(z);target.setScaleY(z);
            target.setRotation(-10*(float)Math.sin(Math.PI*u));
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){
                if(target.getParent()!=layer)return;
                layer.removeView(target);root.removeView(layer);
                target.setTranslationX(0);target.setTranslationY(0);
                target.setScaleX(1);target.setScaleY(1);target.setRotation(0);
                target.setEnabled(true);
                slot.addView(target,new FrameLayout.LayoutParams(MATCH,MATCH));
                done.run();
            }
        });
        layer.setOnClickListener(v->anim.end());
        layer.post(()->{if(layer.isAttachedToWindow())anim.start();else done.run();});
    }
    private void tourStep(int i){
        String[] titles={"Привет! Я зайчик flowly","Покажем экран?","А ещё можно отправлять файлы"};
        String[] tips={"Выбери Wi-Fi или кабель, а затем действие. Для проводного подключения включи отладку по USB.",
            "Выбери устройство в одной сети или нажми «Создать код». На втором устройстве выбери «Ввести код». Управление разрешай только тем, кому доверяешь.",
            "Открой «Файлы», выбери фото или документ и передай код получателю. Чтобы снова увидеть подсказки, нажми на зайчика вверху."};
        tour=sheet("Знакомство  ·  "+(i+1)+" из 3","",(dlg,col)->{
            Bunny guide=new Bunny(true);
            int side=d(getResources().getConfiguration().screenHeightDp<480?68:112);
            LinearLayout.LayoutParams layout=lp(side,side);layout.gravity=Gravity.CENTER_HORIZONTAL;layout.topMargin=d(14);
            col.addView(guide,layout);
            appear(guide,12,30,.76f);
            add(col,center(titles[i],21,ink,650),18);
            add(col,center(tips[i],16,muted,400),10);
            add(col,button(i==2?"Начать":"Дальше",i==2?Art.CHECK:Art.ARROW,primary,onPrimary,()->{
                dlg.dismiss();tour=null;
                if(i==2)finishGuide();else tourStep(i+1);
            }),18);
            if(i<2)add(col,button("Пропустить",0,soft,ink,()->{dlg.dismiss();finishGuide();}),7);
            dlg.setOnCancelListener(v->finishGuide());
        });
    }
    private void finishGuide(){
        tour=null;prefs.edit().putInt("tourVersion",installed()).apply();
    }
    private void scaffold(boolean home,boolean guide){
        LinearLayout outer=column();outer.setGravity(Gravity.CENTER_HORIZONTAL);
        Art paper=new Art(this,Art.PAPER,primary);
        paper.palette=colors;paper.setAlpha(dark?.105f:.073f);
        root.addView(paper,new FrameLayout.LayoutParams(MATCH,MATCH));
        root.addView(outer,new FrameLayout.LayoutParams(MATCH,MATCH));
        int max=d(wide?1120:544);
        int width= Math.min(max,d(getResources().getConfiguration().screenWidthDp));
        int edge=wide?36:20;
        LinearLayout top=row();
        top.setPadding(d(edge-5),d(6),d(edge-5),d(6));
        if(home){
            space(top,5);badge=new Bunny(false);
            badge.setContentDescription("Зайчик flowly · Показать подсказки");
            badge.setOnClickListener(v->{if(tour==null)tourStep(0);});
            FrameLayout slot=new FrameLayout(this);
            slot.addView(badge,new FrameLayout.LayoutParams(MATCH,MATCH));
            top.addView(slot,lp(d(40),d(40)));space(top,9);
            TextView wordmark=text("flowly",23,ink,700);
            wordmark.setSingleLine();wordmark.setAutoSizeTextTypeUniformWithConfiguration(13,23,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            top.addView(wordmark,new LinearLayout.LayoutParams(0,d(40),1));
            wordmark.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(circle(Art.HISTORY,ink,soft,"История трансляций",this::openHistory),lp(d(46),d(46)));
            space(top,5);
            top.addView(circle(Art.SETTINGS,ink,soft,"Настройки",()->go(SETTINGS)),lp(d(46),d(46)));
            space(top,5);
        }else{
            top.addView(circle(Art.BACK,ink,Color.TRANSPARENT,"Назад",this::back),lp(d(48),d(48)));
            space(top,5);top.addView(text("flowly",20,ink,600),flex());
        }
        if(guide){
            top.addView(circle(Art.HELP,ink,soft,"Как подключиться",()->{previous=page;page=GUIDE;redraw();}),lp(d(46),d(46)));
            space(top,5);
        }
        outer.addView(top,lp(width,d(68)));
        ScrollView scroll=new ScrollView(this);pageScroll=scroll;scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        outer.addView(scroll,new LinearLayout.LayoutParams(width,0,1f));
        if(Session.active==null&&(page==FILES||page==HOME))tabs(outer,width);
        LinearLayout body=wide?row():column();
        body.setGravity(Gravity.CENTER_VERTICAL);body.setPadding(d(edge),d(10),d(edge),d(26));
        scroll.addView(body,new FrameLayout.LayoutParams(MATCH,WRAP));
        left=column();right=column();
        if(wide){
            if(page==HISTORY)body.setGravity(Gravity.TOP);
            body.addView(left,flex());space(body,48);body.addView(right,flex());
        }else{
            add(body,left,0);add(body,right,0);
        }
        if(entering)appear(top,-8,0,.99f);
    }
    private void hero(){
        FrameLayout art=new FrameLayout(this);
        art.setBackground(round(tonal,wide?58:44));
        art.setClipToOutline(true);
        Art picture=new Art(this,Art.HERO,primary);picture.palette=colors;
        art.addView(picture,new FrameLayout.LayoutParams(MATCH,MATCH));
        int height=wide?Math.min(295,getResources().getConfiguration().screenHeightDp/2):
                Math.min(228,Math.max(138,(getResources().getConfiguration().screenHeightDp-185)*30/100));
        left.addView(art,lp(MATCH,d(height)));
    }
    private void title(String main,String sub,int badge){
        if(badge!=0){
            FrameLayout box=new FrameLayout(this);
            box.setBackground(round(tonal,26));box.addView(new Art(this,badge,onTonal),new FrameLayout.LayoutParams(d(35),d(35),Gravity.CENTER));
            left.addView(box,lp(d(68),d(68)));
            if(entering&&motion()){
                View symbol=box.getChildAt(0);
                symbol.setRotation(badge==Art.CHECK?-33:-13);symbol.setScaleX(.55f);symbol.setScaleY(.55f);
                symbol.animate().scaleX(1).scaleY(1).rotation(0).setStartDelay(60).setDuration(460)
                        .setInterpolator(new OvershootInterpolator(1.15f)).start();
            }
        }
        add(left,text(main,wide?38:32,ink,700),badge==0?0:18);
        if(!sub.isEmpty())add(left,text(sub,16,muted,400),10);
    }

    private LinearLayout role(boolean send){
        int fg=send?onPrimary:onTonal;
        LinearLayout row=row();pad(row,18,18);row.setMinimumHeight(d(wide?102:90));
        FrameLayout circle=new FrameLayout(this);
        circle.setBackground(round(send?accent:(dark?primary:0xffffffff),send?18:32));
        circle.addView(new Art(this,send?Art.CAST:Art.TV,colors.scheme.primaryPalette.tone(20)),new FrameLayout.LayoutParams(d(27),d(27),Gravity.CENTER));
        row.addView(circle,lp(d(50),d(50)));space(row,14);
        LinearLayout stack=column();
        String label=send?"Показать экран":"Смотреть экран";
        add(stack,text(label,wide?22:19,fg,650),0);
        TextView hint=text(send?"Получить код":"Ввести код",14,fg,400);hint.setAlpha(.88f);add(stack,hint,3);
        row.addView(stack,flex());space(row,5);icon(row,Art.ARROW,fg,24);
        clickable(row,send?primary:tonal,send?42:9,send?9:42,send?this::send:this::entry);
        row.setContentDescription(label+(send?", получить код":", ввести код"));return row;
    }
    static final int FILES=5,PICK=541,SAVE=542,FOLDER_PICK=543;
    Drop drop,saving;
    private void chooseFolder(){
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),FOLDER_PICK);
    }
    TextView transferInfo;
    private final java.util.ArrayList<android.net.Uri> picked=new java.util.ArrayList<>();
    private String sharedUrl="",selection="";
    private void stopDrop(){
        Drop old=drop;drop=null;if(old!=null)old.discard();
    }
    private void leaveFiles(){
        if(drop!=null&&drop.exporting){toast("Дождитесь сохранения");return;}
        if(drop==null||drop.done||drop.uploaded){stopDrop();home();return;}
        sheet("Завершить передачу?","Соединение закроется. Если загрузка ещё идёт, она прервётся.",(dlg,col)->{
            add(col,button("Завершить",Art.STOP,redBox,error,()->{dlg.dismiss();stopDrop();home();}),16);
            add(col,button("Остаться",0,soft,ink,dlg::dismiss),7);
        });
    }
    private void tabs(LinearLayout outer,int width){
        LinearLayout nav=row();pad(nav,6,6);
        nav.setBackground(round(soft,36));
        for(int i=0;i<2;i++){
            int dest=i==0?HOME:FILES;
            boolean selected=page==dest;
            if(i!=0)space(nav,5);
            LinearLayout chip=row();chip.setGravity(Gravity.CENTER);
            int fg=selected?onTonal:muted;
            icon(chip,i==0?Art.CAST:Art.FOLDER,fg,22);space(chip,9);
            chip.addView(text(i==0?"Экран":"Файлы",16,fg,650));
            clickable(chip,selected?tonal:Color.TRANSPARENT,30,30,()->{
                if(!selected){if(dest==HOME)leaveFiles();else go(FILES);}
            });
            chip.setSelected(selected);
            nav.addView(chip,new LinearLayout.LayoutParams(0,d(48),1));
            if(selected&&entering)appear(chip,5,0,.92f);
        }
        LinearLayout.LayoutParams p=lp(Math.min(width-d(36),d(440)),WRAP);
        p.bottomMargin=d(9);p.topMargin=d(3);outer.addView(nav,p);
    }
    private EditText box(String hint){
        EditText v=new EditText(this);v.setHint(hint);v.setTextColor(ink);v.setHintTextColor(muted);
        v.setTextSize(17);v.setSingleLine();v.setBackground(round(soft,18));pad(v,15,16);return v;
    }
    private void enterUrl(){
        sheet("Добавить ссылку","Получатель сможет сохранить её как текстовый файл.",(dlg,col)->{
            EditText field=box("https://…");field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
            field.setText(sharedUrl);add(col,field,18);
            add(col,button("Добавить",Art.LINK,primary,onPrimary,()->{
                String v=field.getText().toString().trim();android.net.Uri u=android.net.Uri.parse(v);
                if(v.length()>8192||u.getHost()==null||!("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))){
                    field.setError("Нужна полная ссылка с http или https");return;
                }
                picked.clear();sharedUrl=v;selection=v;dlg.dismiss();redraw();
            }),14);
        });
    }
    private void receiveDialog(){
        sheet("Получить файл","Введите код отправителя. Оба устройства должны быть в одной сети Wi-Fi.",(dlg,col)->{
            EditText code=box("Шесть цифр");code.setInputType(InputType.TYPE_CLASS_NUMBER);
            code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
            EditText host=box("IP отправителя • необязательно");
            host.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789."));
            add(col,code,18);add(col,host,6);
            add(col,button("Подключиться",Art.DOWN,primary,onPrimary,()->{
                String pin=code.getText().toString(),addr=host.getText().toString().trim();
                if(!pin.matches("[0-9]{6}")){code.setError("Введите шесть цифр");return;}
                try{if(!addr.isEmpty())Lan.parse(addr);}catch(Exception e){host.setError("Нужен локальный IPv4");return;}
                dlg.dismiss();beginDrop(Drop.RECEIVE,pin,addr);
            }),18);
        });
    }
    private void beginDrop(int mode,String code,String ip){
        if(drop!=null||page!=FILES)return;
        drop=new Drop(this,mode,picked,sharedUrl,code,ip);redraw();drop.start();
    }
    private void shareOptions(){
        sheet("Где разместить файлы?","Любой, у кого есть ссылка, сможет скачать выбранные файлы.",(dlg,col)->{
            add(col,option(Art.WIFI,"На телефоне · Wi-Fi","В одной сети или через точку доступа · QR-код",true,false,()->{
                dlg.dismiss();confirmLink(false);
            }),16);
            add(col,option(Art.LINK,"На внешнем сервисе","tmpfiles.org · до 100 МБ · 1 час",false,false,()->{
                dlg.dismiss();
                sheet("Загрузить на tmpfiles.org?","Внешний сервис получит содержимое и имя файла. Несколько файлов отправятся одним ZIP. Ссылка будет доступна через интернет в течение часа. Закрытие приложения не удалит файл с сервиса.",(d,c)->{
                    add(c,button("Загрузить на 1 час",Art.ARROW,primary,onPrimary,()->{d.dismiss();beginDrop(Drop.CLOUD,null,"");}),16);
                    add(c,button("Отмена",0,soft,ink,d::dismiss),8);
                });
            }),4);
            add(col,option(Art.FOLDER,"На телефоне · интернет","Нужен публичный IP и открытый порт",false,true,()->{
                dlg.dismiss();confirmLink(true);
            }),4);
        });
    }
    private void qr(String value){
        try{
            com.google.zxing.common.BitMatrix m=new com.google.zxing.qrcode.QRCodeWriter().encode(value,com.google.zxing.BarcodeFormat.QR_CODE,480,480);
            int w=m.getWidth();
            int[] pixels=new int[w*w];
            for(int y=0;y<w;y++)for(int x=0;x<w;x++)pixels[y*w+x]=m.get(x,y)?Color.BLACK:Color.WHITE;
            ImageView image=new ImageView(this);
            image.setImageBitmap(Bitmap.createBitmap(pixels,w,w,Bitmap.Config.ARGB_8888));
            image.setContentDescription("QR-код для скачивания");
            LinearLayout.LayoutParams params=lp(MATCH,d(198));params.topMargin=d(12);
            right.addView(image,params);
        }catch(Exception ignored){}
    }
    private void confirmLink(boolean world){
        String local=Lan.ips();
        String detected=world?Drop.publicAddress(this):"";
        String info="Сервер работает прямо на этом устройстве 10 минут. Любой, кто получит ссылку, сможет скачать выбранный файл. HTTP не шифрует данные.";
        if(world)info+="\n\nНужен доступ извне по TCP 42881. Для IPv6 разрешите входящее подключение. Для IPv4 за роутером укажите его публичный адрес и перенаправьте этот порт на телефон."+
            (local.isEmpty()?"":" Адрес в сети Wi-Fi — "+local+".")+
            " При CGNAT без доступного IPv6 прямая ссылка не заработает.";
        sheet(world?"Сервер на телефоне":"Ссылка в сети Wi-Fi",info,(dlg,col)->{
            EditText field=box("Публичный IPv4 или IPv6");
            if(world){
                field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                field.setText(detected);
                add(col,field,14);
                add(col,text(detected.isEmpty()?"Публичный адрес не найден. Укажите его вручную.":"Адрес взят из настроек сети. Доступность из интернета не проверялась.",14,muted,450),8);
            }
            add(col,button("Запустить сервер",Art.LINK,primary,onPrimary,()->{
                String addr=world?Drop.address(field.getText().toString()):"";
                if(world&&addr.isEmpty()){field.setError("Нужен публичный IP без порта");return;}
                dlg.dismiss();beginDrop(world?Drop.WORLD:Drop.LOCAL,null,addr);
            }),18);
            add(col,button("Отмена",0,soft,ink,dlg::dismiss),8);
        });
    }
    private void transferArt(int height){
        Art art=new Art(this,Art.TRANSFER,primary);art.palette=colors;
        art.setBackground(round(soft,30));left.addView(art,lp(MATCH,d(height)));
    }
    private void files(){
        scaffold(false,false);transferInfo=null;
        Drop f=drop;
        if(f==null){
            boolean ready=!picked.isEmpty()||!sharedUrl.isEmpty();
            title("Файлы",ready?"Выберите способ передачи":"Передавайте файлы и ссылки между устройствами.",Art.FOLDER);
            if(!ready)transferArt(wide?142:106);
            if(ready){
                if(picked.size()==1&&!selection.startsWith("Выбрано файлов · "))fileCard(picked.get(0),selection,-1,false);
                else add(left,note(Art.FOLDER,selection,onTonal,tonal),16);
            }
            add(left,button(ready?"Заменить файлы":"Выбрать файлы",Art.FOLDER,primary,onPrimary,()->{
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(i,PICK);
            }),18);
            add(left,button("Добавить ссылку",Art.LINK,tonal,onTonal,this::enterUrl),7);
            if(ready){
                section(right,"Отправить",wide?0:22);
                add(right,option(Art.KEYS,"По коду","Между двумя устройствами с «Переливом»",true,false,()->beginDrop(Drop.SEND,null,"")),8);
                add(right,option(Art.LINK,"Поделиться по ссылке","На телефоне или на внешнем сервисе",false,true,this::shareOptions),4);
                add(right,button("Сбросить выбор",Art.CLOSE,Color.TRANSPARENT,primary,()->{picked.clear();sharedUrl="";selection="";redraw();}),8);
            }else{
                add(right,button("Получить по коду",Art.KEYS,green,onGreen,this::receiveDialog),wide?0:12);
                add(right,note(Art.INFO,"Для нескольких файлов «flowly» создаст ZIP прямо во время передачи.",ink,soft),15);
            }
            return;
        }
        title(f.saved?"Файл получен":f.done?"Передача завершена":f.mode==Drop.RECEIVE?"Получение":f.mode==Drop.SEND?"Отправка":"Ссылка",f.status,f.done?Art.INFO:Art.FOLDER);
        if(!f.done&&f.mode==Drop.SEND)transferArt(96);
        if(!f.label.isEmpty()){
            if(f.mode==Drop.RECEIVE&&f.saved&&f.destination!=null){
                fileCard(f.destination,f.label,f.size,true);
            }else add(left,note(Art.FOLDER,f.label+(f.size>=0?"\n"+android.text.format.Formatter.formatFileSize(this,f.size):""),onTonal,tonal),16);
        }
        if(f.mode==Drop.SEND&&!f.done&&!f.ask&&f.peer.isEmpty()){
            TextView code=center(f.code.substring(0,3)+" "+f.code.substring(3),42,onTonal,700);
            pad(code,14,19);code.setBackground(round(tonal,30));add(right,code,wide?0:18);
            add(right,center(Lan.ips(),15,muted,500),8);
        }
        if(!f.done&&!f.url.isEmpty()){
            qr(f.url);
            if(f.urls.size()>1)add(right,button("Другой сетевой адрес",Art.WIFI,soft,ink,()->{
                if(f.stopped)return;
                f.url=f.urls.get((f.urls.indexOf(f.url)+1)%f.urls.size());redraw();
            }),8);
            TextView url=text(f.url,16,onTonal,550);url.setTextIsSelectable(true);pad(url,16,16);url.setBackground(round(tonal,22));add(right,url,wide?0:16);
            add(right,button("Скопировать",Art.LINK,primary,onPrimary,()->{
                if(f.url.isEmpty())return;
                getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("flowly",f.url));toast("Ссылка скопирована");
            }),12);
            add(right,button("Поделиться",Art.ARROW,green,onGreen,()->{
                if(!f.url.isEmpty())startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,f.url),"Передать ссылку"));
            }),7);
            add(right,note(Art.INFO,f.uploaded?"Сохраните ссылку перед выходом. Файл останется на tmpfiles.org до истечения срока.":"Оставьте вкладку открытой. Нажмите «Завершить», чтобы отключить сервер. Ссылка не шифрует данные.",muted,soft),12);
        }
        if(f.ask&&!f.done&&f.mode==Drop.SEND)add(right,button("Разрешить отправку",Art.CHECK,primary,onPrimary,()->{
            if(!f.stopped&&drop==f)f.approve(null);
        }),18);
        if(f.done&&f.saved&&f.temporary&&!f.exported){
            add(right,note(Art.INFO,f.exporting?"Сохраняем копию…":"Временный файл удалится, когда вы закроете карточку.",muted,soft),14);
            if(!f.exporting){
                add(right,button("Сохранить копию",Art.DOWN,tonal,onTonal,()->{
                    saving=f;
                    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(MediaFile.type(f.label)).putExtra(Intent.EXTRA_TITLE,f.label),SAVE);
                }),10);
                add(right,button("Настроить автосохранение",Art.SETTINGS,soft,primary,this::chooseFolder),6);
            }
        }
        transferInfo=center("",15,primary,600);add(right,transferInfo,8);
        if(f.exporting)return;
        boolean back=f.done||f.uploaded;
        add(right,button(back?"К файлам":"Завершить",back?Art.BACK:Art.STOP,back?tonal:redBox,back?onTonal:error,()->{stopDrop();redraw();}),10);
    }
    private void openDocument(android.net.Uri uri,String type){
        try{
            Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,type)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            view.setClipData(ClipData.newRawUri("flowly",uri));
            startActivity(view);
        }catch(RuntimeException e){toast("Не удалось открыть файл. Выберите его в файловом менеджере.");}
    }
    private Dialog playback;
    private void playMedia(android.net.Uri uri,String type,String name){
        if(playback!=null)playback.dismiss();
        playback=new NowPlaying(uri,type,name).dialog;
        playback.show();
    }
    private final class Timeline extends SeekBar {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path played=new Path();
        boolean playing;
        Timeline(){
            super(MainActivity.this);setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            setPadding(d(10),0,d(10),0);setThumb(null);setBackground(null);
            setContentDescription("Позиция воспроизведения");
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);
        }
        @Override protected synchronized void onDraw(Canvas canvas){
            float l=getPaddingLeft(),r=getWidth()-getPaddingRight(),y=getHeight()/2f;
            float x=l+(r-l)*getProgress()/Math.max(1f,getMax());
            paint.setColor(overlay);paint.setStrokeWidth(d(6));
            if(x+d(10)<r)canvas.drawLine(x+d(10),y,r,y,paint);
            paint.setColor(accent);paint.setStrokeWidth(d(4));played.reset();
            float phase=playing?(SystemClock.uptimeMillis()%1200)*.005236f:0;
            for(float q=l;q<x-d(7);q+=Math.max(1,d(1))){
                float h=y+(playing?d(3)*(float)Math.sin((q-l)/d(22)*6.283f-phase):0);
                if(q==l)played.moveTo(q,h);else played.lineTo(q,h);
            }
            canvas.drawPath(played,paint);paint.setStrokeWidth(d(5));
            canvas.drawLine(x,y-d(12),x,y+d(12),paint);
        }
    }
    private final class NowPlaying {
        final Dialog dialog=new Dialog(MainActivity.this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        final FrameLayout stage=new FrameLayout(MainActivity.this);
        final VideoView video=new VideoView(MainActivity.this);
        final LinearLayout header=row(),panel=column();
        final Timeline track=new Timeline();
        final TextView current=center("00:00",13,Color.WHITE,600);
        final TextView total=center("–:––",13,overlayChip,500);
        final FrameLayout main=new FrameLayout(MainActivity.this);
        final boolean audio;
        boolean ready,drag,ended,active,hidden;
        final Runnable fade=()->{if(active&&!drag)setHidden(true);};
        final Runnable tick=new Runnable(){
            public void run(){
                if(!ready||!dialog.isShowing())return;
                if(!drag)track.setProgress(ended?track.getMax():video.getCurrentPosition());
                if(active&&!hidden)handler.postDelayed(this,track.playing?40:200);
            }
        };
        void setHidden(boolean hide){
            hidden=hide&&!audio;
            for(View v:new View[]{header,panel}){
                v.setVisibility(hidden?View.GONE:View.VISIBLE);
                if(!hidden)appear(v,v==header?-10:14,0,.98f);
            }
            wake();
        }
        void wake(){
            handler.removeCallbacks(fade);handler.removeCallbacks(tick);
            if(!hidden&&ready){
                tick.run();
                if(!audio&&active&&!drag)handler.postDelayed(fade,3500);
            }
        }
        void state(boolean play){
            active=play;track.playing=play&&motion();track.invalidate();
            main.removeAllViews();
            main.addView(new Art(MainActivity.this,play?Art.PAUSE:ended?Art.REFRESH:Art.PLAY,overlayText),
                new FrameLayout.LayoutParams(d(29),d(29),Gravity.CENTER));
            main.setContentDescription(play?"Пауза":ended?"Сначала":"Воспроизвести");
            clickable(main,play?accent:overlayChip,play?21:34,play?21:34,()->{
                if(!ready)return;
                if(active){video.pause();state(false);}
                else{if(ended)video.seekTo(0);ended=false;video.start();state(true);}
            });
            wake();
        }
        void jump(int amount){
            if(!ready)return;
            int pos=Math.max(0,Math.min(track.getMax(),(ended?track.getMax():video.getCurrentPosition())+amount));
            ended=false;video.seekTo(pos);track.setProgress(pos);wake();
        }
        TextView skip(int amount){
            TextView v=center(amount<0?"−10":"+10",16,overlayChip,650);
            v.setContentDescription(amount<0?"Назад на 10 секунд":"Вперёд на 10 секунд");
            clickable(v,overlay,28,28,()->jump(amount));return v;
        }
        NowPlaying(android.net.Uri uri,String type,String name){
            audio=type.startsWith("audio/");
            stage.setBackgroundColor(audio?overlayPanel|0xff000000:Color.BLACK);
            stage.addView(video,new FrameLayout.LayoutParams(MATCH,MATCH,Gravity.CENTER));
            if(audio){
                FrameLayout cover=new FrameLayout(MainActivity.this);cover.setBackgroundColor(overlayPanel|0xff000000);
                cover.addView(new Art(MainActivity.this,Art.ALBUM,accent),new FrameLayout.LayoutParams(d(160),d(160),Gravity.CENTER));
                cover.addView(new Art(MainActivity.this,Art.SOUND,overlayText),new FrameLayout.LayoutParams(d(50),d(50),Gravity.CENTER));
                FrameLayout.LayoutParams coverParams=new FrameLayout.LayoutParams(MATCH,MATCH);
                coverParams.bottomMargin=d(116);stage.addView(cover,coverParams);
            }
            View surface=new View(MainActivity.this);surface.setContentDescription("Показать или скрыть управление");
            surface.setOnClickListener(v->setHidden(!hidden));stage.addView(surface,new FrameLayout.LayoutParams(MATCH,MATCH));
            header.setBackground(round(overlayPanel,30));pad(header,6,5);
            header.addView(circle(Art.CLOSE,Color.WHITE,overlay,"Закрыть",dialog::dismiss),lp(d(46),d(46)));
            space(header,12);TextView title=text(name,16,Color.WHITE,600);
            title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.MIDDLE);header.addView(title,flex());space(header,12);
            FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(MATCH,WRAP,Gravity.TOP);
            hp.setMargins(d(14),d(18),d(14),0);stage.addView(header,hp);
            panel.setBackground(round(overlayPanel,34));pad(panel,12,10);
            LinearLayout seek=row();seek.addView(current);seek.addView(track,new LinearLayout.LayoutParams(0,d(44),1));seek.addView(total);panel.addView(seek);
            LinearLayout buttons=row();buttons.setGravity(Gravity.CENTER);
            buttons.addView(skip(-10000),lp(d(55),d(48)));space(buttons,12);
            buttons.addView(main,lp(d(82),d(58)));space(buttons,12);buttons.addView(skip(10000),lp(d(55),d(48)));
            panel.addView(buttons,lp(MATCH,d(64)));
            FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(MATCH,WRAP,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            pp.setMargins(d(12),0,d(12),d(18));stage.addView(panel,pp);
            stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                int width=Math.min(d(560),Math.max(1,r-l-d(24)));
                if(pp.width!=width){pp.width=width;panel.setLayoutParams(pp);}
            });
            track.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar s){drag=true;wake();}
                public void onProgressChanged(SeekBar s,int p,boolean user){current.setText(time(p/1000));}
                public void onStopTrackingTouch(SeekBar s){drag=false;if(ready){ended=false;video.seekTo(s.getProgress());wake();}}
            });
            state(false);dialog.setContentView(stage);
            dialog.getWindow().setNavigationBarColor(Color.BLACK);
            dialog.setOnDismissListener(d->{
                ready=false;handler.removeCallbacks(tick);handler.removeCallbacks(fade);
                video.stopPlayback();if(playback==dialog)playback=null;
            });
            video.setOnPreparedListener(mp->{
                if(!dialog.isShowing())return;
                ready=true;track.setMax(Math.max(1,video.getDuration()));total.setText(time(track.getMax()/1000));
                video.start();state(true);
            });
            video.setOnCompletionListener(mp->{ended=true;state(false);setHidden(false);});
            video.setOnErrorListener((mp,what,extra)->{
                if(dialog.isShowing()){dialog.dismiss();openDocument(uri,type);}
                return true;
            });
            dialog.setOnShowListener(d->video.setVideoURI(uri));
        }
    }
    private void fileCard(android.net.Uri uri,String name,long size,boolean received){
        LinearLayout card=row();card.setBackground(round(soft,28));pad(card,12,12);
        add(left,card,16);
        bindCard(card,uri,name,size,received,MediaFile.type(name));
        if(MediaFile.type(name).equals("application/octet-stream")){
            Lan.work("mime",()->{
                try{
                    String actual=getContentResolver().getType(uri);
                    if(actual!=null&&!actual.equals("application/octet-stream"))
                        runOnUiThread(()->{if(card.getParent()==left)bindCard(card,uri,name,size,received,actual);});
                }catch(Exception ignored){}
            });
        }
    }
    private void bindCard(LinearLayout card,android.net.Uri uri,String name,long size,boolean received,String mime){
        card.removeAllViews();
        boolean video=mime.startsWith("video/"),audio=mime.startsWith("audio/"),image=mime.startsWith("image/"),apk=MediaFile.APK.equals(mime);
        Runnable open=()->{
            if(video||audio)playMedia(uri,mime,name);
            else openDocument(uri,mime);
        };
        int edge=d(getResources().getConfiguration().screenWidthDp<350?76:98);
        FrameLayout tile=new FrameLayout(this);
        tile.setBackground(round(tonal,21));tile.setClipToOutline(true);
        tile.addView(new Art(this,audio?Art.SOUND:video?Art.TV:image?Art.SPARK:Art.FOLDER,onTonal),
            new FrameLayout.LayoutParams(d(34),d(34),Gravity.CENTER));
        card.addView(tile,lp(edge,edge));space(card,12);
        LinearLayout detail=column();card.addView(detail,flex());
        TextView title=text(name,16,ink,650);
        title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.MIDDLE);detail.addView(title);
        String kind=video?"Видео":audio?"Аудио":image?"Изображение":apk?"Приложение":"Файл";
        add(detail,text(kind+(size>=0?" · "+android.text.format.Formatter.formatFileSize(this,size):""),13,muted,500),3);
        if(received){
            card.setOnClickListener(v->open.run());
            String label=apk?"Установить":video||audio?"Воспроизвести":"Открыть";
            LinearLayout action=row();action.setGravity(Gravity.CENTER);pad(action,7,0);
            icon(action,video||audio?Art.PLAY:apk?Art.DOWN:Art.EXPAND,onPrimary,18);space(action,4);
            TextView caption=center(label,14,onPrimary,600);
            caption.setSingleLine();caption.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            action.addView(caption,new LinearLayout.LayoutParams(0,d(32),1));
            action.setContentDescription(label);clickable(action,primary,24,24,open);
            LinearLayout.LayoutParams params=lp(MATCH,d(48));params.topMargin=d(9);detail.addView(action,params);
        }
        if(image||video)Lan.work("preview",()->{
            try{
                Bitmap frame=MediaFile.thumbnail(this,uri,video);
                if(frame!=null)runOnUiThread(()->{
                    if(card.getParent()!=left||tile.getParent()!=card)return;
                    ImageView preview=new ImageView(this);
                    preview.setScaleType(ImageView.ScaleType.CENTER_CROP);preview.setImageBitmap(frame);
                    tile.removeAllViews();tile.addView(preview,new FrameLayout.LayoutParams(MATCH,MATCH));
                });
            }catch(Exception|OutOfMemoryError ignored){}
        });
    }
    private void selected(Intent data){
        java.util.LinkedHashSet<android.net.Uri> list=new java.util.LinkedHashSet<>();
        if(data.getData()!=null)list.add(data.getData());
        ClipData clip=data.getClipData();
        if(clip!=null)for(int i=0;i<clip.getItemCount();i++)list.add(clip.getItemAt(i).getUri());
        list.removeIf(u->u==null||!"content".equals(u.getScheme()));
        if(list.isEmpty())return;
        sharedUrl="";picked.clear();picked.addAll(list);selection="Выбрано файлов · "+list.size();redraw();
        if(list.size()==1){
            android.net.Uri uri=picked.get(0);
            Lan.work("label",()->{
                try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(c!=null&&c.moveToFirst()){
                        String name=Drop.clean(c.getString(0));
                        runOnUiThread(()->{if(page==FILES&&picked.size()==1&&uri.equals(picked.get(0))&&drop==null){selection=name;redraw();}});
                    }
                }catch(Exception ignored){}
            });
        }
    }

    private static final int REQUEST_SCREEN=1,SHOW_SCREEN=2,SECOND=3;
    private static final String[] ASPECT={"Как на устройстве","16:9","4:3"};
    private static final String[] SIZING={"Вместить","Заполнить","Растянуть"};
    int medium,action;
    private void step(int transport,int choice){
        medium=transport;action=choice;if(medium==2)stopDiscovery();else if(near==null)discover();manual=false;address="";digits="";
        lastScreen=-1;redraw();
    }
    private void openUsb(){
        try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}
        catch(Exception unsupported){toast("Откройте настройки разработчика и включите отладку по USB.");}
    }
    private void usbStart(){
        if(Session.active!=null)Session.active.dismiss();
        if(action!=SHOW_SCREEN)notifyViewer();
        Session s=session(action==SHOW_SCREEN,Lan.code(),"");
        s.start();
        if(!s.host)ViewerService.keep(s);
    }
    private void landing(){
        scaffold(medium==0,true);nearbyList=null;
        if(medium==0||wide)hero();
        String[] questions={"Как подключиться?","Что хотите сделать?","Запросить экран","Показать свой экран","Второй монитор"};
        add(left,text(questions[medium==0?0:action+1],wide?39:31,ink,800),18);
        if(medium==0){
            add(right,button("Беспроводное",Art.WIFI,primary,onPrimary,()->step(1,0)),22);
            add(right,button("Проводное",Art.LINK,tonal,onTonal,()->step(2,0)),10);
            add(right,text("Wi-Fi или USB-кабель с передачей данных",15,muted,450),14);
            return;
        }
        add(left,text(medium==2?"USB  ·  Проводное":"Wi-Fi  ·  Беспроводное",16,primary,600),8);
        if(action==0){
            add(right,button("Запросить экран",Art.SCREEN,primary,onPrimary,()->step(medium,REQUEST_SCREEN)),22);
            add(right,button("Показать свой экран",Art.CAST,tonal,onTonal,()->step(medium,SHOW_SCREEN)),9);
            add(right,button("Второй монитор",Art.PC,soft,ink,()->step(medium,SECOND)),9);
            add(right,text("Для второго монитора нужен ПК с Windows и драйвером flowly.",14,muted,450),12);
            return;
        }
        if(medium==2){
            add(left,note(Art.LINK,"Соедините Android и ПК кабелем для передачи данных. Включите отладку по USB и подтвердите доступ только для своего ПК.",onTonal,tonal),16);
            add(left,button("Настройки разработчика",Art.SETTINGS,soft,ink,this::openUsb),7);
            add(left,text("Если раздел скрыт, нажмите 7 раз на номер сборки в сведениях об устройстве.",14,muted,450),8);
        }
        if(action==SECOND){
            section(right,"Формат рабочего стола",16);
            int chosen=prefs.getInt("ratio",0);
            for(int j=0;j<ASPECT.length;j++){
                int k=j;
                add(right,option(chosen==j?Art.CHECK:Art.TV,ASPECT[j],j==0?"Подстроить под планшет":j==1?"Широкоэкранный":"Классический",j==0,j==2,()->{prefs.edit().putInt("ratio",k).apply();redraw();}),4);

            }
            add(right,text("Выбран формат «"+ASPECT[chosen]+"». Доступные размеры зависят от драйвера ПК.",14,muted,450),9);
        }
        if(medium==2){
            add(right,button("Подключиться по USB",Art.LINK,primary,onPrimary,this::usbStart),18);
            add(right,text("На ПК выберите «Проводное» и введите код с этого устройства. Wi-Fi не нужен.",15,muted,450),12);
            return;
        }
        nearPanel(right);
        if(medium==1&&action!=SECOND)add(right,option(Art.TV,"Доверенные устройства","Подключение без кода",true,true,()->go(DEVICES)),12);
        section(right,"Подключение по коду",18);
        if(action==SHOW_SCREEN)add(right,button("Создать код",Art.CAST,soft,ink,this::send),6);
        else add(right,button("Ввести код",Art.KEYS,soft,ink,this::entry),5);
    }
    private Session session(boolean host,String code,String ip){
        Session s=new Session(this,host,code,ip,quality);
        s.wired=medium==2;
        if(!host&&action!=SHOW_SCREEN)s.requested=action;
        return s;
    }
    private void selectPeer(Near.Peer p,String saved){
        if(!saved.isEmpty()&&medium!=2){trustedAction(saved,action==SHOW_SCREEN);return;}
        if(action==SHOW_SCREEN){connectNear(p,true,"");return;}
        if(near==null)return;
        near.request(p.ip,()->handler.post(()->{if(resumed&&Session.active==null)toast("Нет ответа. Попробуйте подключение по коду.");}));
        toast("Запрос отправлен");
    }
    private void go(int where){
        page=where;redraw();
    }
    private void notifyViewer(){
        if(Build.VERSION.SDK_INT>=33&&!prefs.getBoolean("askedViewer",false)&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            prefs.edit().putBoolean("askedViewer",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},86);
        }
    }
    private void startWaiting(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},85);return;
        }
        String blocked=ViewerService.blocked(this);
        if("".equals(blocked)||"invite".equals(blocked)){
            toast("Разрешите уведомления о приглашениях");ViewerService.settings(this,blocked);return;
        }
        Trusted.store(this).edit().putBoolean("listen",true).apply();
        try{startForegroundService(new Intent(this,Standby.class));}
        catch(RuntimeException e){toast("Android не разрешил запуск ожидания");}
    }
    private void notifications(LinearLayout col){
        String blocked=ViewerService.blocked(this);
        NotificationChannel invites=getSystemService(NotificationManager.class).getNotificationChannel("invite");
        boolean quiet=invites!=null&&invites.getImportance()<NotificationManager.IMPORTANCE_HIGH;
        if(blocked!=null||quiet){
            String reason=blocked==null?"У приглашений отключены всплывающие оповещения.":blocked.isEmpty()?"Android блокирует уведомления приложения.":"Отключён канал «"+getSystemService(NotificationManager.class).getNotificationChannel(blocked).getName()+"».";
            add(col,note(Art.INFO,reason,error,redBox),12);
        }
        if(!"".equals(blocked)&&!"invite".equals(blocked))
            add(col,button("Проверить уведомления",Art.CHECK,tonal,onTonal,()->Standby.example(this)),10);
        add(col,button("Настроить уведомления",Art.SETTINGS,soft,primary,()->ViewerService.settings(this,blocked==null?"invite":blocked)),8);
    }
    private void openMonitor(String key){
        if(Trusted.name(this,key).isEmpty())return;
        monitorKey=key;go(MONITOR);
        if(Standby.running==null)startWaiting();
    }
    private void monitorOption(String key,String name){
        boolean on=Trusted.monitor(this,key);
        add(right,button(on?"Открыть монитор":"Включить монитор",Art.TV,soft,primary,()->{
            if(on){openMonitor(key);return;}
            sheet("Использовать это устройство как монитор?",
                "На «"+name+"» нажмите «Показать мой экран». Здесь откроется окно просмотра. Поверх блокировки изображение и звук будут доступны людям рядом. Управление в этом окне отключено.",(dlg,col)->{
                add(col,button("Включить монитор",Art.TV,primary,onPrimary,()->{
                    dlg.dismiss();
                    if(Trusted.name(this,key).isEmpty())return;
                    Trusted.store(this).edit().putBoolean("monitor."+key,true).apply();
                    openMonitor(key);
                }),16);
                add(col,button("Отмена",0,soft,ink,dlg::dismiss),8);
            });
        }),5);
    }
    private void monitorPage(){
        scaffold(false,false);
        String name=Trusted.name(this,monitorKey);
        boolean waiting=Standby.running!=null&&Standby.running.listening;
        title("Беспроводной монитор","Приём экрана от «"+name+"»",Art.TV);
        add(left,note(Art.WIFI,waiting?"Готов к показу · Ожидаем телефон":"Ожидание выключено",waiting?onGreen:onTonal,waiting?green:tonal),16);
        if(!waiting)add(left,button("Начать ожидание",Art.PLAY,primary,onPrimary,this::startWaiting),10);
        notifications(left);
        section(right,"На устройстве «"+name+"»",wide?0:20);
        add(right,note(Art.CAST,"Откройте «Доверенные устройства». Под именем «"+Session.device(this)+"» нажмите «Показать мой экран» и разрешите показ в Android.",onTonal,tonal),10);
        add(right,note(Art.INFO,"Оба устройства должны быть в одной сети Wi-Fi. Можно свернуть приложение. Если экран не включится сам, нажмите уведомление о приглашении.",muted,soft),10);
        add(right,button("Свернуть",Art.MINIMIZE,tonal,onTonal,()->moveTaskToBack(true)),12);
        add(right,button("Выключить монитор",Art.STOP,redBox,error,()->{
            Trusted.store(this).edit().remove("monitor."+monitorKey).apply();
            monitorKey="";go(DEVICES);
            toast("Монитор выключен. Обычное ожидание настраивается отдельно.");
        }),8);
    }
    private void trustedAction(String key,boolean showMine){
        if(Session.active!=null||Trusted.name(this,key).isEmpty())return;
        page=HOME;
        notifyViewer();
        Session s=session(showMine,"","");
        if(near!=null)for(Near.Peer p:near.peers.values())if(key.equals(Trusted.nearby(this,p))){s.route=p.ip;break;}
        s.invite(key);
        if(!showMine)ViewerService.keep(Session.active);
    }
    private void devices(){
        scaffold(false,false);
        title("Устройства","Выберите устройство рядом. Для постоянной привязки нажмите «Доверять» на обоих устройствах во время показа.",Art.TV);
        nearPanel(left);java.util.List<String> keys=Trusted.keys(this);
        if(!keys.isEmpty()){
            boolean enabled=Standby.running!=null;
            add(left,toggle(Art.WIFI,"Ждать приглашения","Принимать запросы по Wi-Fi в фоне. На заблокированном экране появится уведомление.",enabled,()->{
                if(enabled){Trusted.store(this).edit().putBoolean("listen",false).apply();stopService(new Intent(this,Standby.class));}else startWaiting();
            }),16);
            notifications(left);
            section(right,"Мои устройства",wide?0:20);
            for(String key:keys){
                String name=Trusted.name(this,key);
                LinearLayout item=row();
                icon(item,deviceIcon(Trusted.store(this).getString("kind."+key,prefs.getString("kind."+name,Near.guess(name)))),primary,24);space(item,10);
                TextView device=text(name,19,ink,650);
                device.setMaxLines(2);device.setEllipsize(TextUtils.TruncateAt.END);
                item.addView(device,flex());
                space(item,6);
                item.addView(circle(Art.BIN,error,redBox,"Забыть устройство",()->{
                    sheet("Забыть «"+name+"»?","Для нового подключения понадобится код.",(dlg,col)->{
                        add(col,button("Забыть",Art.BIN,redBox,error,()->{dlg.dismiss();Trusted.forget(this,key);redraw();}),14);
                        add(col,button("Отмена",0,soft,ink,dlg::dismiss),8);
                    });
                }),lp(d(46),d(46)));
                add(right,item,14);
                add(right,button("Показать мой экран",Art.CAST,primary,onPrimary,()->trustedAction(key,true)),6);
                add(right,button("Запросить экран",Art.SCREEN,tonal,onTonal,()->trustedAction(key,false)),5);
                monitorOption(key,name);
            }
            add(right,note(Art.INFO,"Включите ожидание на устройстве, куда отправляете запрос. Разрешение Android появляется на том устройстве, чей экран будет виден.",muted,soft),12);
        }
        add(left,button("Создать код",Art.KEYS,tonal,onTonal,this::send),15);
        add(left,button("Ввести код",Art.TV,soft,primary,this::entry),6);
    }
    private void trustButton(Session s){
        if(s.wired)return;
        if(s.pairKey.isEmpty()||!s.trusted.isEmpty())return;
        boolean known=!Trusted.name(this,s.pairKey).isEmpty();
        if(known&&s.link!=null&&s.link.matches.contains(s.pairKey)){
            add(right,note(Art.LOCK,"Доверенное устройство · "+s.peer,onTonal,tonal),10);return;
        }
        add(right,toggle(Art.TV,"Доверять «"+s.peer+"»",known?"Устройство сохранено. Включите доверие и на втором устройстве.":"Быстрый показ в одной сети. Включите на обоих устройствах.",known,()->{
            if(known)Trusted.forget(this,s.pairKey);
            else{
                Trusted.remember(s);
                if(Standby.running==null&&Trusted.store(this).getBoolean("listen",true))startWaiting();
            }
            redraw();
        }),10);
    }
    private void openHistory(){
        if(Session.active!=null&&Session.active.closed)Session.active.dismiss();
        go(HISTORY);
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
    private LinearLayout option(int kind,String label,String detail,boolean first,boolean last,Runnable click){
        LinearLayout l=row();pad(l,16,13);l.setMinimumHeight(d(70));
        icon(l,kind,primary,24);space(l,14);
        LinearLayout captions=column();add(captions,text(label,16,ink,570),0);
        if(detail!=null&&!detail.isEmpty())add(captions,text(detail,14,muted,400),4);
        l.addView(captions,flex());space(l,9);
        if(click!=null){
            icon(l,Art.DETAIL,muted,21);
            clickable(l,soft,first?26:7,last?26:7,click);
        }else l.setBackground(shape(soft,first?26:7,last?26:7));
        return l;
    }
    private LinearLayout toggle(int kind,String label,String detail,boolean checked,Runnable click){
        LinearLayout l=option(kind,label,detail,true,false,null);
        FrameLayout track=new FrameLayout(this);
        track.setBackground(round(checked?primary:muted,22));
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(d(22),d(22),
                Gravity.CENTER_VERTICAL|(checked?Gravity.END:Gravity.START));
        params.leftMargin=d(4);params.rightMargin=d(4);
        View thumb=new View(this);thumb.setBackground(round(checked?onPrimary:bg,20));
        track.addView(thumb,params);
        l.addView(track,lp(d(50),d(30)));
        l.setContentDescription(label+(checked?", включено":", отключено"));
        if(label.equals(toggled)&&motion()){
            thumb.setTranslationX(d(checked?-20:20));thumb.setScaleX(.76f);thumb.setScaleY(.76f);
            thumb.animate().translationX(0).scaleX(1).scaleY(1).setDuration(305)
                    .setInterpolator(new OvershootInterpolator(1.05f)).start();
            android.animation.ValueAnimator tint=android.animation.ValueAnimator.ofArgb(checked?muted:primary,checked?primary:muted);
            GradientDrawable trackShape=(GradientDrawable)track.getBackground();
            tint.addUpdateListener(a->trackShape.setColor((int)a.getAnimatedValue()));tint.setDuration(195);tint.start();
        }
        clickable(l,soft,26,7,()->{toggled=label;click.run();toggled=null;});return l;
    }
    private void section(LinearLayout col,String title,int gap){
        TextView header=text(title,14,primary,600);pad(header,9,0);add(col,header,gap);
    }
    private Dialog sheet(String title,String summary,java.util.function.BiConsumer<Dialog,LinearLayout> body){
        Dialog dialog=new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content=column();pad(content,22,23);
        scroll.addView(content,new FrameLayout.LayoutParams(MATCH,WRAP));
        scroll.setBackground(round(bg,30));scroll.setClipToOutline(true);
        add(content,text(title,24,ink,700),0);
        if(!summary.isEmpty())add(content,text(summary,15,muted,400),12);
        body.accept(dialog,content);
        dialog.setContentView(scroll);
        Window w=dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setDimAmount(.42f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        appear(scroll,28,0,.94f);
        w.setLayout(Math.min(d(435),d(getResources().getConfiguration().screenWidthDp-30)),WRAP);
        return dialog;
    }
    private void choose(String caption,String key,String[] labels,int selected){
        sheet(caption,"rate".equals(key)?"Верхний предел при передаче экрана. Если устройство не поддерживает выбранную частоту, «flowly» снизит её. На неподвижном экране кадров меньше.":"",(dialog,col)->{
            for(int i=0;i<labels.length;i++){
                final int choice=i;
                LinearLayout item=row();pad(item,16,16);
                item.addView(text(labels[i],16,i==selected?onTonal:ink,550),flex());
                if(i==selected)icon(item,Art.CHECK,onTonal,22);
                clickable(item,i==selected?tonal:soft,i==0?22:7,i==labels.length-1?22:7,()->{
                    prefs.edit().putInt(key,choice).apply();
                    if("quality".equals(key))quality=choice;
                    dialog.dismiss();redraw();
                });
                add(col,item,i==0?20:4);
            }
        });
    }
    private void rename(){
        sheet("Имя устройства","Именно это имя увидит второе устройство. Пустое поле вернёт системное имя.",(dlg,col)->{
            EditText field=new EditText(this);
            field.setHint(Session.systemName(this));field.setHintTextColor(muted);
            field.setTextColor(ink);field.setSingleLine();field.setTextSize(17);
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
            field.setText(prefs.getString("alias",""));field.setSelection(field.length());
            field.setBackground(round(soft,17));pad(field,15,16);add(col,field,18);
            Runnable save=()->{
                String value=field.getText().toString().replaceAll("[\\p{C}\\p{Zl}\\p{Zp}]","").trim();
                prefs.edit().putString("alias",value).apply();discover();dlg.dismiss();redraw();
            };
            field.setImeOptions(EditorInfo.IME_ACTION_DONE);
            field.setOnEditorActionListener((v,a,e)->{save.run();return true;});
            add(col,button("Сохранить",Art.CHECK,primary,onPrimary,save),16);
            add(col,button("Отмена",0,soft,ink,dlg::dismiss),6);
        });
    }
    private void accessibilityInfo(){
        boolean enabled=TouchService.available();
        String info=enabled?
            "Служба «flowly · Управление экраном» включена. Перед каждой трансляцией вы выбираете, разрешать ли управление. Остановить его можно в приложении или в уведомлении.":
            "На устройстве, которым будут управлять, откройте «Специальные возможности» и включите службу «flowly · Управление экраном». Вернитесь сюда и подтвердите управление для конкретного сеанса.";
        sheet("Управление экраном",info+"\n\nСлужба передаёт нажатия и свайпы в Android и выполняет команды «Назад» и «Домой». Доступ к чтению окон ей не нужен. Для просмотра достаточно обычного показа.",(dlg,col)->{
            add(col,button("Спец. возможности",Art.SETTINGS,primary,onPrimary,()->{
                dlg.dismiss();
                try{startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));}
                catch(ActivityNotFoundException e){toast("Откройте «Специальные возможности» в настройках Android.");}
            }),20);
            add(col,button("Закрыть",0,soft,ink,dlg::dismiss),6);
        });
    }
    private void customPalette(){
        sheet("Свой цвет","Введите HEX или сдвиньте ползунки RGB.",(dlg,col)->{
            EditText field=new EditText(this);field.setSingleLine();field.setTextColor(ink);
            int seed=Colors.seed(this,6);field.setText(String.format("#%06X",seed&0xffffff));add(col,field,10);
            View sample=new View(this);sample.setBackground(round(seed,14));col.addView(sample,lp(MATCH,d(44)));
            SeekBar[] rgb=new SeekBar[3];
            for(int i=0;i<3;i++){
                SeekBar b=rgb[i]=new SeekBar(this);b.setMax(255);b.setProgress((seed>>(16-i*8))&255);
                b.setContentDescription(new String[]{"Красный","Зелёный","Синий"}[i]);
                b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                    public void onStartTrackingTouch(SeekBar s){}
                    public void onStopTrackingTouch(SeekBar s){}
                    public void onProgressChanged(SeekBar s,int v,boolean user){if(user)field.setText(String.format("#%02X%02X%02X",rgb[0].getProgress(),rgb[1].getProgress(),rgb[2].getProgress()));}
                });add(col,b,14);
            }
            field.addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                public void onTextChanged(CharSequence s,int a,int b,int c){}
                public void afterTextChanged(Editable s){
                    String hex=s.toString().trim().replace("#","");if(!hex.matches("[A-Fa-f0-9]{6}"))return;
                    int c=Color.parseColor("#"+hex);sample.setBackground(round(c,14));
                    for(int i=0;i<3;i++)rgb[i].setProgress((c>>(16-i*8))&255);
                }
            });
            add(col,button("Применить",Art.CHECK,primary,onPrimary,()->{
                String hex=field.getText().toString().trim().replace("#","");
                if(!hex.matches("[A-Fa-f0-9]{6}")){field.setError("Например #6750A4");return;}
                prefs.edit().putInt("custom",Color.parseColor("#"+hex)).putInt("palette",6).apply();colors=null;dlg.dismiss();redraw();
            }),14);
        });
    }
    volatile Near near;
    LinearLayout nearbyList;
    boolean askingNear,checking;
    int deviceIcon(String kind){return kind.equals("pc")?Art.PC:kind.equals("tablet")?Art.TABLET:Art.PHONE;}
    android.net.wifi.WifiManager.MulticastLock nearbyLock;
    void stopDiscovery(){
        if(near!=null)near.close();near=null;
        if(nearbyLock!=null)try{if(nearbyLock.isHeld())nearbyLock.release();}catch(Exception ignored){}
        nearbyLock=null;
    }
    void discover(){
        stopDiscovery();
        if(medium==2||!prefs.getBoolean("near",true))return;
        try{
            android.net.wifi.WifiManager wifi=getApplicationContext().getSystemService(android.net.wifi.WifiManager.class);
            nearbyLock=wifi.createMulticastLock("Pereliv:near");nearbyLock.setReferenceCounted(false);nearbyLock.acquire();
        }catch(Exception ignored){}
        near=new Near(Trusted.id(this),Session.device(this),getResources().getConfiguration().smallestScreenWidthDp>=600?"tablet":"phone",new Near.Events(){
            public void changed(){handler.post(()->renderNear());}
            public void invite(Near.Peer p,String key){handler.post(()->{
                if(!resumed||near==null||askingNear||Session.active!=null||(page!=HOME&&page!=DEVICES))return;
                if(medium==2)return;
                boolean host=key.equals("R");
                if(!host&&action==SECOND&&!"pc".equals(p.kind))return;
                askingNear=true;
                Dialog request=sheet(host?"Запрос экрана":"Приглашение к просмотру","",(dialog,col)->{
                    add(col,option(deviceIcon(p.kind),p.name,p.ip,true,true,null),16);
                    add(col,text(host?"Устройство хочет видеть ваш экран. Разрешить подключение?":"Вам предлагают посмотреть экран этого устройства.",17,ink,500),16);
                    add(col,text(host?"Дальше вы выберете режим показа и подтвердите его в Android.":"Ваш экран останется скрытым.",14,muted,400),8);
                    add(col,button(host?"Продолжить":"Смотреть экран",host?Art.CAST:Art.SCREEN,primary,onPrimary,()->{
                        dialog.dismiss();connectNear(p,host,key);
                    }),22);
                    add(col,button("Отклонить",Art.CLOSE,soft,ink,dialog::dismiss),8);
                });
                request.setOnDismissListener(dialog->askingNear=false);
            });}
        });
    }
    void connectNear(Near.Peer p,boolean host,String key){
        if(Session.active!=null||near==null)return;
        page=HOME;if(!host)notifyViewer();
        Session s=session(host,host?Near.token():key,p.ip);s.start();
        if(!host)ViewerService.keep(s);
    }
    void nearPanel(LinearLayout col){
        if(medium==2||!prefs.getBoolean("near",true))return;
        section(col,medium==2?"Устройства по кабелю":action==SECOND?"Компьютеры рядом":"Устройства в одной сети",10);nearbyList=column();add(col,nearbyList,4);renderNear();
    }
    void renderNear(){
        if(nearbyList==null||near==null||Session.active!=null||(page!=HOME&&page!=DEVICES))return;
        nearbyList.removeAllViews();
        java.util.Set<String> shown=new java.util.HashSet<>();
        for(Near.Peer p:near.peers.values()){
            
            if(action==SECOND&&!"pc".equals(p.kind))continue;
            if(!shown.add(p.beacon))continue;
            String saved=Trusted.nearby(this,p);
            if(page==HOME&&action!=0){
                add(nearbyList,option(deviceIcon(p.kind),p.name,p.ip,true,true,()->selectPeer(p,saved)),5);
                continue;
            }
            if(!saved.isEmpty()){
                if(page==DEVICES)continue;
                String name=Trusted.name(this,saved);
                add(nearbyList,option(deviceIcon(p.kind),name,"Доверенное устройство · "+p.ip,true,true,()->sheet(name,"Подключение без кода",(dlg,col)->{
                    add(col,button("Показать мой экран",Art.CAST,primary,onPrimary,()->{dlg.dismiss();trustedAction(saved,true);}),12);
                    add(col,button("Запросить экран",Art.SCREEN,tonal,onTonal,()->{dlg.dismiss();trustedAction(saved,false);}),6);
                    add(col,button("Привязать заново по коду",Art.KEYS,soft,ink,()->{dlg.dismiss();entry();}),8);
                })),5);
                continue;
            }
            add(nearbyList,option(deviceIcon(p.kind),p.name,p.ip,true,true,()->sheet(p.name,p.ip,(dlg,col)->{
                add(col,button("Показать мой экран",Art.CAST,primary,onPrimary,()->{dlg.dismiss();connectNear(p,true,"");}),12);
                add(col,button("Запросить экран",Art.SCREEN,soft,ink,()->{dlg.dismiss();if(near!=null){near.request(p.ip,()->handler.post(()->{if(resumed&&Session.active==null)toast("Нет ответа. Проверьте видимость ПК в сети или введите код.");}));toast("Запрос отправлен");}}),6);
            })),5);
        }
        if(nearbyList.getChildCount()==0)add(nearbyList,text(shown.isEmpty()?(medium==2?"Ищем устройства по кабелю…":"Ищем устройства в Wi-Fi…"):"Знакомые устройства в списке ниже.",14,muted,450),5);
    }
    private void updatePrompt(String title,String message,String action,int icon,String cancel,Runnable run){
        sheet(title,message,(dialog,content)->{
            add(content,button(action,icon,primary,onPrimary,()->{
                dialog.dismiss();
                run.run();
            }),18);
            add(content,button(cancel,0,soft,ink,dialog::dismiss),8);
        });
    }
    private final Runnable updateTick=new Runnable(){
        public void run(){
            if(!resumed||isFinishing()||isDestroyed())return;
            if(Session.active==null&&drop==null&&prefs.getBoolean("updates",true)&&System.currentTimeMillis()-prefs.getLong("updateTime",0)>3600000L)update(false);
            handler.postDelayed(this,60000);
        }
    };
    private android.net.Uri pendingInstall;
    private void installUpdate(android.net.Uri uri){
        if(!getPackageManager().canRequestPackageInstalls()){
            pendingInstall=uri;
            prefs.edit().putBoolean("resumeInstall",true).apply();
            try{startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                android.net.Uri.parse("package:"+getPackageName())),928);}
            catch(RuntimeException missing){prefs.edit().remove("resumeInstall").apply();toast("Разрешите установку из flowly Stable в настройках Android");}
            return;
        }
        openDocument(uri,"application/vnd.android.package-archive");
    }
    boolean manualUpdate;
    void update(boolean manual){
        manualUpdate|=manual;
        if(checking){if(manual)toast("Проверка уже идёт");return;}checking=true;
        if(manual)toast("Проверяем GitHub…");

        Lan.work("update",()->{
            try{
                Release r=Release.latest(false);
                prefs.edit().putLong("updateTime",System.currentTimeMillis()).apply();
                if(r==null){handler.post(()->{if(manualUpdate)toast("Новых версий нет");});return;}
                if(manual)handler.post(()->toast("Скачиваем flowly "+r.version+"…"));
                android.net.Uri uri=Inbox.create(this,r.filename);
                java.io.File file=Inbox.items.get(uri);r.download(file);
                android.content.pm.PackageInfo info=getPackageManager().getPackageArchiveInfo(file.getPath(),PackageManager.GET_SIGNATURES);
                android.content.pm.PackageInfo self=getPackageManager().getPackageInfo(getPackageName(),PackageManager.GET_SIGNATURES);
                if(info==null||!getPackageName().equals(info.packageName)||info.versionCode<=self.versionCode||info.signatures==null||!java.util.Arrays.equals(self.signatures,info.signatures)){Inbox.discard(uri);throw new java.io.IOException();}
                handler.post(()->{
                    if(!resumed||isFinishing()||isDestroyed()||Session.active!=null){
                        prefs.edit().putLong("updateTime",0).apply();
                        return;
                    }
                    updatePrompt("flowly "+r.version,"Обновление скачано. Установить сейчас?",
                        "Установить",Art.DOWN,"Позже",
                        ()->installUpdate(uri));
                });
            }catch(Exception e){
                prefs.edit().putLong("updateTime",System.currentTimeMillis()-2700000L).apply();
                handler.post(()->{
                    if(!manualUpdate||!resumed||isFinishing()||isDestroyed())return;
                    updatePrompt("Не удалось обновить flowly",
                        "Не получилось скачать или проверить обновление. Попробуйте позже или откройте страницу релизов на GitHub.",
                        "Открыть GitHub",Art.LINK,"Закрыть",()->{
                            try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(Release.page)));}
                            catch(android.content.ActivityNotFoundException missing){toast("Не найден браузер");}
                        });
                });
            }
            finally{handler.post(()->{checking=false;manualUpdate=false;});}
        });
    }
    private void palette(){
        sheet("Цвета приложения",Build.VERSION.SDK_INT>=31?"«Из обоев» использует системную палитру Material You.":
                Build.VERSION.SDK_INT>=27?"Палитра Material 3 строится по основному цвету обоев.":"Выберите цвет оформления.",(dlg,col)->{
            int selected=prefs.getInt("palette",0);
            for(int i=Build.VERSION.SDK_INT>=27?0:1;i<Colors.NAMES.length;i++){
                final int choice=i;
                int seed=Colors.seed(this,i);
                boolean current=selected==choice||(Build.VERSION.SDK_INT<27&&choice==1&&selected==0);
                LinearLayout item=row();pad(item,15,12);
                View swatch=new View(this);swatch.setBackground(round(seed,25));
                item.addView(swatch,lp(d(30),d(30)));space(item,13);
                item.addView(text(Colors.NAMES[i],16,current?onTonal:ink,550),flex());
                if(current)icon(item,Art.CHECK,onTonal,22);
                clickable(item,current?tonal:soft,18,18,()->{
                    if(choice==6){dlg.dismiss();customPalette();return;}prefs.edit().putInt("palette",choice).apply();
                    dlg.dismiss();redraw();
                });
                add(col,item,i==0?16:4);
            }
        });
    }
    private void settings(){
        scaffold(false,false);
        title("Настройки","",0);
        section(left,"Это устройство",22);
        add(left,option(Art.NAME,"Имя устройства",Session.device(this),true,false,this::rename),9);
        int theme=prefs.getInt("theme",0);
        add(left,option(Art.THEME,"Оформление",THEMES[theme],false,false,
                ()->choose("Оформление","theme",THEMES,theme)),4);
        int paletteIndex=prefs.getInt("palette",0);
        if(paletteIndex==0&&Build.VERSION.SDK_INT<27)paletteIndex=1;
        add(left,option(Art.PALETTE,"Цвета приложения",Colors.NAMES[paletteIndex],false,true,this::palette),4);
        boolean motion=prefs.getBoolean("motion",true);
        add(left,toggle(Art.SPARK,"Анимации","Переходы и иллюстрации",motion,()->{
            prefs.edit().putBoolean("motion",!motion).apply();redraw();
        }),8);
        boolean visible=prefs.getBoolean("near",true);
        add(left,toggle(Art.WIFI,"Видимость в сети","Показывать имя и тип устройства в локальной сети",visible,()->{prefs.edit().putBoolean("near",!visible).apply();discover();redraw();}),5);
        section(left,"Трансляция",20);
        add(left,option(Art.SLIDERS,"Качество видео",QUALITY[quality],true,false,
                ()->choose("Качество видео","quality",QUALITY,quality)),9);
        int rate=FrameRate.index(prefs.getInt("rate",0));
        add(left,option(Art.PLAY,"Частота кадров",RATES[rate],false,false,
                ()->choose("Частота кадров","rate",RATES,rate)),4);
        int direction=prefs.getInt("orientation",0);
        add(left,option(Art.ROTATE,"Ориентация при просмотре",ORIENTATION[direction],false,true,
                ()->choose("Ориентация при просмотре","orientation",ORIENTATION,direction)),4);
        section(right,"Звук",wide?0:20);
        if(Build.VERSION.SDK_INT>=29){
            boolean audio=prefs.getBoolean("audio",false);
            add(right,toggle(Art.SOUND,"Звук приложений","Предлагать передачу звука при подключении",audio,()->{
                prefs.edit().putBoolean("audio",!audio).apply();redraw();
            }),9);
            boolean only=prefs.getBoolean("receiverOnly",true);
            add(right,toggle(Art.SOUND,"Звук только у зрителя","Временно заглушать медиа на отправителе",only,()->{
                prefs.edit().putBoolean("receiverOnly",!only).apply();redraw();
            }),5);
        }else add(right,note(Art.INFO,"Для отправки звука нужен Android 10 или новее. Принимать звук можно и здесь.",onTonal,tonal),9);
        boolean mute=prefs.getBoolean("mute",false);
        add(right,toggle(Art.MUTE,"Начинать без звука","При просмотре трансляций",mute,()->{
            prefs.edit().putBoolean("mute",!mute).apply();redraw();
        }),5);
        section(right,"Удалённое управление",20);
        add(right,option(Art.TOUCH,"Специальные возможности",TouchService.available()?
                "Служба включена · Доступ по запросу":"Как настроить управление",true,true,this::accessibilityInfo),9);
        section(right,"Файлы",20);
        String tree=prefs.getString("saveTree","");
        boolean auto=!tree.isEmpty();
        add(right,toggle(Art.DOWN,"Автосохранение по коду",auto?"Без запроса · "+android.net.Uri.parse(tree).getLastPathSegment():"Выбрать папку один раз для всех следующих приёмов",auto,()->{
            if(auto){
                prefs.edit().remove("saveTree").apply();
                try{getContentResolver().releasePersistableUriPermission(android.net.Uri.parse(tree),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(Exception ignored){}
                redraw();
            }else startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),FOLDER_PICK);
        }),9);
        section(right,"История",20);
        boolean save=History.enabled(this);
        add(right,toggle(Art.HISTORY,"Сохранять историю",save?"На этом устройстве":"Новые сеансы не сохраняются",save,()->{
            prefs.edit().putBoolean("history",!save).apply();redraw();
        }),9);
        add(right,option(Art.TV,"История трансляций","",false,true,this::openHistory),4);
        boolean autoUpdate=prefs.getBoolean("updates",true);
        add(right,toggle(Art.DOWN,"Автообновления","Скачивать новые версии с GitHub",autoUpdate,()->{prefs.edit().putBoolean("updates",!autoUpdate).apply();redraw();}),12);
        add(right,button("Проверить обновления",Art.REFRESH,soft,primary,()->update(true)),6);
        section(right,"О программе",20);
        add(right,option(Art.INFO,"О flowly","Версия, лицензии и сертификат",true,true,this::about),8);
        add(right,center("flowly  ·  2.15",14,muted,450),24);
        TextView credit=center("developed by merwleem :P",14,primary,500);
        credit.setPaintFlags(credit.getPaintFlags()|android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        credit.setMinHeight(d(48));
        credit.setContentDescription("developed by merwleem :P · Открыть профиль в Telegram");
        clickable(credit,Color.TRANSPARENT,24,24,()->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://t.me/merwleem")));}
            catch(android.content.ActivityNotFoundException missing){toast("Не найден Telegram или браузер");}
        });
        add(right,credit,5);
    }
    private void showDocument(String heading,String body){
        sheet(heading,"",(dialog,col)->{
            TextView detail=text(body,14,ink,400);
            detail.setTextIsSelectable(true);detail.setLineSpacing(d(3),1f);
            add(col,detail,14);
            add(col,button("Закрыть",Art.CLOSE,soft,ink,dialog::dismiss),12);
        });
    }
    private void license(String heading,String... files){
        StringBuilder full=new StringBuilder();
        try{
            for(String file:files){
                try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(getAssets().open(file),"UTF-8"))){
                    String line;
                    while((line=reader.readLine())!=null)full.append(line).append('\n');
                }
                full.append('\n');
            }
            showDocument(heading,full.toString().trim());
        }catch(java.io.IOException e){toast("Не удалось открыть документ");}
    }
    private void certificate(){
        try{
            byte[] raw=getPackageManager().getPackageInfo(getPackageName(),PackageManager.GET_SIGNATURES).signatures[0].toByteArray();
            java.security.cert.X509Certificate cert=(java.security.cert.X509Certificate)
                java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(new java.io.ByteArrayInputStream(raw));
            StringBuilder fp=new StringBuilder();
            for(byte b:java.security.MessageDigest.getInstance("SHA-256").digest(raw)){
                if(fp.length()!=0)fp.append(':');fp.append(String.format(Locale.ROOT,"%02X",b&255));
            }
            java.text.DateFormat fmt=java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM);
            showDocument("Сертификат APK",getPackageName()+"\n\nВладелец\n"+cert.getSubjectX500Principal().getName()
              +"\n\nИздатель\n"+cert.getIssuerX500Principal().getName()+"\n\nСрок действия\n"+fmt.format(cert.getNotBefore())+" — "+fmt.format(cert.getNotAfter())
              +"\n\nСерийный номер\n"+cert.getSerialNumber().toString(16)+"\n\nАлгоритм\n"+cert.getSigAlgName()+"\n\nSHA-256\n"+fp);
        }catch(Exception e){toast("Не удалось прочитать сертификат приложения");}
    }
    private void about(){
        sheet("О программе","flowly 2.15  ·  Android\nРазработчик — merwleem",(dlg,col)->{
            add(col,button("Сертификат APK",Art.LOCK,primary,onPrimary,this::certificate),18);
            section(col,"Лицензии и уведомления",20);
            add(col,option(Art.PALETTE,"Material Components 1.13.0","Color Utilities · Apache 2.0",true,false,
                ()->license("Material Components","Material-NOTICE.txt","Material-LICENSE.txt")),8);
            add(col,option(Art.KEYS,"ZXing 3.5.3","Apache 2.0",false,false,
                ()->license("ZXing","ZXing-NOTICE.txt","ZXing-LICENSE.txt")),4);
            add(col,option(Art.LOCK,"Bouncy Castle 1.84","Лицензия Bouncy Castle",false,true,
                ()->license("Bouncy Castle","BouncyCastle-LICENSE.txt")),4);
            section(col,"Подключения",16);
            add(col,text("Идентификатор установки и доверенные пары хранятся на устройстве. В локальной сети видны имя, тип и временная метка устройства. Код и ключи доверия в объявлениях не передаются.",14,muted,400),6);
            add(col,button("Открыть GitHub",Art.LINK,tonal,onTonal,()->{
                try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/merwleem/flowly")));}
                catch(Exception e){toast("Не найден браузер");}
            }),14);
        });
    }
    private void deleteHistory(History.Entry e){
        sheet(e==null?"Очистить историю?":"Удалить запись?",
                e==null?"Данные всех сеансов будут удалены с этого устройства.":
                "Запись о сеансе с устройством «"+e.peer+"» будет удалена.",(dlg,col)->{
            add(col,button("Удалить",Art.BIN,redBox,error,()->{
                if(e==null)History.clear(this);else History.remove(this,e.id);
                dlg.dismiss();redraw();
            }),20);
            add(col,button("Отмена",0,soft,ink,dlg::dismiss),7);
        });
    }
    private void history(){
        scaffold(false,false);
        java.util.ArrayList<History.Entry> entries=History.list(this);
        boolean enabled=History.enabled(this);
        title("История",enabled?"Здесь хранятся последние 100 трансляций на этом устройстве.":"Запись истории отключена в настройках.",Art.HISTORY);
        if(entries.isEmpty()){
            add(right,note(Art.TV,"Здесь появятся имя устройства, время начала и длительность показа.",onTonal,tonal),wide?0:24);
            add(right,button("На главную",Art.BACK,primary,onPrimary,this::home),20);
        } else {
            add(left,button("Очистить историю",Art.BIN,redBox,error,()->deleteHistory(null)),18);
            java.text.SimpleDateFormat date=new java.text.SimpleDateFormat("d MMMM yyyy",new Locale("ru"));
            java.text.SimpleDateFormat hours=new java.text.SimpleDateFormat("HH:mm",Locale.US);
            String day="";
            for(History.Entry e:entries){
                java.util.Date at=new java.util.Date(e.when);
                String heading=date.format(at);
                if(!day.equals(heading)){
                    section(right,heading,day.isEmpty()&&wide?0:20);day=heading;
                }
                LinearLayout line=row();line.setBackground(round(soft,23));pad(line,12,13);
                FrameLayout stamp=new FrameLayout(this);
                stamp.setBackground(round(e.host?tonal:green,e.host?16:30));
                stamp.addView(new Art(this,e.host?Art.CAST:Art.TV,e.host?onTonal:onGreen),
                        new FrameLayout.LayoutParams(d(23),d(23),Gravity.CENTER));
                line.addView(stamp,lp(d(44),d(44)));space(line,12);
                LinearLayout fields=column();
                add(fields,text(e.peer,17,ink,650),0);
                String kind=(e.host?"Показ":"Просмотр")+(e.control?" с управлением":"");
                add(fields,text(kind,14,muted,450),4);
                String interval=hours.format(at)+"  ·  "+(e.seconds>=0?time(e.seconds):"прервано");
                add(fields,text(interval,14,primary,550),4);
                line.addView(fields,flex());
                line.addView(circle(Art.CLOSE,muted,Color.TRANSPARENT,"Удалить запись о "+e.peer,()->deleteHistory(e)),lp(d(46),d(46)));
                add(right,line,8);
            }
        }
        if(!enabled)add(left,button("Настроить историю",Art.SETTINGS,soft,primary,()->go(SETTINGS)),10);
    }

    private void send(){
        if(Session.active!=null)Session.active.dismiss();
        if(Build.VERSION.SDK_INT>=33&&!asked&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            asked=true;prefs.edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},82);
        }
        page=HOME;session(true,"","").start();
    }
    private void entry(){
        if(Session.active!=null)Session.active.dismiss();
        page=ENTRY;initialFocus=true;digits="";redraw();
    }
    private void hideKeys(){
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);
    }
    private void join(){
        digits=pin.getText().toString();
        if(digits.length()!=6){error("Введите все шесть цифр.");pin.requestFocus();return;}
        if(manual){
            address=ip.getText().toString().trim();
            try{Lan.parse(address);}catch(Exception ex){error("Укажите локальный IPv4-адрес телефона.");ip.requestFocus();return;}
        }
        hideKeys();page=HOME;
        notifyViewer();
        session(false,digits,manual?address:"").start();
        ViewerService.keep(Session.active);
    }
    private void error(String msg){pinError.setText(msg);pinError.setVisibility(View.VISIBLE);pinError.announceForAccessibility(msg);}
    private void joinPage(){
        scaffold(false,true);
        title("Введите код","На другом устройстве нажмите «Создать код». Введите здесь шесть цифр.",Art.KEYS);
        LinearLayout card=column();pad(card,16,19);card.setBackground(round(soft,30));
        add(card,text("Код подключения",15,ink,600),0);
        pin=new Art.Pin(this,dark?tonal:0xffffffff,ink,primary);
        pin.setText(digits);pin.setSelection(digits.length());
        pin.setImeOptions(manual?EditorInfo.IME_ACTION_NEXT:EditorInfo.IME_ACTION_DONE);
        pin.setOnEditorActionListener((v,a,e)->{
            if(manual)ip.requestFocus();else join();return true;
        });
        LinearLayout.LayoutParams dims=lp(MATCH,d(68));dims.topMargin=d(14);card.addView(pin,dims);
        if(manual){
            ip=new EditText(this);
            ip.setHint("Например, 192.168.1.12");ip.setTextSize(17);ip.setTextColor(ink);ip.setHintTextColor(muted);
            ip.setSingleLine();ip.setText(address);ip.setSelection(address.length());
            ip.setInputType(InputType.TYPE_CLASS_PHONE);
            ip.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789."));ip.setRawInputType(InputType.TYPE_CLASS_PHONE);
            ip.setFilters(new InputFilter[]{new InputFilter.LengthFilter(15)});
            ip.setImeOptions(EditorInfo.IME_ACTION_DONE);ip.setOnEditorActionListener((v,a,e)->{join();return true;});
            pad(ip,14,15);ip.setBackground(round(dark?tonal:0xffffffff,16));
            add(card,text("IP-адрес устройства",15,ink,600),18);add(card,ip,9);
        }
        pinError=text("",14,error,500);pinError.setVisibility(View.GONE);add(card,pinError,10);
        add(right,card,wide?0:22);
        add(right,button("Подключиться",Art.ARROW,primary,onPrimary,this::join),16);
        add(right,button(manual?"Искать автоматически":"Ввести IP вручную",Art.WIFI,Color.TRANSPARENT,primary,()->{
            digits=pin.getText().toString();if(ip!=null)address=ip.getText().toString().trim();
            manual=!manual;initialFocus=true;redraw();
        }),4);
        add(right,center("Ваше устройство  ·  "+Session.device(this),14,muted,450),6);
        if(initialFocus){
            initialFocus=false;
            EditText field=manual&&digits.length()==6?ip:pin;
            field.requestFocus();
            field.postDelayed(()->{if(field.isAttachedToWindow())getSystemService(InputMethodManager.class).showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);},180);
        }
    }
    private void offer(Session s){
        scaffold(false,false);
        if(s.pin.length()==32&&s.trusted.isEmpty()){
            title("Приглашение отправлено","Ожидаем ответа устройства "+s.manual,Art.WIFI);
            add(right,button("Отмена",Art.CLOSE,soft,ink,this::home),16);return;
        }
        if(!s.trusted.isEmpty()){
            if(s.reverse){
                title("Запрос экрана","Устанавливаем соединение с «"+s.peer+"»…",Art.TV);
                add(right,button("Отмена",Art.CLOSE,soft,ink,this::home),16);return;
            }
            title(s.joined?"Подключено":"Приглашаем «"+s.peer+"»",s.joined?"Откройте «flowly» на принимающем устройстве.":"На втором устройстве должно быть включено ожидание в одной сети Wi-Fi.",Art.CAST);
            add(right,button("Отмена",Art.CLOSE,soft,ink,this::home),16);return;
        }
        if(s.wired)title("Код USB","На ПК откройте flowly → Проводное. Введите код и подтвердите отладку на Android.",Art.LINK);
        else title("Код подключения","На втором устройстве выберите «Ввести код» и введите этот код.",Art.CAST);
        LinearLayout card=column();pad(card,14,22);card.setBackground(round(tonal,34));
        TextView code=center(s.pin.substring(0,3)+" "+s.pin.substring(3),54,onTonal,700);
        code.setTextDirection(View.TEXT_DIRECTION_LTR);code.setLetterSpacing(.035f);code.setSingleLine();
        code.setAutoSizeTextTypeUniformWithConfiguration(26,56,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        code.setContentDescription(s.pin.replaceAll("(.)","$1 "));
        card.addView(code,lp(MATCH,d(72)));
        if(entering)appear(code,9,95,.88f);
        clock=center("Код действует ещё 05:00",14,onTonal,500);
        add(card,clock,5);add(right,card,wide?0:22);
        if(s.wired){
            add(right,button("Новый код",Art.REFRESH,soft,ink,this::usbStart),12);
            if(s.host)qualityBar(s);
            add(right,button("Отмена",Art.CLOSE,soft,ink,this::home),10);
            return;
        }
        add(right,button("Новый код",Art.REFRESH,Color.TRANSPARENT,primary,()->{s.dismiss();send();}),2);
        qualityBar(s);
        if(!s.address.isEmpty())add(right,note(Art.WIFI,"IP устройства\n"+s.address,muted,soft),20);
        else add(right,note(Art.WIFI,"Подключитесь к Wi-Fi или включите точку доступа и обновите код.",muted,soft),20);
    }
    private void qualityBar(Session s){
        add(right,text("Качество видео",15,ink,600),12);
        LinearLayout group=row();
        String[] names={"Лёгкое","Обычное","Чёткое"};
        for(int i=0;i<3;i++){
            int index=i;
            if(i!=0)space(group,4);
            TextView label=center(names[i],14,s.quality==i?onPrimary:ink,550);
            label.setMinimumHeight(d(50));pad(label,3,10);
            label.setSelected(s.quality==i);
            clickable(label,s.quality==i?primary:soft,s.quality==i?30:14,s.quality==i?30:14,()->{
                quality=index;s.quality=index;
                prefs.edit().putInt("quality",index).apply();redraw();
            });
            group.addView(label,flex());
        }
        add(right,group,10);
        LinearLayout rates=row();
        for(int i=0;i<FrameRate.RATES.length;i++){
            int index=i;
            boolean selected=s.rateIndex==index;
            if(i!=0)space(rates,4);
            TextView speed=center(FrameRate.RATES[i]+" к/с",14,selected?onTonal:ink,600);
            speed.setMinimumHeight(d(48));speed.setSelected(selected);
            clickable(speed,selected?tonal:soft,selected?28:14,selected?28:14,()->{
                if(s.rateIndex!=index){
                    prefs.edit().putInt("rate",index).apply();
                    s.rateIndex=index;redraw();
                }
            });
            rates.addView(speed,flex());
        }
        add(right,rates,6);
    }
    private void ask(Session s){
        scaffold(false,false);
        title("Вы хотите демонстрировать экран устройству «"+s.peer+"»?",
                "Сверьте имя на втором устройстве. Разрешайте доступ только тому, кому доверяете.",Art.TV);
        if(!s.canControl())add(right,note(Art.INFO,"Для управления обновите приложение на обоих устройствах.",onTonal,tonal),wide?0:20);
        if(s.canControl()&&Build.VERSION.SDK_INT>=29){
            add(right,toggle(Art.SOUND,"Звук приложений",s.sendAudio?"Медиа и игры · Без микрофона":"Выключен для этого показа",
                    s.sendAudio,()->{s.sendAudio=!s.sendAudio;redraw();}),wide?0:16);
            if(s.sendAudio)add(right,toggle(Art.SOUND,"Звук только у зрителя","Заглушить медиа на этом устройстве до конца показа",s.receiverOnly,()->{
                s.receiverOnly=!s.receiverOnly;redraw();
            }),6);
        }
        trustButton(s);
        add(right,button("Только показ",Art.CAST,primary,onPrimary,()->consent(s,false)),wide?10:14);
        if(s.canControl())add(right,button("Показ и управление",Art.TOUCH,tonal,onTonal,()->{
            if(!TouchService.available()){accessibilityInfo();return;}
            sheet("Разрешить управление?","Устройство «"+s.peer+"» увидит весь экран и сможет нажимать кнопки, листать страницы и открывать приложения. Не вводите пароли во время сеанса. Разрешение действует до отключения.",(dlg,col)->{
                add(col,button("Разрешить на этот раз",Art.CHECK,primary,onPrimary,()->{
                    dlg.dismiss();consent(s,true);
                }),20);
                add(col,button("Отмена",0,soft,ink,dlg::dismiss),8);
            });
        }),8);
        add(right,button("Отклонить",Art.CLOSE,redBox,error,()->s.end("Вы отклонили запрос. Экран не передавался.",Link.DENY)),8);
    }
    private void consent(Session s,boolean control){
        if(s.closed||s.phase!=ASK||s!=Session.active)return;
        if(control&&(!s.canControl()||!TouchService.available())){accessibilityInfo();return;}
        if(s.sendAudio&&Build.VERSION.SDK_INT>=29&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            if(!s.trusted.isEmpty()){
                permissionSession=s.id;permissionControl=false;
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},83);
                return;
            }
            sheet("Передавать звук приложений?","Android запросит разрешение на запись звука. «flowly» передаёт только воспроизведение медиа и игр, которым разрешён захват. Микрофон не используется.",(dlg,col)->{
                add(col,button("Продолжить",Art.SOUND,primary,onPrimary,()->{
                    dlg.dismiss();
                    if(Session.active!=s||s.closed||s.phase!=ASK)return;
                    permissionSession=s.id;permissionControl=control;
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},83);
                }),18);
                add(col,button("Показ без звука",Art.MUTE,soft,ink,()->{
                    dlg.dismiss();s.sendAudio=false;consent(s,control);
                }),6);
            });
            return;
        }
        s.allowInput=control;consentId=s.id;s.permit();
        try{
            MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
            Intent request=control&&Build.VERSION.SDK_INT>=34?
                    manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):
                    manager.createScreenCaptureIntent();
            startActivityForResult(request,CAPTURE);
        }catch(Exception e){s.end("Захват экрана недоступен на этом устройстве.",Link.DENY);}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==85){
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startWaiting();
            else {toast("Для фоновых приглашений нужны уведомления");redraw();}
            return;
        }
        Session s=Session.active;
        if(code!=83||s==null||s.id!=permissionSession||s.closed||s.phase!=ASK)return;
        permissionSession=0;
        if(results.length==0||results[0]!=PackageManager.PERMISSION_GRANTED){
            s.sendAudio=false;toast("Нет разрешения на звук. Доступен показ без звука.");
            if(!s.trusted.isEmpty())consent(s,false);else redraw();return;
        }
        consent(s,permissionControl);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==928){
            prefs.edit().remove("resumeInstall").apply();
            android.net.Uri uri=pendingInstall;pendingInstall=null;
            if(!getPackageManager().canRequestPackageInstalls()){toast("Установка не разрешена");return;}
            if(uri!=null&&Inbox.items.containsKey(uri))installUpdate(uri);
            else handler.post(()->update(true));
            return;
        }
        if(requestCode==FOLDER_PICK){
            if(resultCode==RESULT_OK&&data!=null&&data.getData()!=null){
                try{
                    getContentResolver().takePersistableUriPermission(data.getData(),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    prefs.edit().putString("saveTree",data.getData().toString()).apply();
                    toast("Следующие файлы будут сохраняться автоматически");redraw();
                }catch(Exception ex){toast("Выберите локальную папку с доступом для записи");}
            }
            return;
        }
        if(requestCode==PICK){if(resultCode==RESULT_OK&&data!=null&&page==FILES)selected(data);return;}
        if(requestCode==SAVE){
            Drop target=saving;saving=null;
            if(target!=null&&target==drop&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null)target.export(data.getData());
            return;
        }
        Session s=Session.active;
        if(requestCode!=CAPTURE||s==null||s.phase!=PERMIT||s.id!=consentId||s.closed)return;
        if(resultCode!=RESULT_OK||data==null){s.end("Показ отменён. Экран не передавался.",Link.DENY);return;}
        try{
            startForegroundService(new Intent(this,ScreenService.class).putExtra("id",s.id).putExtra("consent",data));
        }catch(Exception e){s.end("Не удалось запустить показ. Вернитесь в приложение и попробуйте ещё раз.",Link.DENY);}
    }
    private void desktopMode(Session s){
        scaffold(false,false);
        title("Как подключиться?", "Компьютер «"+s.peer+"»",Art.PC);
        add(right,button("Повтор экрана",Art.CAST,primary,onPrimary,()->s.chooseDisplay(false)),wide?0:24);
        add(right,text("Смотрите то же, что на основном экране компьютера.",15,muted,400),8);
        add(right,button("Второй монитор",Art.TV,tonal,onTonal,()->s.chooseDisplay(true)),24);
        add(right,text("Отдельный рабочий стол Windows. Перетащите сюда окно с ПК. Для этого режима нужен Virtual Display Driver из комплекта flowly.",15,muted,400),8);
        if(s.adaptive()){
            boolean compat=prefs.getBoolean("pcCompatible",false);
            add(right,toggle(Art.SLIDERS,"Совместимый режим","Если вместо рабочего стола чёрный экран. Частота кадров будет ниже.",compat,()->{
                prefs.edit().putBoolean("pcCompatible",!compat).apply();redraw();
            }),18);
        }
        add(right,button("Отмена",Art.CLOSE,soft,ink,this::home),24);
    }
    private void waiting(Session s){
        scaffold(false,false);
        String h="Готовим код",sub="Оставьте приложение открытым.";
        if(s.phase==SEARCH){h="Ищем устройство";sub="Оба устройства должны быть в одной сети Wi-Fi.";}
        if(s.wired&&(s.phase==SEARCH||s.phase==START)){h="Готовим USB";sub="Откройте «Проводное» в flowly на компьютере.";}
        if(s.phase==CHECK){h="Проверяем код";sub="Устанавливаем защищённое соединение.";}
        if(s.phase==PENDING){h="Ждём разрешения";sub="Подтвердите показ на устройстве «"+s.peer+"» и разрешите захват экрана в Android.";}
        if(s.nearby()&&(s.phase==START||s.phase==CHECK||s.phase==SEARCH)){
            h=s.host?"Отправляем приглашение":s.wired?"Подключаемся по кабелю":"Подключаемся по Wi-Fi";
            sub="Устройство · "+s.manual;
        }
        if(!s.trusted.isEmpty()&&s.phase==START)h="Отправляем приглашение";
        if(!s.trusted.isEmpty()&&s.phase==CHECK){h="Подключаемся к «"+s.peer+"»";sub="Откройте приложение на разблокированном экране.";}
        if(s.reverse&&s.phase==SEARCH){h="Запрашиваем экран";sub="Ждём ответа от «"+s.peer+"».";}
        if(s.reverse&&s.phase==START){h="Запрос экрана";sub="Подключаемся к «"+s.peer+"».";}
        if(s.phase==PENDING&&!s.trusted.isEmpty())sub="Ожидаем разрешения Android на устройстве «"+s.peer+"».";
        if(s.phase==PENDING&&s.desktop()){
            h=s.extended?"Подключаем второй монитор":"Ждём разрешения";
            sub="Подтвердите подключение на компьютере «"+s.peer+"».";
        }
        if(s.phase==ASK&&!s.trusted.isEmpty()){
            h=s.reverse?"Запрос от «"+s.peer+"»":"Показ для «"+s.peer+"»";
            sub="Android запросит разрешение на передачу вашего экрана. Управление выключено.";
            handler.post(this::unlockViewer);
        }
        if(s.phase==PERMIT){h="Подтвердите показ";sub="Выберите, что показывать на устройстве «"+s.peer+"», и нажмите системную кнопку запуска.";}
        Art pulse=new Art(this,Art.PULSE,accent);pulse.palette=colors;left.addView(pulse,lp(d(96),d(96)));
        TextView headline=text(h,wide?38:32,ink,700);add(left,headline,22);add(left,text(sub,16,muted,400),10);
        if(!s.host)add(right,note(Art.TV,"Ваше устройство\n"+s.name,onTonal,tonal),wide?0:25);
        if(s.phase==PENDING&&!s.wired)trustButton(s);
        add(right,button("Отмена",Art.CLOSE,soft,ink,this::home),22);
    }
    private void live(Session s){
        scaffold(false,false);
        title(s.allowInput?"Показ и управление":"Идёт показ",s.allowInput?
                "Устройство «"+s.peer+"» может управлять экраном. Отключите управление здесь или в уведомлении.":
                "Вы можете свернуть приложение. Остановить показ можно здесь или в уведомлении.",s.allowInput?Art.TOUCH:Art.CAST);
        LinearLayout info=column();info.setBackground(round(green,32));pad(info,18,22);
        clock=center(time((SystemClock.elapsedRealtime()-s.liveAt)/1000),40,onGreen,650);
        add(info,clock,0);add(info,center("Смотрит  ·  "+s.peer,16,onGreen,550),8);
        resolution=center("",14,onGreen,450);add(info,resolution,6);resized();
        add(right,info,wide?0:18);
        if(s.allowInput)add(right,button("Запретить управление",Art.LOCK,tonal,onTonal,s::revoke),12);
        if(!s.allowInput&&!s.trusted.isEmpty()&&s.canControl()){
            add(right,button("Разрешить управление",Art.TOUCH,tonal,onTonal,()->{
                if(!TouchService.available()){accessibilityInfo();return;}
                sheet("Разрешить управление?","«"+s.peer+"» сможет управлять вашим устройством до завершения этого показа.",(dlg,col)->{
                    add(col,button("Разрешить на этот раз",Art.CHECK,primary,onPrimary,()->{
                        dlg.dismiss();
                        if(Session.active!=s||s.closed||s.phase!=LIVE)return;
                        if(s.service==null||!s.service.matchesScreen(TouchService.realSize(getSystemService(WindowManager.class)))){
                            toast("Для управления запустите показ всего экрана");return;
                        }
                        s.allowInput=true;s.service.refreshNotice(s);redraw();
                    }),15);
                    add(col,button("Отмена",0,soft,ink,dlg::dismiss),8);
                });
            }),10);
        }
        if(s.sendAudio)add(right,toggle(Art.SOUND,"Звук только у зрителя","Если звук пропал у зрителя, отключите этот режим",s.receiverOnly,()->{
            s.receiverOnly=!s.receiverOnly;s.sound.localPolicy();redraw();
        }),8);
        if(s.sendAudio)add(right,button("Отключить звук",Art.MUTE,tonal,onTonal,s::stopSound),8);
        qualityBar(s);
        add(right,button("Свернуть приложение",Art.PHONE,primary,onPrimary,()->moveTaskToBack(true)),22);
        add(right,button("Остановить показ",Art.STOP,redBox,error,()->s.end(Session.ENDED,Link.END)),8);
    }
    private void finished(Session s){
        scaffold(false,false);
        boolean normal=s.liveAt!=0;
        title(normal?"Показ завершён":"Нет подключения",s.result,normal?Art.CHECK:Art.INFO);
        if(normal&&!s.wired)trustButton(s);
        if(normal)add(right,note(Art.TV,s.peer+"  ·  "+time((s.finishedAt-s.liveAt)/1000),onTonal,tonal),wide?0:24);
        if(s.wired)add(right,button("Подключиться по USB",Art.LINK,primary,onPrimary,this::usbStart),14);
        else if(!s.trusted.isEmpty())add(right,button("Мои устройства",Art.TV,primary,onPrimary,()->{s.dismiss();go(DEVICES);}),wide&&!normal?0:24);
        else if(s.nearby())add(right,button("Устройства рядом",Art.WIFI,primary,onPrimary,()->{
            s.dismiss();go(DEVICES);
        }),wide&&!normal?0:24);
        else add(right,button(s.host?"Создать новый код":"Ввести код ещё раз",Art.REFRESH,primary,onPrimary,s.host?this::send:this::entry),wide&&!normal?0:24);
        if(normal)add(right,button("История трансляций",Art.HISTORY,tonal,onTonal,this::openHistory),9);
        add(right,button("На главную",Art.BACK,soft,ink,this::home),9);
    }
    private void guide(){
        scaffold(false,false);
        title("Как подключиться","Откройте flowly на обоих устройствах. Выберите Wi-Fi или соедините ПК с Android и включите отладку по USB. Затем выберите действие и устройство.",Art.HELP);
        add(right,note(Art.CAST,"На устройстве, экран которого хотите передать, нажмите «Создать код».",onTonal,tonal),wide?0:22);
        add(right,note(Art.KEYS,"На втором устройстве нажмите «Ввести код» и введите код. Если поиск не сработал, укажите IP с экрана кода.",ink,soft),7);
        add(right,note(Art.CHECK,"Сверьте имя, выберите «Только показ» или «Показ и управление» и разрешите захват экрана в Android.",onGreen,green),7);
        add(right,note(Art.ROTATE,"Коснитесь видео, чтобы открыть меню. Кнопка поворота меняет ориентацию просмотра.",ink,soft),7);
        add(right,note(Art.TOUCH,"Для управления заранее включите службу в настройках передающего устройства. На принимающем нажмите значок касания. В альбомном режиме кнопки размещаются на свободном поле.",onTonal,tonal),7);
        add(right,text("Передача звука доступна с Android 10. Некоторые приложения могут запрещать запись видео или звука. Блокировка передающего устройства останавливает показ.",14,muted,400),17);
        add(right,button("Понятно",Art.CHECK,primary,onPrimary,this::back),18);
    }
    private Dialog desktopGuide;
    private void showDesktopGuide(Session s){
        if(!s.desktop()||Session.active!=s||s.closed||watch==null||isFinishing()||isDestroyed()||desktopGuide!=null)return;
        wheelUsed=true;
        desktopGuide=sheet("Управление компьютером","На ПК выберите «Показ и управление». На планшете нажмите значок касания, чтобы включить мышь.",(dlg,col)->{
            add(col,option(Art.TOUCH,"Клик и двойной клик","Коснитесь один или два раза. Долгое нажатие или касание двумя пальцами — правая кнопка.",true,false,null),16);
            add(col,option(Art.ARROW,"Перетаскивание","Ведите одним пальцем, затем отпустите.",false,false,null),4);
            add(col,option(Art.DOWN,"Прокрутка","Ведите двумя пальцами вверх или вниз.",false,false,null),4);
            add(col,option(Art.EXPAND,"Масштаб","Сведите или разведите два пальца. Работает в программах с поддержкой Ctrl и колеса мыши.",false,true,null),4);
            add(col,text("Стрелка — Esc, домик — показать рабочий стол. Кнопка с ползунками возвращает панель.",14,muted,450),14);
            add(col,button("Понятно",Art.CHECK,primary,onPrimary,dlg::dismiss),18);
        });
        desktopGuide.setOnDismissListener(d->{desktopGuide=null;if(Session.active==s&&!s.closed)prefs.edit().putBoolean("pcGuide23",true).apply();});
    }
    private void viewer(Session s){
        sliding=false;dock=0;rail=null;side=false;barTap=false;
        driving=false;wheelUsed=false;manualRotation=false;inputSeen=false;
        watch=new FrameLayout(this);watch.setBackgroundColor(Color.BLACK);
        root.addView(watch,new FrameLayout.LayoutParams(MATCH,MATCH));
        display=new FrameLayout(this);
        SurfaceView videoSurface=new SurfaceView(this);
        display.addView(videoSurface,new FrameLayout.LayoutParams(MATCH,MATCH));
        still=new ImageView(this);still.setScaleType(ImageView.ScaleType.FIT_XY);
        display.addView(still,new FrameLayout.LayoutParams(MATCH,MATCH));
        videoSurface.getHolder().addCallback(new SurfaceHolder.Callback(){
            public void surfaceCreated(SurfaceHolder holder){
                s.attach(holder.getSurface());
                if(Build.VERSION.SDK_INT>=30)try{
                    s.surface.setFrameRate(s.extended?120f:60f,Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
                }catch(RuntimeException ignored){}
            }
            public void surfaceChanged(SurfaceHolder holder,int f,int w,int h){s.attach(holder.getSurface());}
            public void surfaceDestroyed(SurfaceHolder holder){
                s.detach(holder.getSurface());
            }
        });
        watch.addView(display,new FrameLayout.LayoutParams(MATCH,MATCH,Gravity.CENTER));
        if(s.desktop()){
            pictureStatus=center(s.extended?"Подключаем второй монитор…":"Получаем изображение с ПК…",16,Color.WHITE,500);
            pictureStatus.setBackground(round(overlayPanel,24));pad(pictureStatus,18,14);
            watch.addView(pictureStatus,new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.CENTER));
        }
        watch.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)fitVideo();});
        watch.setOnClickListener(v->{wheelUsed=true;fullscreen(!full);});
        watch.setMotionEventSplittingEnabled(false);
        watch.setOnTouchListener(new RemoteInput(s));
        topWatch=row();pad(topWatch,8,10);
        LinearLayout top=row();top.setBackground(round(overlayPanel,30));pad(top,14,10);
        icon(top,Art.CAST,accent,20);space(top,9);
        TextView name=text(s.peer,15,Color.WHITE,600);
        name.setMaxLines(1);name.setMaxWidth(d(144));name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout identity=column();top.addView(identity);
        identity.addView(name);space(top,11);
        resolution=text("",12,accent,500);identity.addView(resolution);
        updateStats(s,SystemClock.elapsedRealtime());
        clock=center("00:00",14,accent,550);top.addView(clock);
        top.setClickable(true);topWatch.addView(top);space(topWatch,7);
        soundControl=new FrameLayout(this);topWatch.addView(soundControl,lp(d(46),d(46)));
        audioChanged();
        watch.addView(topWatch,new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        controls=row();pad(controls,6,9);controls.setGravity(Gravity.CENTER);
        controls.setClickable(true);
        watch.addView(controls,new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM));
        navigation=row();navigation.setGravity(Gravity.CENTER);pad(navigation,8,6);
        navigation.setBackground(round(overlayPanel,30));
        navigation.addView(circle(Art.BACK,Color.WHITE,overlay,s.desktop()?"Esc":"Назад на другом устройстве",
                ()->sendNavigation(s,Touch.BACK)),lp(d(46),d(46)));
        space(navigation,6);
        navigation.addView(circle(Art.HOME,Color.WHITE,overlay,s.desktop()?"Рабочий стол":"Домой на другом устройстве",
                ()->sendNavigation(s,Touch.HOME)),lp(d(46),d(46)));
        FrameLayout.LayoutParams navParams=new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        navParams.bottomMargin=d(72);watch.addView(navigation,navParams);
        floating=circle(Art.SLIDERS,overlayText,accent,"Показать кнопки управления",()->fullscreen(false));
        FrameLayout.LayoutParams floatParams=new FrameLayout.LayoutParams(d(48),d(48),Gravity.END|Gravity.CENTER_VERTICAL);
        floatParams.rightMargin=d(8);watch.addView(floating,floatParams);
        controlBar(s);
        appear(topWatch,-18,0,.96f);appear(controls,24,55,.94f);
        if(s.inputGrant!=0)inputChanged();
        if(s.desktop())watch.postDelayed(()->{
            if(s.inputGrant!=0&&!s.awaitingPicture&&!prefs.getBoolean("pcGuide23",false))showDesktopGuide(s);
        },3500);
        // Do not trigger Android's immersive-mode overlay during a desktop codec switch.
        if(!s.desktop())watch.postDelayed(()->{if(Session.active==s&&s.phase==WATCH&&!full&&!wheelUsed)fullscreen(true);},5600);
        watch.post(this::resized);
    }
    @Override public void audioChanged(){
        Session s=Session.active;
        if(s==null||s.phase!=WATCH||soundControl==null)return;
        soundControl.removeAllViews();
        soundControl.setVisibility(s.remoteAudio?View.VISIBLE:View.GONE);
        if(!s.remoteAudio)return;
        soundControl.addView(circle(s.muted?Art.MUTE:Art.SOUND,s.muted?Color.WHITE:accent,overlay,
                s.muted?"Включить звук":"Выключить звук",()->{
                    wheelUsed=true;
                    s.sound.mute(!s.muted);audioChanged();
                    toast(s.muted?"Звук выключен":"Звук включён");
                }),new FrameLayout.LayoutParams(MATCH,MATCH));
    }
    private void sendNavigation(Session s,int kind){
        if(driving&&s.inputGrant!=0)s.sendTouch(new Touch(s.inputGrant,kind,0,new float[0]));
    }
    private int dock;
    private ScrollView rail;
    private boolean side,barTap,tapValid;
    private float barX,barY;
    private boolean movable(){
        return watch!=null&&display!=null&&display.getWidth()>0&&
            getResources().getConfiguration().smallestScreenWidthDp>=600&&
            watch.getWidth()-display.getWidth()>=d(80);
    }
    private void viewerOptions(Session s){
        wheelUsed=true;
        sheet(s.peer,resolution.getText().toString(),(dlg,col)->{
            section(col,"Размер изображения",12);
            String[] hints={"Весь экран с сохранением пропорций","Без полос, края обрезаются","Без полос, пропорции изменятся"};
            for(int i=0;i<3;i++){
                int choice=i;
                add(col,option(choice==prefs.getInt("screenFit",0)?Art.CHECK:Art.SCREEN,SIZING[i],hints[i],i==0,i==2,()->{
                    prefs.edit().putInt("screenFit",choice).apply();dlg.dismiss();fitVideo();
                }),4);
            }
            if(movable()){
                LinearLayout positions=row();
                String[] labels={"Слева","В центре","Справа"};
                for(int i=0;i<3;i++){
                    int target=i-1;
                    if(i!=0)space(positions,4);
                    TextView item=center(labels[i],14,target==dock?onPrimary:ink,600);
                    clickable(item,target==dock?primary:soft,22,22,()->{dlg.dismiss();dock=target;slideVideo();});
                    positions.addView(item,new LinearLayout.LayoutParams(0,d(48),1));
                }
                add(col,positions,14);
            }
            if(s.adaptive()&&s.extended)add(col,button("Определить монитор",Art.TV,tonal,onTonal,()->{
                dlg.dismiss();s.command(Link.IDENTIFY);
            }),10);
            if(s.adaptive()&&!s.compatibility)add(col,button("Перейти в совместимый режим",Art.SLIDERS,tonal,onTonal,()->{
                dlg.dismiss();s.fallback();
            }),10);
            if(s.desktop())add(col,button("Жесты для ПК",Art.HELP,tonal,onTonal,()->{dlg.dismiss();showDesktopGuide(s);}),10);
            if(s.remoteAudio)add(col,button(s.muted?"Включить звук":"Выключить звук",s.muted?Art.SOUND:Art.MUTE,tonal,onTonal,()->{
                dlg.dismiss();s.sound.mute(!s.muted);audioChanged();
            }),12);
            add(col,button("Закрыть",Art.CHECK,soft,ink,dlg::dismiss),12);
        });
    }
    private void tool(int type,int fg,int bg,String label,Runnable action){
        int size=d(side?48:50);
        LinearLayout.LayoutParams p=lp(size,size);
        if(controls.getChildCount()>0){if(side)p.topMargin=d(6);else p.leftMargin=d(6);}
        controls.addView(circle(type,fg,bg,label,action),p);
    }
    private void controlBar(Session s){
        if(controls==null||s.phase!=WATCH)return;
        controls.removeAllViews();
        controls.setOrientation(side?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        boolean allow=s.inputGrant!=0;
        tool(Art.ROTATE,Color.WHITE,overlay,"Повернуть экран",()->{
            wheelUsed=true;manualRotation=true;
            requestDirection(getResources().getConfiguration().orientation!=Configuration.ORIENTATION_LANDSCAPE);
        });
        tool(allow?Art.TOUCH:Art.LOCK,allow?overlayText:Color.WHITE,allow?(driving?accent:overlayChip):overlay,
            driving?"Отключить касания":allow?"Управлять":"Только просмотр",()->{
            wheelUsed=true;
            if(s.inputGrant==0){
                toast("Выберите «Показ и управление» на передающем устройстве при подключении.");
                return;
            }
            if(driving&&s.desktop())s.sendTouch(new Touch(s.inputGrant,Touch.CANCEL,0,new float[0]));
            driving=!driving;
            if(driving){
                fullscreen(true);
                toast(s.link.multi?"Управление включено":"Для мультитача обновите оба устройства");
            }else toast("Теперь только просмотр");
            controlBar(s);
        });
        tool(full?Art.MINIMIZE:Art.EXPAND,Color.WHITE,overlay,full?"Выйти из полноэкранного режима":"На весь экран",
            ()->{wheelUsed=true;fullscreen(!full);});
        if(s.desktop()&&!side)tool(Art.SLIDERS,Color.WHITE,overlay,"Параметры просмотра",()->viewerOptions(s));
        if(side){
            tool(Art.SLIDERS,Color.WHITE,overlay,"Параметры просмотра",()->viewerOptions(s));
            if(driving){
                tool(Art.BACK,Color.WHITE,overlay,s.desktop()?"Esc":"Назад на другом устройстве",()->sendNavigation(s,Touch.BACK));
                tool(Art.HOME,Color.WHITE,overlay,s.desktop()?"Рабочий стол":"Домой на другом устройстве",()->sendNavigation(s,Touch.HOME));
            }
        }
        tool(Art.STOP,error,redBox,"Отключиться",()->s.end(Session.ENDED,Link.END));
        updateLayers();
    }
    private void updateLayers(){
        if(topWatch!=null)topWatch.setVisibility(full||side?View.GONE:View.VISIBLE);
        if(controls!=null)controls.setVisibility(full&&!side?View.GONE:View.VISIBLE);
        if(navigation!=null)navigation.setVisibility(driving&&!full&&!side?View.VISIBLE:View.GONE);
        if(floating!=null)floating.setVisibility(driving&&full&&!side?View.VISIBLE:View.GONE);
    }
    private void positionTools(Session s,int gap,int alignment){
        boolean left=alignment>0;
        int available=alignment==0?gap/2:gap;
        int margin=d(6)+(full?(left?leftInset:rightInset):0);
        boolean use=(watch.getWidth()>watch.getHeight()||getResources().getConfiguration().smallestScreenWidthDp>=600)
            &&available>=d(60)+margin;
        if(use!=side){
            ((ViewGroup)controls.getParent()).removeView(controls);
            side=use;
            if(use){
                rail=new ScrollView(this);
                rail.setVerticalScrollBarEnabled(false);
                rail.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
                rail.addView(controls,new FrameLayout.LayoutParams(WRAP,WRAP));
                watch.addView(rail,new FrameLayout.LayoutParams(d(60),WRAP));
            }else{
                watch.removeView(rail);rail=null;
                watch.addView(controls,new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM));
            }
            controlBar(s);
        }
        if(use){
            FrameLayout.LayoutParams a=new FrameLayout.LayoutParams(d(60),WRAP,Gravity.CENTER_VERTICAL|(left?Gravity.LEFT:Gravity.RIGHT));
            if(left)a.leftMargin=margin;else a.rightMargin=margin;
            a.topMargin=a.bottomMargin=d(4);
            rail.setLayoutParams(a);
            rail.setVisibility(View.VISIBLE);rail.setAlpha(1f);
            controls.setVisibility(View.VISIBLE);controls.setAlpha(1f);
            rail.bringToFront();
        }
    }
    private void requestDirection(boolean landscape){
        int choice=landscape?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
        if(getRequestedOrientation()!=choice)setRequestedOrientation(choice);
    }
    @Override public void inputChanged(){
        Session s=Session.active;
        if(s==null||s.phase!=WATCH||watch==null)return;
        if(s.inputGrant!=0&&!inputSeen){
            inputSeen=true;
            fullscreen(false);toast("Доступно управление. Нажмите значок касания.");
        }else if(s.inputGrant==0&&inputSeen){
            driving=false;inputSeen=false;fullscreen(false);toast("Управление отключено на другом устройстве.");
        }
        controlBar(s);
    }
    private final class RemoteInput implements View.OnTouchListener {
        final Session session;
        final float[] pts=new float[Touch.LIMIT*2];
        int n,originX,originY,width,height;
        float startX,startY;
        long grant,down,last;
        boolean streaming,held;
        float lastX,lastY;
        final Runnable refresh=new Runnable(){
            public void run(){
                if(!held)return;
                if(session.closed||!driving||display==null||session.inputGrant!=grant||
                        !hasWindowFocus()||SystemClock.uptimeMillis()-down>30000){
                    lift();return;
                }
                if(count>0)frame(Touch.MOVE,SystemClock.uptimeMillis());else stream(Touch.MOVE,lastX,lastY,SystemClock.uptimeMillis());
            }
        };
        private void lift(){
            if(session.desktop()){
                if(held)session.sendTouch(new Touch(grant,Touch.CANCEL,0,new float[0]));
                handler.removeCallbacks(refresh);count=0;held=false;ignored=true;return;
            }
            if(count>0){frame(Touch.UP,SystemClock.uptimeMillis());count=0;}
            else if(held)stream(Touch.UP,lastX,lastY,SystemClock.uptimeMillis());
            ignored=true;
        }
        private void stream(int kind,float x,float y,long when){
            int dt=(int)Math.max(1,Math.min(24,when-last));
            session.sendTouch(new Touch(grant,kind,kind==Touch.START?1:dt,new float[]{Touch.unit(x,originX,width),Touch.unit(y,originY,height)}));
            last=when;lastX=x;lastY=y;
            held=kind!=Touch.UP;
            handler.removeCallbacks(refresh);
            if(held&&session.link.holdUpdates)handler.postDelayed(refresh,110);
        }
        final int[] ids=new int[Touch.MAX];
        final float[] coordinates=new float[2*Touch.MAX];
        int count;
        private void frame(int kind,long when){
            int dt=(int)Math.max(1,Math.min(24,when-last));
            session.sendTouch(new Touch(grant,kind,dt,java.util.Arrays.copyOf(coordinates,2*count)));
            last=when;held=kind!=Touch.UP;
            handler.removeCallbacks(refresh);
            if(held)handler.postDelayed(refresh,110);
        }
        private void multi(MotionEvent e){
            int event=e.getActionMasked(),index=e.getActionIndex();
            int kind=Touch.MOVE,removed=-1;
            if(event==MotionEvent.ACTION_DOWN||event==MotionEvent.ACTION_POINTER_DOWN){
                float x=e.getX(index),y=e.getY(index);
                if(count==Touch.MAX||x<originX||y<originY||x>=originX+width||y>=originY+height)return;
                kind=count==0?Touch.START:Touch.ADD;
                ids[count++]=e.getPointerId(index);
            }else if(event==MotionEvent.ACTION_UP||event==MotionEvent.ACTION_POINTER_UP){
                for(int i=0;i<count;i++)if(ids[i]==e.getPointerId(index))removed=i;
                if(removed<0)return;
                kind=count==1?Touch.UP:Touch.REMOVE+removed;
            }else if(event!=MotionEvent.ACTION_MOVE||e.getEventTime()-last<8)return;
            for(int i=0;i<count;i++){
                int k=e.findPointerIndex(ids[i]);
                if(k<0){lift();return;}
                coordinates[i*2]=Touch.unit(e.getX(k),originX,width);
                coordinates[i*2+1]=Touch.unit(e.getY(k),originY,height);
            }
            frame(kind,e.getEventTime());
            if(removed>=0){
                int remaining=--count-removed;
                System.arraycopy(ids,removed+1,ids,removed,remaining);
                System.arraycopy(coordinates,(removed+1)*2,coordinates,removed*2,remaining*2);
                if(count==0)ignored=true;
            }
        }
        boolean inside,moved,ignored,forwardGesture,blocked;
        RemoteInput(Session s){session=s;}
        private void addPoint(float x,float y){
            float a=Touch.unit(x,originX,width),b=Touch.unit(y,originY,height);
            if(n>=pts.length)n=pts.length-2;
            pts[n++]=a;pts[n++]=b;
        }
        @Override public boolean onTouch(View v,MotionEvent e){
            int event=e.getActionMasked();
            // The same handler must receive the entire gesture. Let View handle
            // both DOWN and UP for local taps so it can toggle the viewing toolbar.
            if(event==MotionEvent.ACTION_DOWN&&held)lift();
            if(event==MotionEvent.ACTION_DOWN)blocked=sliding;
            if(blocked)return true;
            if(event==MotionEvent.ACTION_DOWN){
                barTap=movable()&&(e.getX()<display.getLeft()||e.getX()>=display.getRight());
                barX=e.getX();barY=e.getY();tapValid=true;
            }
            if(barTap){
                if(e.getPointerCount()>1||Math.hypot(e.getX()-barX,e.getY()-barY)>ViewConfiguration.get(MainActivity.this).getScaledTouchSlop())tapValid=false;
                if(event==MotionEvent.ACTION_UP&&tapValid&&movable()){
                    int gap=watch.getWidth()-display.getWidth();
                    if(dock==0)dock=barX<display.getLeft()?-1:1;
                    else{
                        float part=(barX-(dock<0?display.getRight():0))/gap;
                        dock=part<.5f&&dock>0?-1:part>=.5f&&dock<0?1:0;
                    }
                    slideVideo();
                }
                return true;
            }
            if(event==MotionEvent.ACTION_DOWN)forwardGesture=driving&&display!=null&&session.inputGrant!=0;
            if(!forwardGesture)return false;
            if(event==MotionEvent.ACTION_DOWN){
                ignored=false;moved=false;
                startX=e.getX();startY=e.getY();originX=display.getLeft();originY=display.getTop();
                width=display.getWidth();height=display.getHeight();
                inside=startX>=originX&&startY>=originY&&startX<originX+width&&startY<originY+height;
                grant=session.inputGrant;down=e.getEventTime();n=0;
                addPoint(startX,startY);
                streaming=inside&&session.link.liveGestures;
                if(streaming){last=down;if(session.link.multi)multi(e);else stream(Touch.START,startX,startY,down);}
                return true;
            }
            if(event==MotionEvent.ACTION_CANCEL||(!session.link.multi&&event==MotionEvent.ACTION_POINTER_DOWN)){
                if(streaming&&!ignored)lift();
                ignored=true;
            }
            if(ignored||!driving||display==null||session.inputGrant!=grant||session.closed)return true;
            if(width!=display.getWidth()||height!=display.getHeight()||originX!=display.getLeft()||originY!=display.getTop()){
                if(streaming)lift();
                ignored=true;return true;
            }
            if(!inside){if(event==MotionEvent.ACTION_UP)fullscreen(!full);return true;}
            if(streaming&&session.link.multi){multi(e);return true;}
            double distance=Math.hypot(e.getX()-startX,e.getY()-startY);
            if(distance>d(5))moved=true;
            if(streaming){
                if(event==MotionEvent.ACTION_MOVE&&moved&&e.getEventTime()-last>=8)
                    stream(Touch.MOVE,e.getX(),e.getY(),e.getEventTime());
                if(event==MotionEvent.ACTION_UP){
                    for(int i=0;i<e.getHistorySize();i++){
                        float hx=e.getHistoricalX(i),hy=e.getHistoricalY(i);
                        if(Math.hypot(hx-lastX,hy-lastY)>d(8)){
                            moved=true;stream(Touch.MOVE,hx,hy,e.getHistoricalEventTime(i));
                        }
                    }
                    stream(Touch.UP,moved?e.getX():startX,moved?e.getY():startY,e.getEventTime());ignored=true;
                }
                return true;
            }
            if(event==MotionEvent.ACTION_MOVE&&moved){
                float x=Touch.unit(e.getX(),originX,width),y=Touch.unit(e.getY(),originY,height);
                if(Math.hypot((x-pts[n-2])*width,(y-pts[n-1])*height)>d(3))addPoint(e.getX(),e.getY());
            }else if(event==MotionEvent.ACTION_UP){
                if(moved)addPoint(e.getX(),e.getY());
                long elapsed=e.getEventTime()-down;
                int duration=(int)Math.max(60,Math.min(1800,elapsed));
                if(!moved&&elapsed<ViewConfiguration.getLongPressTimeout())duration=65;
                session.sendTouch(new Touch(grant,Touch.STROKE,duration,java.util.Arrays.copyOf(pts,n)));
                ignored=true;
            }
            return true;
        }
    }
    private void fullscreen(boolean on){
        boolean changed=full!=on;
        full=on;inset();updateLayers();
        if(changed&&watch!=null&&Session.active!=null&&Session.active.phase==WATCH){
            controlBar(Session.active);watch.post(this::fitVideo);
        }
        if(changed&&motion()){
            if(on&&driving)appear(floating,0,20,.62f);
            if(!on){appear(topWatch,-21,0,.98f);appear(controls,24,0,.95f);appear(navigation,17,50,.92f);}
        }
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController c=getWindow().getInsetsController();
            if(c!=null){
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if(on)c.hide(WindowInsets.Type.systemBars());else c.show(WindowInsets.Type.systemBars());
            }
        }else getWindow().getDecorView().setSystemUiVisibility(on?
                (View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY):0);
    }
    @Override public void resized(){
        Session s=Session.active;
        if(s==null||s.width<=0||s.height<=0)return;
        updateStats(s,SystemClock.elapsedRealtime());
        if(watch!=null&&!manualRotation){
            int pref=prefs.getInt("orientation",0);
            if(pref==1)requestDirection(s.width>s.height);
            if(pref==2)requestDirection(true);
        }
        fitVideo();
    }
    private void updateStats(Session s,long now){
        if(resolution==null||s.width<=0||s.height<=0)return;
        if(pictureStatus!=null)pictureStatus.setVisibility(s.awaitingPicture?View.VISIBLE:View.GONE);
        int fps=s.counter.fps(now);
        String rate=fps<0?"":("  ·  "+fps+" к/с");
        String cap=s.host&&s.encoderFps>0?"  ·  до "+s.encoderFps+" к/с":"";
        String info=s.width+" × "+s.height+rate+cap+(s.compatibility?"  ·  JPEG":"");
        if(!info.contentEquals(resolution.getText()))resolution.setText(info);
    }
    private boolean sliding;
    private void slideVideo(){
        if(display==null||watch==null)return;
        float from=display.getX();
        fitVideo();
        if(!motion()||!movable())return;
        int gap=watch.getWidth()-display.getWidth();
        float delta=from-(dock<0?0:dock>0?gap:gap/2);
        if(Math.abs(delta)<1)return;
        View video=display;
        sliding=true;
        video.setTranslationX(delta);
        video.animate().translationX(0).setStartDelay(0).setDuration(320)
            .setInterpolator(new PathInterpolator(.2f,0f,0f,1f)).withEndAction(()->{
                if(display!=video)return;
                sliding=false;
            }).start();
    }
    private void fitVideo(){
        Session s=Session.active;
        if(s==null||s.width<=0||s.height<=0)return;
        if(watch!=null&&display!=null&&watch.getWidth()>0&&watch.getHeight()>0){
            int[] frame=ScreenFit.size(watch.getWidth(),watch.getHeight(),s.width,s.height,prefs.getInt("screenFit",0));
            int w=frame[0],h=frame[1];
            FrameLayout.LayoutParams a=(FrameLayout.LayoutParams)display.getLayoutParams();
            int gap=watch.getWidth()-w;
            int align=getResources().getConfiguration().smallestScreenWidthDp>=600&&gap>=d(80)?dock:0;
            int gravity=Gravity.CENTER_VERTICAL|(align<0?Gravity.LEFT:align>0?Gravity.RIGHT:Gravity.CENTER_HORIZONTAL);
            if(a.width!=w||a.height!=h||a.gravity!=gravity){
                if(sliding){
                    display.animate().cancel();display.setTranslationX(0);sliding=false;
                    if(rail!=null){rail.setVisibility(View.VISIBLE);rail.setAlpha(1);}
                }
                a.width=w;a.height=h;a.gravity=gravity;display.setLayoutParams(a);
            }
            positionTools(s,gap,align);
        }
    }
    // Keep only a tiny, blurred sample of flowly's UI, never the video surface.
    private Bitmap frostSample(){
        if(root.getWidth()<8||root.getHeight()<8||display!=null)return null;
        int w=Math.max(8,Math.min(240,root.getWidth()/6));
        int h=Math.max(8,Math.min(240,root.getHeight()/6));
        Bitmap sample=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas out=new Canvas(sample);
        out.drawColor(bg);
        out.scale(w/(float)root.getWidth(),h/(float)root.getHeight());
        try{root.draw(out);}catch(RuntimeException unsupported){return null;}
        return Bitmap.createScaledBitmap(sample,Math.max(4,w/3),Math.max(4,h/3),true);
    }
    private void screenTransition(boolean opening,Bitmap sample){
        FrameLayout veil=new FrameLayout(this);
        veil.setBackgroundColor(bg);
        ImageView haze=new ImageView(this);
        if(sample!=null){
            haze.setImageBitmap(sample);
            haze.setScaleType(ImageView.ScaleType.FIT_XY);
            haze.setAlpha(.78f);
            if(Build.VERSION.SDK_INT>=31&&root.isHardwareAccelerated()){
                float blur=Math.max(1,d(12));
                haze.setRenderEffect(RenderEffect.createBlurEffect(blur,blur,Shader.TileMode.CLAMP));
            }
        }
        veil.addView(haze,new FrameLayout.LayoutParams(MATCH,MATCH));
        FrameLayout mark=new FrameLayout(this);
        mark.setBackground(round(tonal,28));
        mark.addView(new Art(this,opening?Art.CAST:Art.CHECK,onTonal),
                new FrameLayout.LayoutParams(d(32),d(32),Gravity.CENTER));
        veil.addView(mark,new FrameLayout.LayoutParams(d(76),d(76),Gravity.CENTER));
        veil.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        root.addView(veil,new FrameLayout.LayoutParams(MATCH,MATCH));
        android.animation.ValueAnimator anim=android.animation.ValueAnimator.ofFloat(0,1);
        anim.setDuration(480);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a->{
            if(veil.getParent()!=root){a.cancel();return;}
            float t=(float)a.getAnimatedValue();
            float u=t*t*(3-2*t);
            float zoom=1+.09f*(opening?u:1-u);
            haze.setScaleX(zoom);haze.setScaleY(zoom);
            float k=.84f+.18f*(float)Math.sin(t*Math.PI);
            mark.setScaleX(k);mark.setScaleY(k);
            mark.setAlpha(Math.min(1,t*7));
            veil.setAlpha(1-u);
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){
                root.removeView(veil);haze.setImageDrawable(null);
            }
        });
        anim.start();
    }

    @Override public void redraw(){
        if(isDestroyed()||isFinishing())return;
        if(pin!=null)digits=pin.getText().toString();
        if(ip!=null)address=ip.getText().toString();
        Session s=Session.active;
        if(s!=null&&tour!=null){tour.dismiss();tour=null;}
        if(s!=null&&s.monitor){
            root.removeAllViews();colors();systemBars(false);inset();
            scaffold(false,false);
            title("Беспроводной монитор","Входящая трансляция доверенного устройства",Art.TV);
            if(s.joined)add(right,button("Открыть просмотр",Art.PLAY,primary,onPrimary,()->{
                if(!s.closed)startActivity(MonitorActivity.intent(s));
            }),16);
            add(right,button("Завершить",Art.STOP,redBox,error,()->s.end(Session.ENDED,Link.END)),10);
            return;
        }
        boolean watching=s!=null&&s.phase==WATCH;
        if(!watching&&desktopGuide!=null){desktopGuide.dismiss();desktopGuide=null;}
        if(watching&&watch!=null){resized();return;}
        if(full&&!watching)fullscreen(false);
        if(!watching&&watch!=null){
            driving=false;
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }
        if(page!=ENTRY)hideKeys();
        int screen=s==null?page:100+s.phase.ordinal();
        boolean wasSharing=lastScreen==100+WATCH.ordinal()||lastScreen==100+LIVE.ordinal();
        boolean sharing=watching||(s!=null&&s.phase==LIVE);
        boolean transition=motion()&&lastScreen>=0&&wasSharing!=sharing;
        Bitmap prior=transition&&sharing?frostSample():null;
        entering=screen!=lastScreen;
        int savedScroll=entering||pageScroll==null?0:pageScroll.getScrollY();
        lastScreen=screen;pageScroll=null;
        root.removeAllViews();
        pin=null;ip=null;clock=null;resolution=null;watch=null;display=null;still=null;pictureStatus=null;controls=null;topWatch=null;navigation=null;floating=null;soundControl=null;
        colors();systemBars(watching);inset();
        if((s!=null&&!s.closed)||(drop!=null&&!drop.stopped))getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(s==null){
            if(page==FILES)files();
            else if(page==GUIDE)guide();
            else if(page==DEVICES)devices();
            else if(page==MONITOR)monitorPage();
            else if(page==ENTRY)joinPage();
            else if(page==SETTINGS)settings();
            else if(page==HISTORY)history();
            else landing();
        }else switch(s.phase){
            case DESKTOP:desktopMode(s);break;
            case OFFER:offer(s);break;
            case ASK:if(s.trusted.isEmpty())ask(s);else waiting(s);break;
            case LIVE:live(s);break;
            case WATCH:viewer(s);break;
            case DONE:finished(s);break;
            default:waiting(s);
        }
        if(transition){
            if(sharing)screenTransition(true,prior);
            else{
                // Sample the destination after layout. Never retain the disconnected screen.
                View destination=root.getChildAt(root.getChildCount()-1);
                if(destination!=null)destination.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
                    @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                        v.removeOnLayoutChangeListener(this);
                        if(v.getParent()==root&&lastScreen==screen&&motion())screenTransition(false,frostSample());
                    }
                });
            }
        }
        if(pageScroll!=null){
            ScrollView here=pageScroll;
            if(savedScroll>0)here.post(()->{if(here==pageScroll)here.scrollTo(0,savedScroll);});
            if(entering&&!transition&&motion()){
                cascade(left,0);cascade(right,wide?35:65);
            }
        }
    }

}
