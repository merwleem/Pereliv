#!/usr/bin/env bash
# Sign locally with the existing key. This script never generates a replacement.
set -euo pipefail
root=$(cd "$(dirname "$0")" && pwd)
infile="${1:-$root/out/flowly-2.14-unsigned.apk}"
outfile="${2:-$root/out/flowly-2.14-stable.apk}"
: "${KEYSTORE:?Provide the original release keystore}" "${KS_PASS_FILE:?Provide the password file}"
fingerprint=$(keytool -exportcert -alias flowly -keystore "$KEYSTORE" -storepass:file "$KS_PASS_FILE" | sha256sum | cut -d' ' -f1)
if [[ "$fingerprint" != "$(cat "$root/android.sha256")" ]]; then
    echo 'Wrong certificate. The output APK has not been signed.' >&2
    exit 1
fi
if [[ -n "${APKSIGNER_JAR:-}" ]]; then
    signer=(java -jar "$APKSIGNER_JAR")
else
    signer=("${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}/apksigner")
fi
"${signer[@]}" sign --ks "$KEYSTORE" --ks-pass "file:$KS_PASS_FILE" --ks-key-alias flowly --v4-signing-enabled false --out "$outfile" "$infile"
