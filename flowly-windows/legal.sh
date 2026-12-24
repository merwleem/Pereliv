#!/usr/bin/env bash
set -euo pipefail
dst=win/dist/legal
cp flowly-windows/components.txt flowly-android/android.sha256 "$dst/"
cp flowly-windows/VDD-LICENSE.txt "$dst/"
cp /usr/share/doc/nsis/copyright "$dst/NSIS.txt"
cp /usr/share/doc/mingw-w64-common/copyright "$dst/MinGW.txt"
cp flowly-windows/checksums.txt "$dst/"
{
  for jar in win/dist/{jna,jna-platform,flatlaf,bc,pk,util}.jar; do
    echo "$jar"
    unzip -Z1 "$jar" | grep -Ei '(^|/)(license|notice|copyright|al2\.0|lgpl2\.1)(\.txt|\.md)?$' | while read -r entry; do
      unzip -p "$jar" "$entry"; echo
    done || true
  done
  cat flowly-windows/JNA-NOTICE.txt
} >"$dst/notices.txt"
