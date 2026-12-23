#!/usr/bin/env bash
# Run with one local test emulator that has opened the code screen in Pereliv.
set -euo pipefail
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:?Set ANDROID_HOME}
BT=${BUILD_TOOLS:-"$SDK/build-tools/35.0.0"}
API=${ANDROID_JAR:-"$SDK/platforms/android-35/android.jar"}
B=${BUILD_DIR:-"$PWD/out"}
D=$(mktemp -d "$B/test.XXXXXX")
trap 'rm -rf "$D"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -bootclasspath "$BT/core-lambda-stubs.jar:$API" -cp "$B/libs/bc.jar" -d "$D" src/ru/pereliv/flow/{Link,Lan,Touch}.java tests/DiscoveryTest.java
"$BT/d8" --min-api 26 --lib "$API" --output "$D/test.zip" "$D"/ru/pereliv/flow/*.class
ADB="$SDK/platform-tools/adb"
"$ADB" push "$D/test.zip" /data/local/tmp/pereliv-discovery-test.zip
"$ADB" shell 'CLASSPATH=/data/local/tmp/pereliv-discovery-test.zip app_process /system/bin ru.pereliv.flow.DiscoveryTest'
"$ADB" shell rm /data/local/tmp/pereliv-discovery-test.zip
