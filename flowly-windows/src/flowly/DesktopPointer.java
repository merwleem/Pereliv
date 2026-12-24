package ru.pereliv.flow;

import java.awt.*;
import java.awt.event.*;

/** A pointer exists only for a locally approved sharing session. */
final class DesktopPointer {
    private final Flow owner;
    private final Robot robot;
    private final Rectangle area;
    private final int left=InputEvent.BUTTON1_DOWN_MASK,right=InputEvent.BUTTON3_DOWN_MASK;
    private boolean down,drag,two,moved;
    private int startX,startY,mode;
    private long started,last;
    private double centerY,span;
    DesktopPointer(Flow owner, GraphicsDevice primary)throws AWTException{
        this.owner=owner;area=owner.display==null?primary.getDefaultConfiguration().getBounds():owner.display.area;
        robot=new Robot(primary);robot.setAutoDelay(0);
        Net.work(()->{
            while(!owner.closed&&owner.pointer==null&&owner.controlApproved){
                try{Thread.sleep(40);}catch(InterruptedException e){return;}
            }
            while(!owner.closed&&owner.pointer==this&&owner.controlApproved){
                try{Thread.sleep(200);}catch(InterruptedException e){break;}
                synchronized(this){if(down&&System.nanoTime()-last>1300000000L)reset();}
            }
            reset();
        });
    }
    private void move(int x,int y){
        if(owner.display==null)robot.mouseMove(x,y);
        else owner.display.move(x,y);
    }
    private int x(float n){return area.x+Math.round(n*(area.width-1));}
    private int y(float n){return area.y+Math.round(n*(area.height-1));}
    synchronized void reset(){
        if(drag)robot.mouseRelease(left);
        down=drag=two=moved=false;mode=0;
    }
    private void click(int button){
        robot.mousePress(button);robot.mouseRelease(button);
    }
    private void chord(int modifier,int key){
        robot.keyPress(modifier);
        try{robot.keyPress(key);robot.keyRelease(key);}finally{robot.keyRelease(modifier);}
    }
    synchronized void apply(Touch e){
        if(!owner.controlApproved||owner.closed||owner.paused||e.grant!=owner.grant||owner.pointer!=this)return;
        if(owner.display!=null&&!owner.display.valid()){reset();return;}
        long now=System.nanoTime();last=now;
        if(e.kind==Touch.CANCEL||e.kind==Touch.HOME||e.kind==Touch.BACK){
            reset();
            if(e.kind==Touch.HOME)chord(KeyEvent.VK_WINDOWS,KeyEvent.VK_D);
            if(e.kind==Touch.BACK){robot.keyPress(KeyEvent.VK_ESCAPE);robot.keyRelease(KeyEvent.VK_ESCAPE);}
            return;
        }
        int px=x(e.xy[0]),py=y(e.xy[1]);
        if(e.kind==Touch.START){
            reset();started=now;down=true;startX=px;startY=py;
            move(px,py);return;
        }
        if(!down)return;
        if(e.xy.length>4){reset();return;}
        if(e.kind==Touch.ADD){
            if(drag){reset();return;}
            two=true;centerY=(py+y(e.xy[3]))*.5;
            span=Math.hypot(px-x(e.xy[2]),py-y(e.xy[3]));
            move((px+x(e.xy[2]))/2,(int)centerY);return;
        }
        if(two){
            if(e.kind>=Touch.REMOVE||e.kind==Touch.UP){
                if(!moved&&now-started<550000000L)click(right);
                reset();return;
            }
            if(e.xy.length!=4)return;
            double cy=(py+y(e.xy[3]))*.5,dist=Math.hypot(px-x(e.xy[2]),py-y(e.xy[3]));
            double zoom=dist-span,scroll=cy-centerY;
            if(mode==0){
                if(Math.abs(zoom)>Math.max(14,Math.abs(scroll)*1.3))mode=2;
                else if(Math.abs(scroll)>10)mode=1;
            }
            if(mode==0)return;
            moved=true;
            int units=(int)((mode==2?zoom:scroll)/(mode==2?38:29));
            units=Math.max(-4,Math.min(4,units));if(units==0)return;
            if(mode==2){
                robot.keyPress(KeyEvent.VK_CONTROL);
                try{robot.mouseWheel(-units);}finally{robot.keyRelease(KeyEvent.VK_CONTROL);}
                span+=units*38;
            }else{robot.mouseWheel(-units);centerY+=units*29;}
            return;
        }
        if(e.xy.length!=2){reset();return;}
        if(!drag&&Math.hypot(px-startX,py-startY)>Math.max(7,area.width*.005)){
            move(startX,startY);robot.mousePress(left);drag=true;
        }
        if(drag)move(px,py);
        if(e.kind==Touch.UP){
            if(!drag){move(startX,startY);click(now-started>=540000000L?right:left);}
            reset();
        }
    }
}
