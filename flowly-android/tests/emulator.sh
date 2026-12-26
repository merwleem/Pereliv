#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cp -r AndroidManifest.xml res src tests/MonitorTest.java assets proguard.pro build.sh "$work"
if [[ -d out/libs ]];then mkdir -p "$work/out";cp -r out/libs "$work/out";fi
cd "$work"
mv MonitorTest.java src/flowly/
sed -i '/<application android:label/i\    <instrumentation android:name="ru.merwleem.flowly.MonitorTest" android:targetPackage="ru.merwleem.flowly.stable"/>' AndroidManifest.xml
# Permit only the local test fixture in this temporary build.
sed -i 's/if(!local(addr))throw new IOException();/if(!local(addr)\&\&!addr.isLoopbackAddress())throw new IOException();/' src/flowly/Lan.java
echo '-keep class ru.merwleem.flowly.MonitorTest { *; }' >>proguard.pro
unset KEYSTORE
bash build.sh
keytool -genkeypair -storetype PKCS12 -keystore test.p12 -storepass testpass -alias test -keyalg EC -groupname secp256r1 -validity 1 -dname "CN=Test"
java -jar "${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}/lib/apksigner.jar" sign --ks test.p12 --ks-pass pass:testpass --out test.apk out/*-unsigned.apk
adb install -r -g test.apk
adb shell am instrument -w ru.merwleem.flowly.stable/ru.merwleem.flowly.MonitorTest |tee run.log
grep -q EXTEND_MIRROR_PIXELS_OK run.log
