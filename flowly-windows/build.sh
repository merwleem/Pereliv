#!/bin/bash
# Linux, JDK 21, NSIS 3.11, ImageMagick, zip, unzip, curl, gcc-mingw-w64-x86-64, openssl
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p win/{dist,classes}
get_dependency(){
 if [ -f "win/$2" ]; then return; fi
 echo "Downloading $2"
 if [[ "$1" == "$maven/"* ]]; then
   # Identical Maven Central artifacts. Check every digest before unpacking or loading anything.
   curl -fLsS --retry 1 "$1" -o "win/$2.part" ||
     curl -fLsS --retry 3 "https://maven-central.storage-download.googleapis.com/maven2/${1#$maven/}" -o "win/$2.part"
 else
   curl -fLsS --retry 4 --retry-delay 4 "$1" -o "win/$2.part"
 fi
 mv "win/$2.part" "win/$2"
}
maven=https://repo.maven.apache.org/maven2
get_dependency "$maven/org/bouncycastle/bcprov-jdk18on/1.84/bcprov-jdk18on-1.84.jar" dist/bc.jar
get_dependency "$maven/org/bouncycastle/bcpkix-jdk18on/1.84/bcpkix-jdk18on-1.84.jar" dist/pk.jar
get_dependency "$maven/org/bouncycastle/bcutil-jdk18on/1.84/bcutil-jdk18on-1.84.jar" dist/util.jar
get_dependency "$maven/com/formdev/flatlaf/3.6.1/flatlaf-3.6.1.jar" dist/flatlaf.jar
for lib in jna jna-platform; do get_dependency "$maven/net/java/dev/jna/$lib/5.17.0/$lib-5.17.0.jar" "dist/$lib.jar"; done
get_dependency https://cdn.azul.com/zulu/bin/zulu21.54.201-ca-jre21.0.13.1-win_x64.zip jre.zip
get_dependency https://files.pythonhosted.org/packages/d9/07/73b19acba7237928a8199c5526d9370b842bf51db457c4cbe835d7d2b9cd/imageio_ffmpeg-0.8.2-py3-none-win_amd64.whl ff.whl
get_dependency https://github.com/VirtualDrivers/Virtual-Display-Driver/releases/download/26.12.3/VirtualDisplayDriver-x64.Driver.Only.zip vdd.zip
sha256sum -c flowly-windows/checksums.txt
bash flowly-windows/driver/package.sh
if [ ! -d win/dist/runtime ]; then
 unzip -q win/jre.zip -d win
 mv win/zulu21.54.201-ca-jre21.0.13.1-win_x64 win/dist/runtime
fi
unzip -p win/ff.whl '*.exe' >win/dist/ffmpeg.exe
unzip -p win/ff.whl '*licenses/LICENSE' >win/dist/ImageIO-license.txt
cp flowly-windows/{README.txt,BouncyCastle-LICENSE.txt} /usr/share/common-licenses/{GPL-3,Apache-2.0,LGPL-2.1} win/dist/
bash flowly-windows/legal.sh
java flowly-windows/src/flowly/Bunny.java win/dist/mark.png
convert win/dist/mark.png -define icon:auto-resize=256,128,64,48,32,16 win/dist/mark.ico
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -cp "$(echo win/dist/*.jar | tr ' ' ':')" -d win/classes win/generated/DriverDigest.java $(find flowly-windows/src -name '*.java')
(cd win/classes && zip -qr ../dist/flowly.jar .)
makensis -INPUTCHARSET UTF8 flowly-windows/launcher.nsi
makensis -INPUTCHARSET UTF8 flowly-windows/setup.nsi
