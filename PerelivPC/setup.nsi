Unicode true
!include "MUI2.nsh"
!include "x64.nsh"
Name "Перелив"
OutFile "..\Pereliv-2.1-Windows-x64-Setup.exe"
RequestExecutionLevel user
InstallDir "$LOCALAPPDATA\Programs\Pereliv"
SetCompressor /SOLID lzma
SetCompressorDictSize 16
!define MUI_ICON "..\win\dist\mark.ico"
!define MUI_UNICON "..\win\dist\mark.ico"
!define MUI_WELCOMEPAGE_TITLE "Перелив для Windows"
!define MUI_WELCOMEPAGE_TEXT "Экран телефона и компьютера в одной сети Wi-Fi.$\r$\n$\r$\nЗакройте предыдущую версию перед установкой. Программа будет установлена для текущего пользователя. Java и FFmpeg уже в комплекте.$\r$\n$\r$\nДля подключения используйте Перелив 2.1 на Android."
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_RUN "$INSTDIR\Pereliv.exe"
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "Russian"
Function .onInit
  ${IfNot} ${RunningX64}
    MessageBox MB_ICONSTOP "Для установки требуется 64-разрядная Windows."
    Abort
  ${EndIf}
FunctionEnd
Section
SetShellVarContext current
SetOutPath "$INSTDIR"
File /r "..\win\dist\*"
WriteUninstaller "$INSTDIR\Uninstall.exe"
CreateShortcut "$SMPROGRAMS\Перелив.lnk" "$INSTDIR\Pereliv.exe"
CreateShortcut "$DESKTOP\Перелив.lnk" "$INSTDIR\Pereliv.exe"
WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pereliv" "DisplayName" "Перелив"
WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pereliv" "DisplayVersion" "2.1"
WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pereliv" "DisplayIcon" "$INSTDIR\Pereliv.exe"
WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pereliv" "UninstallString" '"$INSTDIR\Uninstall.exe"'
SectionEnd
Section "Uninstall"
SetShellVarContext current
Delete "$SMPROGRAMS\Перелив.lnk"
Delete "$DESKTOP\Перелив.lnk"
DeleteRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pereliv"
Delete "$INSTDIR\Pereliv.exe"
Delete "$INSTDIR\ffmpeg.exe"
Delete "$INSTDIR\Pereliv.jar"
Delete "$INSTDIR\bc.jar"
Delete "$INSTDIR\pk.jar"
Delete "$INSTDIR\util.jar"
Delete "$INSTDIR\jna.jar"
Delete "$INSTDIR\jna-platform.jar"
Delete "$INSTDIR\flatlaf.jar"
Delete "$INSTDIR\mark.ico"
Delete "$INSTDIR\mark.png"
Delete "$INSTDIR\GPL-3"
Delete "$INSTDIR\LGPL-2.1"
Delete "$INSTDIR\Apache-2.0"
Delete "$INSTDIR\BouncyCastle-LICENSE.txt"
Delete "$INSTDIR\ImageIO-license.txt"
Delete "$INSTDIR\README.txt"
Delete "$INSTDIR\Uninstall.exe"
RMDir /r "$INSTDIR\runtime"
RMDir "$INSTDIR"
Delete "$LOCALAPPDATA\Pereliv\devices\*.pair"
RMDir "$LOCALAPPDATA\Pereliv\devices"
RMDir "$LOCALAPPDATA\Pereliv"
SectionEnd
