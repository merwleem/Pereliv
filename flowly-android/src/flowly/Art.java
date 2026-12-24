package ru.merwleem.flowly;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.view.animation.*;
import android.widget.EditText;
import android.widget.TextView;
import java.util.Locale;

final class Art extends View {
    static final int CAST=1,TV=2,HELP=3,BACK=4,ARROW=5,WIFI=6,LOCK=7,STOP=8,REFRESH=9,
            CHECK=10,EXPAND=11,CLOSE=12,PHONE=13,PLAY=14,KEYS=15,DOWN=16,LOGO=17,
            SCREEN=18,MINIMIZE=19,INFO=20,MOON=21,SUN=22,SETTINGS=23,HISTORY=24,ROTATE=25,TOUCH=26,
            BIN=27,HOME=28,THEME=29,HERO=30,PULSE=31,NAME=32,DETAIL=33,SLIDERS=34,SOUND=35,MUTE=36,PALETTE=37,SPARK=38,PAPER=39,FOLDER=40,LINK=41,PAUSE=42,ALBUM=43,TABLET=44,PC=45,TRANSFER=46;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final int type,tint;
    Colors palette;
    float t;
    ValueAnimator floaty;
    Art(Context c,int type,int tint){
        super(c);this.type=type;this.tint=tint;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void fill(int color){p.setStyle(Paint.Style.FILL);p.setColor(palette==null?color:palette.art(color));}
    void line(int color,float w){
        p.setColor(palette==null?color:palette.art(color));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    }
    void shape(Canvas c,int color,float cx,float cy,float radius,int petals,float amp,float rotation){
        Path path=new Path();
        for(int i=0;i<240;i++){
            double a=2*Math.PI*i/240;
            double r=radius*(1+amp*Math.cos(petals*a+rotation));
            float x=cx+(float)(r*Math.cos(a)),y=cy+(float)(r*Math.sin(a));
            if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
        }
        path.close();fill(color);c.drawPath(path,p);
    }
    void spark(Canvas c,int color,float x,float y,float a){
        Path path=new Path();path.moveTo(x,y-a);
        path.quadTo(x+a*.1f,y-a*.10f,x+a,y);path.quadTo(x+a*.1f,y+a*.10f,x,y+a);
        path.quadTo(x-a*.1f,y+a*.1f,x-a,y);path.quadTo(x-a*.1f,y-a*.10f,x,y-a);
        fill(color);c.drawPath(path,p);
    }
    void scene(Canvas c,float x,float y,float w,float h,float r,float phone){
        int saved=c.save();
        Path clip=new Path();
        clip.addRoundRect(new RectF(x,y,x+w,y+h),r,r,Path.Direction.CW);
        c.clipPath(clip);
        c.translate(x,y);
        fill(0xffffb095);c.drawRect(0,0,w,h,p);
        float wave=(float)Math.sin(t*6.283185f);
        float sun=(.185f+.065f*phone)*(1f+.055f*wave);
        fill(0xffffeb9b);c.drawCircle(w*(.67f+.045f*wave),h*(.34f-.04f*wave),Math.min(w,h)*sun*1.28f,p);
        Path path=new Path();
        path.moveTo(-2,h*.45f);
        path.cubicTo(w*(.37f-.07f*wave),h*.1f,w*(.40f+.08f*wave),h*.89f,w*1.1f,h*.32f);
        path.lineTo(w*1.1f,h+1);path.lineTo(-2,h+1);path.close();
        fill(0xffa893ff);c.drawPath(path,p);
        path.reset();path.moveTo(-2,h*.68f);
        path.cubicTo(w*.44f,h*.93f,w*.65f,h*.25f,w*1.1f,h*.64f);
        path.lineTo(w*1.1f,h+2);path.lineTo(-2,h+2);path.close();
        fill(0xff6244d3);c.drawPath(path,p);
        path.reset();path.moveTo(-2,h*.76f);
        path.cubicTo(w*.36f,h*.51f,w*.62f,h*1.10f,w*1.1f,h*.78f);
        path.lineTo(w*1.1f,h+2);path.lineTo(-2,h+2);path.close();
        fill(0xff36257c);c.drawPath(path,p);
        line(0xffebddff,1.3f);
        path.reset();path.moveTo(-2,h*.83f);
        path.cubicTo(w*.36f,h*.58f,w*.62f,h*1.17f,w*1.1f,h*.85f);
        c.drawPath(path,p);
        c.restoreToCount(saved);
    }
    static final int[][] PAIRS={{0,1},{0,2},{1,2},{1,0},{2,0},{2,1}};
    final int offset=new java.util.Random().nextInt(6);
    final long epoch=android.os.SystemClock.uptimeMillis();
    static float ease(float x){
        x=Math.max(0,Math.min(1,x));return x*x*(3-2*x);
    }
    // Reach the new silhouette, overshoot by 6%, then settle without a jump.
    static float morph(float x){
        if(x<.62f)return 1.06f*ease(x/.62f);
        if(x<.84f)return 1.06f-.072f*ease((x-.62f)/.22f);
        return .988f+.012f*ease((x-.84f)/.16f);
    }
    void device(Canvas c,int side,int from,int to,float u,float dy,float drift){
        float v=morph(u),phone=(from==0?1-v:0)+(to==0?v:0);
        float pc=(from==2?1-v:0)+(to==2?v:0);
        float stand=ease((pc-.21f)/.79f),foot=ease((pc-.55f)/.45f);
        float bar=1-ease(pc*2),camera=ease(phone);
        float w=119-57*phone+13*pc,h=89+30*phone-12*pc;
        c.save();c.translate(side==0?-68:68,(side==0?-dy:dy)+4-11*pc-(from==to?0:4*(morph(u)-ease(u))));
        c.rotate((side==0?-1:1)*(6+5*phone-4*pc+drift*2));
        if(stand>0){
            fill(0xff36257c);c.drawRoundRect(-8,h/2,8,h/2+21*stand,3,3,p);
            if(foot>0)c.drawRoundRect(-28*foot,h/2+17*stand,28*foot,h/2+23*stand,3,3,p);
        }
        float r=11+2*phone-4*pc;
        fill(0xff9483c6);c.drawRoundRect(-w/2-4,-h/2-1,w/2+6,h/2+9,r+4,r+4,p);
        fill(0xff261c4c);c.drawRoundRect(-w/2-5,-h/2-5,w/2+5,h/2+5,r+4,r+4,p);
        scene(c,-w/2,-h/2,w,h,r,phone);
        if(camera>0){fill(0xff261c4c);c.drawRoundRect(-10*camera,-h/2+3,10*camera,-h/2+3+4*camera,3,3,p);}
        if(bar>0){fill(0xffefe7ff);c.drawRoundRect(-10*bar,h/2-6,10*bar,h/2-4,2,2,p);}
        c.restore();
    }
    void transfer(Canvas c){
        float s=Math.min(getWidth()/320f,getHeight()/128f);c.translate(getWidth()/2f,getHeight()/2f);c.scale(s,s);
        float wave=(float)Math.sin(t*6.283185f);
        for(int i=0;i<2;i++){
            c.save();c.translate(i==0?-99:99,10+(i==0?wave:-wave)*4);
            c.rotate(i==0?-7:7);fill(0xff36257c);
            c.drawRoundRect(-41,-29,-6,-6,9,9,p);c.drawRoundRect(-41,-21,41,33,10,10,p);
            fill(i==0?0xffa893ff:0xffd0f68b);c.drawRoundRect(-42,-13,42,34,11,11,p);
            if(i==1){line(0xff302455,3);c.drawLine(-9,9,-2,16,p);c.drawLine(-2,16,11,3,p);}
            c.restore();
        }
        for(int i=0;i<3;i++){
            float u=(t+i/3f)%1,k=(float)Math.sin(u*Math.PI);
            c.save();c.translate(177*u-88.5f,6-41*k);c.scale(k,k);c.rotate(32*u-16);
            fill(i==0?0xffffeb9b:i==1?0xffffb095:0xffefe7ff);c.drawRoundRect(-14,-18,14,18,5,5,p);
            line(0xff36257c,2);c.drawLine(-8,-5,8,-5,p);c.drawLine(-8,2,4,2,p);c.restore();
        }
        spark(c,0xffffb095,-136,-34,10+wave*2);spark(c,0xff6544c6,132,-36,10-wave*2);
    }
    private void hero(Canvas c){
        float w=getWidth(),h=getHeight(),s=Math.min(w/326f,h/188f);
        c.translate(w*.5f,h*.5f);c.scale(s,s);
        float dy=(float)Math.sin(t*6.283185f)*3.2f;
        float twinkle=(float)Math.cos(t*12.56637f);
        float drift=(float)Math.cos(t*6.283185f);
        shape(c,0xffc7b5ff,1,1,81,10,.087f,t*6.283185f);
        float cycle=(float)((android.os.SystemClock.uptimeMillis()-epoch)/3200.0);
        if(floaty==null)cycle=0;
        int n=(int)cycle;
        float u=(cycle-n-.64f)/.36f;
        int[] curr=PAIRS[(offset+n)%6],next=PAIRS[(offset+n+1)%6];
        for(int i=1;i>=0;i--)device(c,i,curr[i],next[i],u,dy,drift);
        packets(c);
        shape(c,0xffd0f68b,-18,5,28+1.2f*twinkle,10,.065f,-t*6.283185f);
        c.save();c.translate(-17,5);c.scale(1.38f,1.38f);c.translate(-12,-12);
        drawIcon(c,CAST,0xff302455);c.restore();
        spark(c,0xff6544c6,-118,-46+dy,15+3*twinkle);
        spark(c,0xfffc8958,123,-57-dy,17-3*twinkle);
        spark(c,0xff6544c6,100,-72-dy,7+2*drift);
        spark(c,0xff6544c6,-124,43,9);
        line(0xff6544c6,3.8f);
        Path wave=new Path();wave.moveTo(6,70+dy);
        for(int i=0;i<3;i++){float x=6+20*i;wave.cubicTo(x+10,59+dy,x+10,81+dy,x+20,70+dy);}
        c.drawPath(wave,p);
        fill(0xff6544c6);c.drawCircle(-109,-68,3,p);c.drawCircle(132,46,3.8f,p);
    }
    private void paper(Canvas c){
        float w=getWidth(),h=getHeight(),a=Math.min(w,h);
        float angle=t*6.2831853f;
        float sway=(float)Math.sin(angle*2);
        c.save();c.rotate(t*180,w*.99f,h*.24f);
        shape(c,tint,w*.99f,h*.24f,a*(.22f+.008f*sway),12,.12f,.6f);c.restore();
        c.save();c.rotate(-360*t,w*.74f,h*.085f);
        spark(c,tint,w*.74f,h*.085f,a*(.052f+.006f*sway));c.restore();
        shape(c,tint,w*.025f,h*.76f,a*.175f,7,.2f,1.35f+angle*4);
        c.save();c.translate(w*.89f,h*.87f);c.rotate(-24+9*sway);
        for(int i=0;i<3;i++){
            Path wave=new Path();float y=i*a*.045f;wave.moveTo(-a*.14f,y);
            for(int j=0;j<3;j++){
                float x=(j*.12f-.14f)*a;
                wave.cubicTo(x+a*.04f,y-a*.07f,x+a*.08f,y+a*.07f,x+a*.12f,y);
            }
            line(tint,a*.017f);c.drawPath(wave,p);
        }
        c.restore();
        c.save();c.translate(w*.1f,h*.22f);c.rotate(26-180*t);fill(tint);
        c.drawRoundRect(-a*.04f,-a*.12f,a*.04f,a*.12f,a*.04f,a*.04f,p);
        c.restore();
    }
    private void packets(Canvas c){
        if(floaty==null)return;
        for(int i=0;i<3;i++){
            float u=(t*2+i/3f)%1f;
            float x=-63+147*u,y=-40-35*(float)Math.sin(Math.PI*u);
            float k=(float)Math.sin(Math.PI*u);
            c.save();c.translate(x,y);c.rotate(20*u-10);
            fill(i==1?0xff6544c6:0xffd0f68b);
            c.drawRoundRect(-7*k,-5*k,7*k,5*k,3*k,3*k,p);c.restore();
        }
        for(int j=0;j<2;j++){
            float f=(t*3+j*.5f)%1f;
            line(0xff6544c6,1.7f);p.setAlpha((int)(135*(1-f)));
            c.drawCircle(-18,5,30+16*f,p);
        }
    }
    @Override protected void onDraw(Canvas c){
        if(type==PAPER){paper(c);return;}
        if(type==TRANSFER){transfer(c);return;}
        if(type==HERO){hero(c);return;}
        float scale=Math.min(getWidth(),getHeight())/24f;
        c.translate(getWidth()*.5f,getHeight()*.5f);
        if(type==PULSE||type==ALBUM){
            c.scale(scale,scale);
            float phase=(float)Math.sin(t*12.56637f);
            shape(c,tint,0,0,10.3f+phase*.6f,10,.075f,t*6.28318f);
            if(type==ALBUM)return;
            c.scale(.50f,.50f);c.translate(-12,-12);
            drawIcon(c,CAST,0xff2c205a);return;
        }
        c.scale(scale,scale);c.translate(-12,-12);drawIcon(c,type,tint);
    }
    void drawIcon(Canvas c,int kind,int col){
        line(col,1.9f);
        Path path=new Path();
        switch(kind){
            case FOLDER:
                path.moveTo(2,7);path.quadTo(2,4,5,4);path.lineTo(9,4);path.lineTo(12,7);path.lineTo(19,7);
                path.quadTo(22,7,22,10);path.lineTo(22,17);path.quadTo(22,20,19,20);path.lineTo(5,20);
                path.quadTo(2,20,2,17);path.close();c.drawPath(path,p);c.drawLine(3,10,21,10,p);break;
            case LINK:
                c.save();c.rotate(-42,12,12);
                c.drawRoundRect(1,8,11,16,4,4,p);c.drawRoundRect(13,8,23,16,4,4,p);
                c.drawLine(7,12,17,12,p);c.restore();break;
            case SOUND:case MUTE:
                path.moveTo(2.5f,9);path.lineTo(6,9);path.lineTo(11.5f,4.2f);path.lineTo(11.5f,19.8f);
                path.lineTo(6,15);path.lineTo(2.5f,15);path.close();c.drawPath(path,p);
                if(kind==SOUND){c.drawArc(6,6,17,18,-39,78,false,p);c.drawArc(1,2,21.5f,22,-37,74,false,p);}
                else {c.drawLine(16,9,21,15,p);c.drawLine(21,9,16,15,p);}break;
            case PALETTE:
                path.moveTo(11,21);path.cubicTo(1,21,-1,8,8,4);path.cubicTo(17,-.5f,27,13,18,14);
                path.lineTo(15,14);path.quadTo(12,14,13,17);path.quadTo(15,21,11,21);
                c.drawPath(path,p);fill(col);c.drawCircle(7,12,1.35f,p);c.drawCircle(10,8,1.35f,p);c.drawCircle(15,8.5f,1.35f,p);break;
            case SPARK:spark(c,col,10,13,10);spark(c,col,18,5,4.5f);break;
            case SETTINGS:
                for(int i=0;i<48;i++){
                    double a=Math.PI*2*i/48, r=(i%6==1||i%6==2||i%6==3)?10:7.9;
                    float x=12+(float)(r*Math.cos(a)),y=12+(float)(r*Math.sin(a));
                    if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                }
                path.close();p.setStrokeWidth(1.7f);c.drawPath(path,p);c.drawCircle(12,12,3.2f,p);break;
            case HISTORY:
                c.drawArc(3,3,21,21,192,314,false,p);
                path.moveTo(2.5f,4.6f);path.lineTo(2.5f,10.2f);path.lineTo(8,10.2f);
                path.moveTo(12,7);path.lineTo(12,12);path.lineTo(15.6f,14.4f);c.drawPath(path,p);break;
            case ROTATE:
                p.setStrokeWidth(1.7f);
                for(int i=0;i<2;i++){
                    c.drawArc(2,2,22,22,181,77,false,p);
                    path.reset();path.moveTo(6,1.3f);path.lineTo(10,2.1f);path.lineTo(8.7f,6);
                    c.drawPath(path,p);c.rotate(180,12,12);
                }
                c.rotate(-43,12,12);c.drawRoundRect(8.3f,5.6f,15.7f,18.4f,1.5f,1.5f,p);break;
            case TOUCH:
                p.setStrokeWidth(1.7f);
                c.drawArc(4,1.5f,16,13.5f,125,290,false,p);
                path.moveTo(8.4f,15);path.lineTo(8.4f,7.3f);path.cubicTo(8.4f,5.1f,11.6f,5.1f,11.6f,7.3f);
                path.lineTo(11.6f,11.5f);path.lineTo(18.5f,13.3f);
                path.quadTo(20.3f,14,20,16);path.lineTo(19,21.5f);path.lineTo(10,21.5f);
                path.lineTo(4.7f,16.3f);path.quadTo(3.2f,14.5f,5.5f,13.7f);path.close();c.drawPath(path,p);break;
            case BIN:
                c.drawLine(4,6,20,6,p);c.drawLine(10,3,14,3,p);
                path.moveTo(6,6);path.lineTo(7,19);path.quadTo(7,21,9,21);path.lineTo(15,21);
                path.quadTo(17,21,17,19);path.lineTo(18,6);c.drawPath(path,p);
                c.drawLine(10,10,10.4f,17,p);c.drawLine(14,10,13.6f,17,p);break;
            case THEME:
                c.drawCircle(12,12,9.3f,p);fill(col);c.drawArc(5,5,19,19,90,180,true,p);break;
            case HOME:
                path.moveTo(3,10);path.lineTo(12,2.8f);path.lineTo(21,10);path.lineTo(21,20);
                path.lineTo(14.5f,20);path.lineTo(14.5f,14);path.lineTo(9.5f,14);path.lineTo(9.5f,20);
                path.lineTo(3,20);path.close();c.drawPath(path,p);break;
            case NAME:
                c.drawCircle(12,7.4f,4,p);
                path.moveTo(4,20);path.cubicTo(4,12,20,12,20,20);path.close();c.drawPath(path,p);break;
            case DETAIL:
                path.moveTo(9,6);path.lineTo(15,12);path.lineTo(9,18);c.drawPath(path,p);break;
            case SLIDERS:
                for(int i=0;i<2;i++){
                    c.drawLine(3,7,6,7,p);c.drawLine(12,7,21,7,p);c.drawCircle(9,7,2.8f,p);c.rotate(180,12,12);
                }
                break;
            case LOGO:
                shape(c,col,12,12,10.8f,10,.065f,1.1f);
                c.save();c.translate(5.2f,5.2f);c.scale(.56f,.56f);drawIcon(c,CAST,0xffffffff);c.restore();break;
            case CAST:
                path.moveTo(2,7);path.lineTo(2,5.8f);path.quadTo(2,4,4,4);path.lineTo(20,4);
                path.quadTo(22,4,22,6);path.lineTo(22,18);path.quadTo(22,20,20,20);path.lineTo(15,20);
                c.drawPath(path,p);c.drawArc(-8,10,12,30,270,90,false,p);c.drawArc(-3.7f,14.3f,7.7f,25.7f,270,90,false,p);
                fill(col);c.drawCircle(2.6f,19.5f,1.6f,p);break;
            case TV:case SCREEN:
                c.drawRoundRect(2,4.4f,22,19.6f,3,3,p);
                if(kind==TV){fill(col);path.moveTo(10,8.4f);path.lineTo(15.7f,12);path.lineTo(10,15.6f);path.close();c.drawPath(path,p);}
                else c.drawLine(10,17,14,17,p);
                break;
            case HELP:
                c.drawCircle(12,12,9.3f,p);
                path.moveTo(9,9.2f);path.cubicTo(9.8f,5.7f,15.4f,6.2f,15,9.6f);
                path.cubicTo(14.8f,11.8f,12,11.2f,12,13.7f);c.drawPath(path,p);
                fill(col);c.drawCircle(12,17,1.15f,p);break;
            case INFO:
                c.drawCircle(12,12,9.4f,p);c.drawLine(12,11.3f,12,17,p);fill(col);c.drawCircle(12,7.5f,1.1f,p);break;
            case ARROW:case BACK:
                if(kind==BACK)c.rotate(180,12,12);
                c.drawLine(4,12,20,12,p);path.moveTo(13,5);path.lineTo(20,12);path.lineTo(13,19);c.drawPath(path,p);break;
            case WIFI:
                for(int r:new int[]{7,12,17})c.drawArc(12-r,21-r,12+r,21+r,232,76,false,p);
                fill(col);c.drawCircle(12,19,1.7f,p);break;
            case LOCK:
                c.drawRoundRect(5,10,19,21,3,3,p);c.drawArc(8,3,16,12,180,180,false,p);
                c.drawLine(8,7.5f,8,10,p);c.drawLine(16,7.5f,16,10,p);c.drawLine(12,14,12,17,p);break;
            case STOP:fill(col);c.drawRoundRect(5,5,19,19,3,3,p);break;
            case REFRESH:
                c.drawArc(4,4,20,20,12,298,false,p);
                path.moveTo(18,2.7f);path.lineTo(18,8);path.lineTo(12.7f,8);c.drawPath(path,p);break;
            case CHECK:path.moveTo(4,12);path.lineTo(10,18);path.lineTo(20,6);c.drawPath(path,p);break;
            case EXPAND:case MINIMIZE:
                for(int i=0;i<4;i++){
                    if(kind==EXPAND){c.drawLine(4,4,10,4,p);c.drawLine(4,4,4,10,p);}
                    else{c.drawLine(4,9,9,9,p);c.drawLine(9,4,9,9,p);}
                    c.rotate(90,12,12);
                }break;
            case CLOSE:c.drawLine(5,5,19,19,p);c.drawLine(5,19,19,5,p);break;
            case TABLET:c.drawRoundRect(3,2,21,22,3,3,p);c.drawLine(10,19,14,19,p);break;
            case PC:c.drawRoundRect(1,3,23,17,2,2,p);c.drawLine(12,17,12,21,p);c.drawLine(7,21,17,21,p);break;
            case PHONE:c.drawRoundRect(6,2,18,22,3,3,p);c.drawLine(11,19,13,19,p);break;
            case PAUSE:fill(col);c.drawRoundRect(5,3,10,21,2,2,p);c.drawRoundRect(14,3,19,21,2,2,p);break;
            case PLAY:fill(col);path.moveTo(6,3);path.lineTo(21,12);path.lineTo(6,21);path.close();c.drawPath(path,p);break;
            case KEYS:
                fill(col);for(int y=0;y<3;y++)for(int x=0;x<3;x++)c.drawCircle(6+x*6,6+y*6,1.75f,p);break;
            case DOWN:path.moveTo(6,9);path.lineTo(12,15);path.lineTo(18,9);c.drawPath(path,p);break;
        }
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if((type==PAPER||type==TRANSFER||type==HERO||type==PULSE||type==ALBUM)&&ValueAnimator.areAnimatorsEnabled()&&History.prefs(getContext()).getBoolean("motion",true)){
            floaty=ValueAnimator.ofFloat(0,1);floaty.setDuration(type==PAPER?24000:type==HERO?5500:2800);
            floaty.setInterpolator(new LinearInterpolator());floaty.setRepeatCount(ValueAnimator.INFINITE);
            floaty.addUpdateListener(v->{t=(Float)v.getAnimatedValue();invalidate();});
            floaty.start();
        }
    }
    @Override protected void onDetachedFromWindow(){
        if(floaty!=null)floaty.cancel();
        super.onDetachedFromWindow();
    }

    static final class Pin extends EditText {
        final int bg,fg,accent;
        final float dp;
        private ValueAnimator bounce;
        private int newest=-1;
        private float pop=1;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Pin(Context c,int bg,int fg,int accent){
            super(c);this.bg=bg;this.fg=fg;this.accent=accent;
            dp=getResources().getDisplayMetrics().density;
            setInputType(InputType.TYPE_CLASS_NUMBER);
            setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
            setTextColor(Color.TRANSPARENT);setCursorVisible(false);setBackground(null);
            setSingleLine();setPadding(0,0,0,0);
            setTextSize(1);
            setHighlightColor(Color.TRANSPARENT);
            setHint("Код из шести цифр");setHintTextColor(Color.TRANSPARENT);
            setContentDescription("Код из шести цифр");
            setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO);
            setTextDirection(TEXT_DIRECTION_LTR);
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            boolean ok=super.onTouchEvent(event);
            if(event.getAction()==MotionEvent.ACTION_UP)setSelection(length());
            return ok;
        }
        @Override protected void onDraw(Canvas c){
            String str=getText().toString();
            float gap=5*dp,wide=13*dp;
            float w=(getWidth()-4*gap-wide)/6;
            float h=getHeight();
            paint.setTextSize(Math.min(w*.71f,33*dp));
            paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            paint.setTextAlign(Paint.Align.CENTER);
            for(int i=0;i<6;i++){
                float x=i*(w+gap)+(i>=3?wide-gap:0);
                c.save();
                if(i==newest)c.scale(pop,pop,x+w/2,h/2);
                boolean filled=str.length()>i;
                boolean focus=isFocused()&&i==Math.min(str.length(),5);
                paint.setStyle(Paint.Style.FILL);paint.setColor(bg);
                c.drawRoundRect(x+dp,dp,x+w-dp,h-dp,14*dp,14*dp,paint);
                if(focus){
                    paint.setColor(accent);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.5f*dp);
                    c.drawRoundRect(x+1.5f*dp,1.5f*dp,x+w-1.5f*dp,h-1.5f*dp,14*dp,14*dp,paint);
                    paint.setStyle(Paint.Style.FILL);
                }
                if(filled){
                    paint.setColor(fg);
                    c.drawText(str.substring(i,i+1),x+w/2,h/2-(paint.ascent()+paint.descent())/2,paint);
                }else if(focus){
                    paint.setColor(accent);c.drawRoundRect(x+w/2-dp,h*.3f,x+w/2+dp,h*.7f,dp,dp,paint);
                }else{
                    paint.setColor(fg);paint.setAlpha(70);c.drawCircle(x+w/2,h/2,2.5f*dp,paint);
                }
                c.restore();
            }
        }
        @Override protected void onTextChanged(CharSequence t,int a,int b,int c){
            super.onTextChanged(t,a,b,c);invalidate();
            if(!isAttachedToWindow()||!ValueAnimator.areAnimatorsEnabled()||
                    !History.prefs(getContext()).getBoolean("motion",true))return;
            if(bounce!=null)bounce.cancel();
            newest=Math.max(0,Math.min(5,a+c-1));
            bounce=ValueAnimator.ofFloat(.85f,1f);
            bounce.setInterpolator(new OvershootInterpolator(1.8f));bounce.setDuration(245);
            bounce.addUpdateListener(v->{pop=(float)v.getAnimatedValue();invalidate();});
            bounce.start();
        }
        @Override protected void onDetachedFromWindow(){
            if(bounce!=null)bounce.cancel();
            super.onDetachedFromWindow();
        }
    }
}
