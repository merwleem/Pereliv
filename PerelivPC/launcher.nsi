Unicode true
Name "Перелив"
Icon "..\win\dist\mark.ico"
OutFile "..\win\dist\Pereliv.exe"
RequestExecutionLevel user
SilentInstall silent
AutoCloseWindow true
Section
SetOutPath "$EXEDIR"
Exec '"$EXEDIR\runtime\bin\javaw.exe" -Xmx512m -Djava.net.preferIPv4Stack=true -Dfile.encoding=UTF-8 -cp "$EXEDIR\Pereliv.jar;$EXEDIR\bc.jar;$EXEDIR\pk.jar;$EXEDIR\util.jar;$EXEDIR\flatlaf.jar;$EXEDIR\jna.jar;$EXEDIR\jna-platform.jar" ru.pereliv.flow.App'
IfErrors 0 +2
MessageBox MB_ICONSTOP "Не удалось запустить Перелив. Переустановите приложение."
SectionEnd
