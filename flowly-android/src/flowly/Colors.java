package ru.merwleem.flowly;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.os.Build;
import com.google.android.material.color.utilities.*;

/** The system palette is authoritative on Android 12+. Older devices can provide
 * a wallpaper seed, which Material Color Utilities expands into a tonal scheme. */
final class Colors {
    static final String[] NAMES={"Из обоев","Ирис","Океан","Шалфей","Коралл","Вишня","Свой цвет"};
    static final int[] SEEDS={0xff5a40c1,0xff5a40c1,0xff006ab4,0xff137555,0xffc65230,0xffb53871};
    final int seed;
    final BunnyPalette bunny;
    final DynamicScheme scheme;
    final boolean system;
    final int primary,onPrimary,container,onContainer,background,foreground,soft,muted,other,onOther,accent;
    static int seed(Context c,int index){
        if(index==6)return History.prefs(c).getInt("custom",0xff7654ce);
        if(index!=0)return SEEDS[index];
        if(Build.VERSION.SDK_INT>=31)return c.getColor(android.R.color.system_accent1_500);
        if(Build.VERSION.SDK_INT>=27){
            try{
                WallpaperColors colors=c.getSystemService(WallpaperManager.class).getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                if(colors!=null)return colors.getPrimaryColor().toArgb();
            }catch(RuntimeException ignored){}
        }
        return SEEDS[0];
    }
    Colors(Context c,int choice,boolean dark){
        seed=seed(c,choice);
        system=choice==0&&Build.VERSION.SDK_INT>=31;
        Hct source=Hct.fromInt(seed);
        if(system){
            scheme=new DynamicScheme(source,Variant.TONAL_SPOT,dark,0,
                    TonalPalette.fromInt(c.getColor(android.R.color.system_accent1_500)),
                    TonalPalette.fromInt(c.getColor(android.R.color.system_accent2_500)),
                    TonalPalette.fromInt(c.getColor(android.R.color.system_accent3_500)),
                    TonalPalette.fromInt(c.getColor(android.R.color.system_neutral1_500)),
                    TonalPalette.fromInt(c.getColor(android.R.color.system_neutral2_500)));
        }else scheme=choice==0?new SchemeTonalSpot(source,dark,0):new SchemeVibrant(source,dark,0);
        primary=system?c.getColor(dark?android.R.color.system_accent1_200:android.R.color.system_accent1_600):scheme.getPrimary();
        onPrimary=system?c.getColor(dark?android.R.color.system_accent1_800:android.R.color.system_accent1_0):scheme.getOnPrimary();
        container=system?c.getColor(dark?android.R.color.system_accent1_700:android.R.color.system_accent1_100):scheme.getPrimaryContainer();
        onContainer=scheme.getOnPrimaryContainer();
        bunny=new BunnyPalette(seed,dark);
        background=bunny.surface;foreground=scheme.getOnSurface();
        soft=scheme.getSurfaceContainer();
        muted=scheme.getOnSurfaceVariant();
        other=scheme.getTertiaryContainer();onOther=scheme.getOnTertiaryContainer();
        accent=scheme.tertiaryPalette.tone(88);
    }
    int art(int original){
        switch(original){
            case 0xffebddff:case 0xffefe7ff:return scheme.primaryPalette.tone(94);
            case 0xff302455:case 0xff2c205a:return scheme.tertiaryPalette.tone(18);
            case 0xffffeb9b:return scheme.tertiaryPalette.tone(96);
            case 0xffc7b5ff:return scheme.primaryPalette.tone(scheme.isDark?40:78);
            case 0xff6544c6:return scheme.primaryPalette.tone(scheme.isDark?80:40);
            case 0xff6244d3:return scheme.primaryPalette.tone(44);
            case 0xff36257c:return scheme.primaryPalette.tone(25);
            case 0xffa893ff:return scheme.primaryPalette.tone(72);
            case 0xff9483c6:case 0xff9684c6:return scheme.secondaryPalette.tone(54);
            case 0xff2e2357:case 0xff261c4c:return scheme.primaryPalette.tone(15);
            case 0xffd0f68b:return scheme.tertiaryPalette.tone(87);
            case 0xffffb095:return scheme.tertiaryPalette.tone(76);
            case 0xfffc8958:return scheme.tertiaryPalette.tone(scheme.isDark?85:55);
            default:return original;
        }
    }
}
