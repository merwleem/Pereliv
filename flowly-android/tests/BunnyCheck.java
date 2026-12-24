package ru.merwleem.flowly;

import com.google.android.material.color.utilities.Hct;
import com.google.android.material.color.utilities.ColorUtils;

public final class BunnyCheck {
    static double contrast(int a,int b){
        double x=ColorUtils.xyzFromArgb(a)[1]+5,y=ColorUtils.xyzFromArgb(b)[1]+5;
        return Math.max(x,y)/Math.min(x,y);
    }
    public static void main(String[] args) {
        for(boolean dark:new boolean[]{false,true}){
            for(int hue=0;hue<360;hue++){
                BunnyPalette b=new BunnyPalette(Hct.from(hue,40,52).toInt(),dark);
                double distance=Math.abs(Hct.fromInt(b.tile).getHue()-hue);
                if(Math.min(distance,360-distance)>5 || contrast(b.tile,b.face)<4.5 ||
                   contrast(b.surface,b.tile)<3 || contrast(b.spark,b.face)<3)throw new AssertionError(hue);
            }
            BunnyPalette neutral=new BunnyPalette(0xff808080,dark);
            if(Hct.fromInt(neutral.tile).getChroma()>5)throw new AssertionError();
            BunnyPalette orange=new BunnyPalette(0xffff8500,dark);
            if(orange.surface==neutral.surface)throw new AssertionError();
            System.out.printf("orange dark=%b: surface=%08x tile=%08x face=%08x star=%08x%n",dark,orange.surface,orange.tile,orange.face,orange.spark);
        }
    }
}
