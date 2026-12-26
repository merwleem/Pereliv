#!/usr/bin/env bash
# Called from the project root after the pinned x64 release has been verified.
set -euo pipefail
mkdir -p win/{driver,dist/legal,generated}
unzip -oq win/vdd.zip MttVDD.inf MttVDD.dll MttVDD.cat vdd_settings.xml -d win/driver
# Add tablet-sized modes to the initial settings only. install.c preserves existing configs.
sed -i '/<resolutions>/a\
        <resolution><width>960</width><height>720</height><refresh_rate>60</refresh_rate></resolution>\
        <resolution><width>1280</width><height>960</height><refresh_rate>60</refresh_rate></resolution>\
        <resolution><width>1600</width><height>1200</height><refresh_rate>60</refresh_rate></resolution>\
        <resolution><width>1600</width><height>900</height><refresh_rate>60</refresh_rate></resolution>\
        <resolution><width>1280</width><height>720</height><refresh_rate>60</refresh_rate></resolution>\
        <resolution><width>1280</width><height>800</height><refresh_rate>60</refresh_rate></resolution>\
        <resolution><width>1600</width><height>1000</height><refresh_rate>60</refresh_rate></resolution>' win/driver/vdd_settings.xml
cp flowly-windows/driver/{package.rc,elevation.manifest} win/driver/
(cd win/driver && x86_64-w64-mingw32-windres package.rc -O coff -o payload.o)
x86_64-w64-mingw32-gcc -std=gnu11 -O2 -s -municode -mwindows -static -o win/dist/flowly-display.exe \
  flowly-windows/driver/install.c win/driver/payload.o -lsetupapi -lnewdev -lole32 -ladvapi32
hash=$(sha256sum win/dist/flowly-display.exe | cut -d' ' -f1)
echo "package ru.pereliv.flow; final class DriverDigest { static final String SHA256=\"$hash\"; }" > win/generated/DriverDigest.java
cp win/driver/MttVDD.cat win/dist/legal/
openssl pkcs7 -inform der -in win/driver/MttVDD.cat -print_certs -out win/dist/legal/driver-chain.pem
openssl pkcs7 -inform der -in win/driver/MttVDD.cat -print_certs -noout >win/dist/legal/driver-certificates.txt
printf '\nMttVDD.cat · SHA-256\n' >>win/dist/legal/driver-certificates.txt
sha256sum win/driver/MttVDD.cat >>win/dist/legal/driver-certificates.txt
