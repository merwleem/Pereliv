package ru.merwleem.flowly;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Point;
import android.os.*;
import android.view.accessibility.AccessibilityEvent;
import android.view.WindowManager;

/** Optional input only. Android binds this service after a local user action.
 * We neither subscribe to events nor request window contents. */
public final class TouchService extends AccessibilityService {
    static volatile TouchService instance;
    private long busyUntil;
    public static boolean available(){return instance!=null;}
    @Override public void onServiceConnected(){
        super.onServiceConnected();
        instance=this;
        if(Session.ui!=null)Session.ui.serviceChanged();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent ignored){}
    @Override public void onInterrupt(){revoke();}
    private void revoke(){
        Session s=Session.active;
        if(s!=null&&s.host&&s.allowInput)s.revoke();
    }
    private void disconnected(){
        if(instance!=this)return;
        instance=null;revoke();
        if(Session.ui!=null)Session.ui.serviceChanged();
    }
    @Override public boolean onUnbind(Intent intent){disconnected();return super.onUnbind(intent);}
    @Override public void onDestroy(){disconnected();super.onDestroy();}
    static Point realSize(WindowManager wm){
        if(Build.VERSION.SDK_INT>=30){
            android.graphics.Rect r=wm.getMaximumWindowMetrics().getBounds();
            return new Point(r.width(),r.height());
        }
        Point size=new Point();
        wm.getDefaultDisplay().getRealSize(size);
        return size;
    }
    private static final class Finger {
        final GestureDescription.StrokeDescription stroke;
        final float x,y;
        Finger(GestureDescription.StrokeDescription part,float x,float y){stroke=part;this.x=x;this.y=y;}
    }
    private java.util.ArrayList<Finger> fingers=new java.util.ArrayList<>();
    private final java.util.ArrayDeque<Touch> queue=new java.util.ArrayDeque<>();
    private boolean dispatching;
    private Session owner;
    private long token;
    private float px,py;
    private int generation;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable watchdog=()->release(owner);
    private void arm(Session s){
        timer.removeCallbacks(watchdog);
        timer.postDelayed(watchdog,s.link.holdUpdates?380:3500);
    }
    private void resumeNext(Session s){
        while(!queue.isEmpty()&&!dispatching){
            Touch next=queue.removeFirst();
            if(s.inputAllowed(next.grant))apply(s,next);
        }
        if(!dispatching&&fingers.isEmpty())reset();
    }
    private void recover(Session s){
        java.util.ArrayDeque<Touch> remaining=new java.util.ArrayDeque<>(queue);
        reset();
        while(!remaining.isEmpty()&&remaining.peekFirst().kind!=Touch.START)remaining.removeFirst();
        queue.addAll(remaining);
        resumeNext(s);
    }
    private void reset(){
        generation++;fingers.clear();dispatching=false;owner=null;queue.clear();timer.removeCallbacks(watchdog);
    }
    void release(Session s){
        if(s==null||owner!=s)return;
        try{
            if(!fingers.isEmpty()){
                GestureDescription.Builder end=new GestureDescription.Builder();
                for(Finger f:fingers){
                    Path path=new Path();path.moveTo(f.x,f.y);
                    end.addStroke(f.stroke.continueStroke(path,0,1,false));
                }
                dispatchGesture(end.build(),null,null);
            }
        }catch(RuntimeException ignored){}finally{reset();}
    }
    private void live(Session s,Touch t,Point screen,float sx,float sy){
        float x=Touch.map(t.xy[0],screen.x,s.width,sx);
        float y=Touch.map(t.xy[1],screen.y,s.height,sy);
        if(owner!=null&&(s!=owner||token!=t.grant))release(owner);
        if(dispatching){
            // Coalesce straight runs, but retain the turning point of a reversal.
            if(t.kind==Touch.MOVE&&!queue.isEmpty()&&queue.peekLast().kind==Touch.MOVE){
                Touch prev=queue.removeLast();
                Touch base=queue.peekLast();
                float dx=base==null?x-px:t.xy[0]-base.xy[0];
                float dy=base==null?y-py:t.xy[1]-base.xy[1];
                float vx=t.xy[0]-prev.xy[0],vy=t.xy[1]-prev.xy[1];
                if((dx*vx+dy*vy<=0)&&(vx!=0||vy!=0)&&queue.size()<4)queue.addLast(prev);
            }
            if(queue.size()>=48){release(owner);if(t.kind==Touch.START)apply(s,t);return;}
            queue.addLast(t);return;
        }
        boolean start=t.kind==Touch.START;
        if(start&&!fingers.isEmpty())release(s);
        int count=t.xy.length/2;
        if(count>GestureDescription.getMaxStrokeCount()||count!=fingers.size()+((start||t.kind==Touch.ADD)?1:0)){
            release(s);return;
        }
        owner=s;token=t.grant;
        GestureDescription.Builder frame=new GestureDescription.Builder();
        java.util.ArrayList<Finger> next=new java.util.ArrayList<>();
        boolean changed=t.kind!=Touch.MOVE;
        // Android checks that the first gesture step has exactly the old contacts.
        // Add a new pointer on the next key point and finish all segments together.
        int duration=t.kind==Touch.ADD?2:start||t.kind>=Touch.REMOVE?1:Math.max(1,Math.min(16,t.duration));
        for(int i=0;i<count;i++){
            float ax=Touch.map(t.xy[2*i],screen.x,s.width,sx);
            float ay=Touch.map(t.xy[2*i+1],screen.y,s.height,sy);
            Finger prev=i<fingers.size()?fingers.get(i):null;
            boolean keep=t.kind!=Touch.UP&&t.kind!=Touch.REMOVE+i;
            Path path=new Path();
            path.moveTo(prev==null?ax:prev.x,prev==null?ay:prev.y);
            if(prev!=null&&(ax!=prev.x||ay!=prev.y)){path.lineTo(ax,ay);changed=true;}
            GestureDescription.StrokeDescription part=prev==null?
                new GestureDescription.StrokeDescription(path,start?0:1,start?duration:duration-1,keep):
                prev.stroke.continueStroke(path,0,duration,keep);
            frame.addStroke(part);
            if(keep)next.add(new Finger(part,ax,ay));
        }
        if(!changed){arm(s);return;}
        fingers=next;
        if(!next.isEmpty()){px=next.get(0).x;py=next.get(0).y;}
        dispatching=true;
        int id=generation;
        arm(s);
        boolean sent=dispatchGesture(frame.build(),new GestureResultCallback(){
            @Override public void onCancelled(GestureDescription g){if(id==generation)recover(s);}
            @Override public void onCompleted(GestureDescription g){
                if(id!=generation)return;
                dispatching=false;
                if(!s.inputAllowed(token)){release(s);return;}
                resumeNext(s);
            }
        },timer);
        if(!sent){reset();s.revoke();}
    }
    // Called on the main looper. Permission is checked again after leaving the network thread.
    void apply(Session s,Touch touch){
        if(instance!=this || !s.inputAllowed(touch.grant) || s.service==null)return;
        KeyguardManager keyguard=getSystemService(KeyguardManager.class);
        if(keyguard.isKeyguardLocked()||!getSystemService(PowerManager.class).isInteractive()){
            s.revoke();return;
        }
        Point screen=realSize(getSystemService(WindowManager.class));
        if(!s.service.matchesScreen(screen)||s.width<=0||s.height<=0){release(s);return;}
        long now=SystemClock.uptimeMillis();
        if(now<busyUntil&&touch.kind<Touch.START)return;
        try{
            if(touch.kind==Touch.BACK||touch.kind==Touch.HOME){
                release(s);busyUntil=now+200;
                performGlobalAction(touch.kind==Touch.BACK?GLOBAL_ACTION_BACK:GLOBAL_ACTION_HOME);
                return;
            }
            float sx=s.width/(float)screen.x,sy=s.height/(float)screen.y;
            if(Build.VERSION.SDK_INT>=32)sx=sy=Math.min(sx,sy);
            if(touch.kind>=Touch.START){live(s,touch,screen,sx,sy);return;}
            Path path=new Path();
            for(int i=0;i<touch.xy.length;i+=2){
                float x=Touch.map(touch.xy[i],screen.x,s.width,sx);
                float y=Touch.map(touch.xy[i+1],screen.y,s.height,sy);
                if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
            }
            GestureDescription.StrokeDescription stroke=new GestureDescription.StrokeDescription(path,0,touch.duration);
            GestureDescription gesture=new GestureDescription.Builder().addStroke(stroke).build();
            if(dispatchGesture(gesture,null,null))busyUntil=now+touch.duration;
            else s.revoke();
        }catch(RuntimeException refused){s.revoke();}
    }
}
