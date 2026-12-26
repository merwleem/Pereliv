package ru.merwleem.flowly;

final class ScreenFit {
    static int[] size(int width,int height,int videoWidth,int videoHeight,int mode){
        if(mode==2)return new int[]{width,height};
        double x=(double)width/videoWidth,y=(double)height/videoHeight;
        double scale=mode==1?Math.max(x,y):Math.min(x,y);
        return new int[]{Math.max(1,(int)Math.round(videoWidth*scale)),Math.max(1,(int)Math.round(videoHeight*scale))};
    }
    static int[] monitor(int w,int h,int mode){
        int longSide=Math.max(w,h);
        return new int[]{longSide,mode==1?Math.round(longSide*9f/16):mode==2?Math.round(longSide*3f/4):Math.min(w,h)};
    }
}
