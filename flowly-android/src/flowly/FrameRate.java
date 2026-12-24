package ru.merwleem.flowly;

/** Desired cap and measured throughput are different on static or busy screens. */
final class FrameRate {
    static final int[] RATES={60,30,20};
    static int index(int value){return value>=0&&value<RATES.length?value:0;}
    static int bitrate(int quality,int fps){
        return fps>=60?new int[]{2500000,5600000,10800000}[quality]:
                new int[]{1350000,3300000,6500000}[quality];
    }
    private long start=-1;
    private int count;
    private volatile long sampledAt=-1;
    private volatile int measured;
    void frame(long now){
        if(start<0){start=now;return;}
        count++;
        long ms=now-start;
        if(ms>=1000){
            measured=Math.round(1000f*count/ms);
            sampledAt=now;start=now;count=0;
        }
    }
    int fps(long now){
        long at=sampledAt;
        if(at<0)return -1;
        return now-at>2200?0:measured;
    }
}
