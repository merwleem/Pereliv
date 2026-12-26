@echo off
setlocal
cd /d "%~dp0"
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
set "TOOL=%ANDROID_HOME%\build-tools\35.0.0\apksigner.bat"
if not exist "%TOOL%" (echo Install Android SDK Build Tools 35.0.0 first. & pause & exit /b 1)
if "%~1"=="" (echo Drag the original flowly keystore onto this script. & pause & exit /b 1)
if not exist "flowly-2.13-unsigned.apk" (echo Missing unsigned APK. & pause & exit /b 1)
call "%TOOL%" sign --ks "%~f1" --ks-key-alias flowly --v4-signing-enabled false --out "flowly-2.13-check.apk" "flowly-2.13-unsigned.apk"
if errorlevel 1 goto failed
call "%TOOL%" verify --print-certs "flowly-2.13-check.apk" > "flowly-2.13-cert.txt"
if errorlevel 1 goto failed
findstr /i /c:"certificate SHA-256 digest: c9c31f2a4be552936eeac3f56b5c8873020452e53e2567fdf5766fddd1779767" "flowly-2.13-cert.txt" >nul
if errorlevel 1 goto failed
move /y "flowly-2.13-check.apk" "flowly-2.13.apk"
echo Signed and verified flowly-2.13.apk
pause
exit /b 0
:failed
echo Signing failed or wrong certificate.
pause
exit /b 1
