#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
B=${BUILD_DIR:-"$PWD/out"}
D=$(mktemp -d "$B/test.XXXXXX")
trap 'rm -rf "$D"' EXIT
keytool -genkeypair -storetype PKCS12 -keystore "$D/test.p12" -storepass testpass -alias test -keyalg EC -groupname secp256r1 -validity 1 -dname "CN=Test"
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$B/libs/bc.jar" -d "$D" src/ru/pereliv/flow/{Link,Touch,FrameRate}.java tests/PairTest.java
java -cp "$D:$B/libs/bc.jar" ru.pereliv.flow.PairTest "$D/test.p12"
