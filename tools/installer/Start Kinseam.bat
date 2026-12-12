@echo off
rem Kinseam launcher - uses the Java runtime installed with Kinseam (runtime\)
cd /d "%~dp0"
if exist "runtime\bin\javaw.exe" (
  start "" "runtime\bin\javaw.exe" --enable-native-access=ALL-UNNAMED -XX:+UseZGC -XX:SoftMaxHeapSize=768m -Djava.library.path=lib -jar Kinseam.jar
) else (
  start "" javaw --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -jar Kinseam.jar
)
