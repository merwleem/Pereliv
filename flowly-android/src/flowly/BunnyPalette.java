package ru.merwleem.flowly;

import com.google.android.material.color.utilities.Hct;

/** One HCT palette from the selected accent for the launch, header and guide. */
final class BunnyPalette {
    final int surface,tile,face,spark;
    BunnyPalette(int seed,boolean dark){
        Hct source=Hct.fromInt(seed);
        double hue=source.getHue(),chroma=source.getChroma();
        boolean neutral=chroma<8;
        surface=Hct.from(hue,neutral?0:Math.min(14,chroma*.35),dark?7:97).toInt();
        tile=Hct.from(hue,neutral?0:Math.max(52,chroma),dark?74:43).toInt();
        face=Hct.from(hue,neutral?0:10,dark?12:99).toInt();
        spark=Hct.from(neutral?76:(hue+305)%360,64,dark?82:54).toInt();
    }
}
