package ru.merwleem.flowly;
import java.util.Arrays;
public class FormatCheck {
    static void expect(int[] size,int width,int height){
        if(size[0]!=width||size[1]!=height)throw new AssertionError(Arrays.toString(size));
    }
    public static void main(String[] args){
        expect(ScreenFit.monitor(1536,2048,0),2048,1536);
        expect(ScreenFit.monitor(1536,2048,1),2048,1152);
        expect(ScreenFit.monitor(1920,1080,2),1920,1440);
        expect(ScreenFit.size(1600,1200,1920,1080,0),1600,900);
        expect(ScreenFit.size(1600,1200,1920,1080,1),2133,1200);
        expect(ScreenFit.size(1600,1200,1920,1080,2),1600,1200);
        expect(ScreenFit.size(1920,1080,1600,1200,1),1920,1440);
        expect(ScreenFit.size(1600,1200,1280,960,0),1600,1200);
        System.out.println("Aspect and scaling OK");
    }
}
