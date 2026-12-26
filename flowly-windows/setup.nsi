Unicode true
!include "LogicLib.nsh"
!include "x64.nsh"
Name "flowly"
OutFile "..\flowly-2.12.1-Windows-x64-Setup.exe"
RequestExecutionLevel user
InstallDir "$LOCALAPPDATA\Programs\Pereliv"
SetCompressor /SOLID zlib

Icon "..\win\dist\mark.ico"
UninstallIcon "..\win\dist\mark.ico"
SilentInstall silent
SilentUnInstall silent
AutoCloseWindow true
Function .onInit
  ${IfNot} ${RunningX64}
    MessageBox MB_ICONSTOP "Для установки требуется 64-разрядная Windows."
    Abort
  ${EndIf}
FunctionEnd
Section
SetShellVarContext current
InitPluginsDir
SetOutPath "$PLUGINSDIR\bundle"
File /r "..\win\dist\*"
ClearErrors
ExecWait '"$OUTDIR\runtime\bin\javaw.exe" -Dfile.encoding=UTF-8 -cp "$OUTDIR\*" ru.pereliv.flow.Setup "$INSTDIR"' $0
IfErrors failed
${If} $0 == 1
  Quit
${EndIf}
${If} $0 != 0
${AndIf} $0 != 2
  Goto failed
${EndIf}
SetOutPath "$INSTDIR"
Delete "$INSTDIR\Pereliv.exe"
Delete "$INSTDIR\Pereliv.jar"
WriteUninstaller "$INSTDIR\Uninstall.exe"
Delete "$SMPROGRAMS\Перелив.lnk"
Delete "$DESKTOP\Перелив.lnk"
CreateShortcut "$SMPROGRAMS\flowly.lnk" "$INSTDIR\flowly.exe"
CreateShortcut "$DESKTOP\flowly.lnk" "$INSTDIR\flowly.exe"
WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pereliv" "DisplayName" "flowly"
WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pereliv" "DisplayVersion" "2.12.1"
WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pereliv" "DisplayIcon" "$INSTDIR\flowly.exe"
WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pereliv" "UninstallString" '"$INSTDIR\Uninstall.exe"'
${If} $0 == 2
  Exec '"$INSTDIR\flowly.exe"'
${EndIf}
Goto done
failed:
  MessageBox MB_ICONSTOP "Не удалось открыть установщик. Освободите место и повторите попытку."
  SetErrorLevel 1
done:
SectionEnd
Section "Uninstall"
SetOutPath "$INSTDIR"
ExecWait '"$INSTDIR\runtime\bin\javaw.exe" -Dfile.encoding=UTF-8 -cp "$INSTDIR\*" ru.pereliv.flow.Setup "$INSTDIR" remove' $0
IfErrors fallback
${If} $0 == 0
  Goto removeApp
${ElseIf} $0 == 1
  Quit
${EndIf}
fallback:
MessageBox MB_YESNO "Удалить flowly?" IDYES removeApp
Quit
removeApp:
SetOutPath "$TEMP"
SetShellVarContext current
Delete "$SMPROGRAMS\flowly.lnk"
Delete "$DESKTOP\flowly.lnk"
DeleteRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\Pereliv"
Delete "$INSTDIR\flowly.exe"
Delete "$INSTDIR\flowly-display.exe"
RMDir /r "$INSTDIR\legal"
Delete "$INSTDIR\ffmpeg.exe"
Delete "$INSTDIR\flowly.jar"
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
