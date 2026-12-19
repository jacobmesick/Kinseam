; Kinseam Windows installer (NSIS 3)
; Build: tools/installer/build-installer.sh  (makes dist/Kinseam-Setup-<version>.exe)
; Payload folder (PAYLOAD) holds: Kinseam.jar, lib, modules, shapes, textures, runtime (Windows Java 25)

Unicode true
SetCompressor /SOLID lzma
SetCompressorDictSize 64

!ifndef VERSION
  !define VERSION "dev"
!endif
!ifndef PAYLOAD
  !define PAYLOAD "payload"
!endif
!define APP "Kinseam"
!define UNINST_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\Kinseam"
!define JAVA_ARGS "--enable-native-access=ALL-UNNAMED -XX:+UseZGC -XX:SoftMaxHeapSize=768m -Djava.library.path=lib -jar Kinseam.jar"

Name "${APP}"
OutFile "${OUTFILE}"
InstallDir "$PROFILE\Kinseam"
InstallDirRegKey HKCU "Software\Kinseam" "InstallDir"
RequestExecutionLevel user
BrandingText "Kinseam ${VERSION}"

VIProductVersion "${VIVERSION}"
VIAddVersionKey "ProductName" "Kinseam"
VIAddVersionKey "FileDescription" "Kinseam installer"
VIAddVersionKey "FileVersion" "${VERSION}"
VIAddVersionKey "ProductVersion" "${VERSION}"
VIAddVersionKey "LegalCopyright" "GPL v3 - based on Alchemy by Karl D.D. Willis and Jacob Hina"

!include "MUI2.nsh"
!include "FileFunc.nsh"

!define MUI_ICON "${PAYLOAD}\Kinseam.ico"
!define MUI_UNICON "${PAYLOAD}\Kinseam.ico"
!define MUI_ABORTWARNING
!define MUI_WELCOMEPAGE_TITLE "Install Kinseam ${VERSION}"
!define MUI_WELCOMEPAGE_TEXT "Kinseam is a live drawing instrument for visuals: music-reactive brushes, MIDI control and Spout output to Resolume.$\r$\n$\r$\nEverything it needs is included, Java too, so nothing else has to be installed.$\r$\n$\r$\nIf Kinseam is open, the installer offers to close it for you."
!define MUI_DIRECTORYPAGE_TEXT_TOP "Kinseam keeps your canvases, recordings and updates in its own folder, so choose a folder you can write to (not Program Files). If you already have Kinseam here, installing again updates it and keeps your files."
!define MUI_FINISHPAGE_RUN
!define MUI_FINISHPAGE_RUN_TEXT "Start Kinseam"
!define MUI_FINISHPAGE_RUN_FUNCTION RunKinseam
!define MUI_FINISHPAGE_SHOWREADME "$INSTDIR\INSTALL.txt"
!define MUI_FINISHPAGE_SHOWREADME_TEXT "Show the install notes"
!define MUI_FINISHPAGE_SHOWREADME_NOTCHECKED
!define MUI_FINISHPAGE_TEXT "Kinseam ${VERSION} is installed.$\r$\n$\r$\nIf you use Kinseam with Claude Desktop, restart Claude Desktop so Claude connects to this version."

!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_LICENSE "${PAYLOAD}\LICENSE.txt"
!define MUI_PAGE_CUSTOMFUNCTION_LEAVE DirectoryLeave
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_COMPONENTS
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH

!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES

!insertmacro MUI_LANGUAGE "English"

; ---------------------------------------------------------------- Kinseam still running?
; A Java program running from $INSTDIR\runtime (Kinseam, or Claude Desktop's connection to Kinseam,
; which keeps Kinseam's Java open while Claude Desktop runs) locks runtime\lib\modules, and copying
; over it fails. kinseam-close.ps1 finds only those (never other Java programs) and closes them.
!macro KINSEAM_CLOSE_FUNCS UN
Function ${UN}KinseamRunning
  ; leaves the count in $0 (0 also when PowerShell is not there: then the old behaviour)
  InitPluginsDir
  File "/oname=$PLUGINSDIR\kinseam-close.ps1" "${HELPERS}\kinseam-close.ps1"
  nsExec::ExecToStack 'powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File "$PLUGINSDIR\kinseam-close.ps1" -Dir "$INSTDIR" -Mode list'
  Pop $0
  Pop $1
  StrCmp $0 "error" 0 +2
    StrCpy $0 0
  StrCmp $0 "timeout" 0 +2
    StrCpy $0 0
FunctionEnd

Function ${UN}KinseamClose
  ; asks; closes; returns $0 = 0 when all closed, "cancel" when the person said no
  Call ${UN}KinseamRunning
  StrCmp $0 0 done
  MessageBox MB_OKCANCEL|MB_ICONEXCLAMATION "Kinseam is still running from this folder:$\r$\n$\r$\n$1$\r$\n(Claude Desktop keeps Kinseam's Java open while it runs, even with Kinseam closed.)$\r$\n$\r$\nOK: close them and continue. Kinseam is asked to close first, so it can save.$\r$\nCancel: go back and close them yourself." IDOK close
    StrCpy $0 "cancel"
    Goto done
  close:
  StrCpy $2 0
  again:
    DetailPrint "Closing Kinseam's Java..."
    nsExec::ExecToStack 'powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File "$PLUGINSDIR\kinseam-close.ps1" -Dir "$INSTDIR" -Mode close'
    Pop $0
    Pop $1
    StrCmp $0 0 done
    StrCmp $0 "error" done0
    IntOp $2 $2 + 1
    IntCmp $2 3 stuck again stuck
  stuck:
    ; Claude Desktop may start its connection again at once
    MessageBox MB_RETRYCANCEL|MB_ICONEXCLAMATION "Kinseam's Java keeps starting again - most likely Claude Desktop reconnecting to Kinseam.$\r$\n$\r$\nQuit Claude Desktop (right-click its icon by the clock and choose Quit), then press Retry." IDRETRY close
    StrCpy $0 "cancel"
    Goto done
  done0:
    StrCpy $0 0
  done:
FunctionEnd
!macroend
!insertmacro KINSEAM_CLOSE_FUNCS ""
!insertmacro KINSEAM_CLOSE_FUNCS "un."

Function DirectoryLeave
  ; only an existing Kinseam folder can have Kinseam running in it
  IfFileExists "$INSTDIR\runtime\bin\*.*" 0 +4
    Call KinseamClose
    StrCmp $0 "cancel" 0 +2
      Abort
FunctionEnd

Function RunKinseam
  SetOutPath "$INSTDIR"
  Exec '"$INSTDIR\runtime\bin\javaw.exe" ${JAVA_ARGS}'
FunctionEnd

Section "Kinseam (required)" SecMain
  SectionIn RO

  ; replace the old Java runtime and the old brush zips, so nothing stale is left behind
  ; (closed on the folder page; checked again here in case something started since)
  IfFileExists "$INSTDIR\runtime\bin\*.*" 0 +5
    Call KinseamClose
    StrCmp $0 "cancel" 0 +3
      DetailPrint "Stopped: Kinseam is still running."
      Abort
  RMDir /r "$INSTDIR\runtime"
  Delete "$INSTDIR\modules\org.alchemy.*.zip"

  SetOutPath "$INSTDIR"
  File "${PAYLOAD}\Kinseam.jar"
  File "${PAYLOAD}\Kinseam.ico"
  File "${PAYLOAD}\Start Kinseam.bat"
  File "${PAYLOAD}\INSTALL.txt"
  File "${PAYLOAD}\LICENSE.txt"
  File "${PAYLOAD}\MCP.txt"
  File /r "${PAYLOAD}\lib"
  File /r "${PAYLOAD}\modules"
  File /r "${PAYLOAD}\shapes"
  File /r "${PAYLOAD}\textures"
  File /r "${PAYLOAD}\runtime"
  CreateDirectory "$INSTDIR\Canvases"
  CreateDirectory "$INSTDIR\Songs"
  CreateDirectory "$INSTDIR\update"

  ; Start menu shortcut (starts in the install folder so Kinseam finds lib, modules, shapes, textures)
  SetOutPath "$INSTDIR"
  CreateShortcut "$SMPROGRAMS\Kinseam.lnk" "$INSTDIR\runtime\bin\javaw.exe" "${JAVA_ARGS}" "$INSTDIR\Kinseam.ico" 0 SW_SHOWNORMAL "" "Kinseam - live drawing for visuals"

  WriteUninstaller "$INSTDIR\Uninstall Kinseam.exe"
  WriteRegStr HKCU "Software\Kinseam" "InstallDir" "$INSTDIR"
  WriteRegStr HKCU "${UNINST_KEY}" "DisplayName" "Kinseam"
  WriteRegStr HKCU "${UNINST_KEY}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${UNINST_KEY}" "Publisher" "Kinseam (jacobmesick)"
  WriteRegStr HKCU "${UNINST_KEY}" "DisplayIcon" "$INSTDIR\Kinseam.ico"
  WriteRegStr HKCU "${UNINST_KEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${UNINST_KEY}" "URLInfoAbout" "https://github.com/jacobmesick/Kinseam"
  WriteRegStr HKCU "${UNINST_KEY}" "UninstallString" '"$INSTDIR\Uninstall Kinseam.exe"'
  WriteRegDWORD HKCU "${UNINST_KEY}" "NoModify" 1
  WriteRegDWORD HKCU "${UNINST_KEY}" "NoRepair" 1
  ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
  IntFmt $0 "0x%08X" $0
  WriteRegDWORD HKCU "${UNINST_KEY}" "EstimatedSize" "$0"
SectionEnd

Section "Claude MCP (let Claude use Kinseam)" SecMcp
  ; adds the Kinseam MCP server to Claude Desktop's settings and turns on Help > Let Claude Control Kinseam
  DetailPrint "Connecting Kinseam to Claude Desktop..."
  nsExec::ExecToLog '"$INSTDIR\runtime\bin\java.exe" -cp "$INSTDIR\Kinseam.jar" org.alchemy.mcp.Setup install --dir "$INSTDIR"'
  Pop $0
SectionEnd

Section "Desktop shortcut" SecDesktop
  SetOutPath "$INSTDIR"
  CreateShortcut "$DESKTOP\Kinseam.lnk" "$INSTDIR\runtime\bin\javaw.exe" "${JAVA_ARGS}" "$INSTDIR\Kinseam.ico" 0 SW_SHOWNORMAL "" "Kinseam - live drawing for visuals"
SectionEnd

LangString DESC_Main ${LANG_ENGLISH} "Kinseam, its brushes, shapes and textures, and the Java runtime it runs on."
LangString DESC_Desktop ${LANG_ENGLISH} "Put a Kinseam shortcut on the desktop."
LangString DESC_Mcp ${LANG_ENGLISH} "Lets Claude (the Claude desktop app) see and drive Kinseam: brushes, colours, drawing, effects, Spout, songs. Only programs on this computer can connect. Restart Claude Desktop after installing."
!insertmacro MUI_FUNCTION_DESCRIPTION_BEGIN
  !insertmacro MUI_DESCRIPTION_TEXT ${SecMain} $(DESC_Main)
  !insertmacro MUI_DESCRIPTION_TEXT ${SecDesktop} $(DESC_Desktop)
  !insertmacro MUI_DESCRIPTION_TEXT ${SecMcp} $(DESC_Mcp)
!insertmacro MUI_FUNCTION_DESCRIPTION_END

; Removes the program only: Canvases, Songs, recordings and anything else you made stay.
Section "Uninstall"
  IfFileExists "$INSTDIR\runtime\bin\*.*" 0 +4
    Call un.KinseamClose
    StrCmp $0 "cancel" 0 +2
      Abort
  ; take the Kinseam MCP out of Claude Desktop's settings (while the bundled Java is still here)
  IfFileExists "$INSTDIR\runtime\bin\java.exe" 0 +3
    nsExec::ExecToLog '"$INSTDIR\runtime\bin\java.exe" -cp "$INSTDIR\Kinseam.jar" org.alchemy.mcp.Setup uninstall --dir "$INSTDIR"'
    Pop $0
  RMDir /r "$INSTDIR\mcp"
  Delete "$SMPROGRAMS\Kinseam.lnk"
  Delete "$DESKTOP\Kinseam.lnk"
  RMDir /r "$INSTDIR\runtime"
  RMDir /r "$INSTDIR\lib"
  RMDir /r "$INSTDIR\modules"
  RMDir /r "$INSTDIR\shapes"
  RMDir /r "$INSTDIR\textures"
  Delete "$INSTDIR\Kinseam.jar"
  Delete "$INSTDIR\Kinseam.ico"
  Delete "$INSTDIR\Start Kinseam.bat"
  Delete "$INSTDIR\INSTALL.txt"
  Delete "$INSTDIR\LICENSE.txt"
  Delete "$INSTDIR\MCP.txt"
  Delete "$INSTDIR\Uninstall Kinseam.exe"
  RMDir "$INSTDIR\update"
  RMDir "$INSTDIR\Canvases"
  RMDir "$INSTDIR\Songs"
  RMDir "$INSTDIR"
  DeleteRegKey HKCU "${UNINST_KEY}"
  DeleteRegKey HKCU "Software\Kinseam"
SectionEnd
