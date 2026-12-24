#!/usr/bin/env bash
# Standalone Android preview. Never overwrite the release certificate or the production app.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p out/preview
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cp -R src assets res AndroidManifest.xml build.sh proguard.pro "$tmp/"
find "$tmp" -type f \( -name '*.java' -o -name '*.xml' -o -name '*.pro' \) -exec sed -i 's/ru\.pereliv\.flow/ru.merwleem.flowly.preview/g' {} +
sed -i 's/android:label="flowly"/android:label="flowly Preview"/' "$tmp/AndroidManifest.xml"
sed -i 's/static Release latest(boolean pc)throws Exception{/static Release latest(boolean pc)throws Exception{ if(!pc)return null;/' "$tmp/src/flowly/Release.java"
unset KEYSTORE KS_PASS
BUILD_DIR="$PWD/out/preview" bash "$tmp/build.sh"
mv out/preview/flowly-2.10.apk out/flowly-2.10-preview.apk
