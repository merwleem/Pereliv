#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK root}
BT=${BUILD_TOOLS:-"$SDK/build-tools/35.0.0"}
API=${ANDROID_JAR:-"$SDK/platforms/android-35/android.jar"}
B=${BUILD_DIR:-"$PWD/out"}
mkdir -p "$B" "$B/libs"
BC="$B/libs/bc.jar"
ZX="$B/libs/zxing.jar"
if [ ! -f "$ZX" ]; then curl -fsSL "https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar" -o "$ZX"; fi
echo "8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82  $ZX" | sha256sum --check
if [ ! -f "$BC" ]; then
    curl -fsSL "https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk18on/1.84/bcprov-jdk18on-1.84.jar" -o "$BC"
fi
echo "64d6c5a6121fcd927152dd182cbed39afe0fda641a970d9bcc0c9cb1858b2731  $BC" | sha256sum --check
WORK=$(mktemp -d "$B/tmp.XXXXXX")
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK"/{gen,classes,dex}
MAT="$B/libs/material.aar"
if [ ! -f "$MAT" ]; then
    curl -fsSL "https://dl.google.com/dl/android/maven2/com/google/android/material/material/1.13.0/material-1.13.0.aar" -o "$MAT"
fi
echo "6d5e1cbb67c05bcdcbbf84005787dafd354a155f59a4d3800fd45fa7eb3689f5  $MAT" | sha256sum --check
unzip -p "$MAT" classes.jar > "$WORK/colors.jar"
zip -q -d "$WORK/colors.jar" '*' -x 'com/google/android/material/color/utilities/*.class'
"$BT/aapt2" compile --dir res -o "$WORK/res.zip"
"$BT/aapt2" link -I "$API" -o "$WORK/app.apk" --manifest AndroidManifest.xml --java "$WORK/gen" -A assets "$WORK/res.zip"
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -bootclasspath "$BT/core-lambda-stubs.jar:$API" -cp "$ZX:$BC:$WORK/colors.jar" -d "$WORK/classes" $(find src "$WORK/gen" -name '*.java')
(cd "$WORK/classes" && zip -qr "$WORK/code.jar" .)
java -Xmx1700m -cp "$BT/lib/d8.jar" com.android.tools.r8.R8 --release --min-api 26 --lib "$API" --pg-conf proguard.pro --output "$WORK/dex" "$WORK/code.jar" "$ZX" "$BC" "$WORK/colors.jar"
(cd "$WORK/dex" && zip -q "$WORK/app.apk" classes*.dex)
"$BT/zipalign" -f -p 4 "$WORK/app.apk" "$WORK/aligned.apk"
KS="${KEYSTORE:-$B/signing.p12}"
if [ -z "${KS_PASS:-}" ]; then
    if [ ! -f "$KS" ]; then
        (umask 077; openssl rand -hex 32 >"$B/.localpass")
    fi
    export KS_PASS=$(cat "$B/.localpass")
fi
if [ ! -f "$KS" ]; then
    (umask 077; keytool -genkeypair -storetype PKCS12 -keystore "$KS" -storepass:env KS_PASS -alias pereliv -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Pereliv, O=Pereliv")
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass env:KS_PASS --ks-key-alias pereliv --v4-signing-enabled false --out "$B/flowly-2.8.1.apk" "$WORK/aligned.apk"
