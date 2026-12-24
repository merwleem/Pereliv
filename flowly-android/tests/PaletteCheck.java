package ru.merwleem.flowly;
import com.google.android.material.color.utilities.*;
public final class PaletteCheck {
    private static double lum(int c){return ColorUtils.xyzFromArgb(c)[1]/100.;}
    static double min=10;
    static void pair(int f,int b,String n) {
        double a=lum(f),z=lum(b);
        double contrast=(Math.max(a,z)+.05)/(Math.min(a,z)+.05);
        min=Math.min(min,contrast);
        if(contrast<4.50)throw new AssertionError(n+" contrast="+contrast+" "+Integer.toHexString(f)+" "+Integer.toHexString(b));
    }
    public static void main(String[] args) {
        int count=0;
        for(int hue=0;hue<360;hue+=6)for(double chroma:new double[]{0,12,24,36,68,95}){
            Hct h=Hct.from(hue,chroma,50);
            for(boolean dark:new boolean[]{false,true}){
                DynamicScheme[] schemes={new SchemeTonalSpot(h,dark,0),new SchemeVibrant(h,dark,0)};
                for(DynamicScheme c:schemes){
                    pair(c.getOnPrimary(),c.getPrimary(),"send");
                    pair(c.getOnPrimaryContainer(),c.getPrimaryContainer(),"receiver");
                    pair(c.getOnTertiaryContainer(),c.getTertiaryContainer(),"time");
                    pair(c.getOnSurfaceVariant(),c.getSurfaceContainer(),"settings");
                    pair(c.getOnSurface(),c.getSurface(),"heading");
                    pair(c.getPrimary(),c.getSurfaceContainer(),"history");
                    pair(c.primaryPalette.tone(17),c.tertiaryPalette.tone(88),"floating");
                    pair(c.primaryPalette.tone(17),c.primaryPalette.tone(90),"control");
                    pair(c.getError(),c.getErrorContainer(),"end");
                    count++;
                }
            }
        }
        System.out.printf("%d Material schemes, 9 pairs each, minimum contrast %.2f%n",count,min);
    }
}
