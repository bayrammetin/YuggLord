@echo off
setlocal
cd /d "%~dp0"
chcp 65001 >nul
if not exist build\lib\ready-1.13.1 (
    echo LibGDX indiriliyor...
    call mvn -B -ntp org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies "-DoutputDirectory=build/lib"
    if errorlevel 1 goto fail
    echo ok>build\lib\ready-1.13.1
)
if not exist build\classes mkdir build\classes
javac -encoding UTF-8 -cp "build\lib\*" -d build\classes src\main\java\com\yugglord\world\*.java src\main\java\com\yugglord\core\*.java src\main\java\com\yugglord\preview\*.java
if errorlevel 1 goto fail
java -cp "build\classes;build\lib\*" com.yugglord.preview.MapPreviewApp %*
if errorlevel 1 goto fail
exit /b 0
:fail
echo Yugg Lord baslatilamadi. Java 21 ve Maven kurulumunu kontrol edin.
if "%~1"=="" pause
exit /b 1
