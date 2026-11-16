@echo off
chcp 65001 >nul
echo Yugg Lord - Gorsel Harita Onizleyicisi Derleniyor...
if not exist build\classes mkdir build\classes
javac -encoding UTF-8 -d build\classes src\main\java\com\yugglord\world\*.java src\main\java\com\yugglord\core\*.java src\main\java\com\yugglord\preview\*.java
if %errorlevel% neq 0 (
    echo [HATA] Derleme basarisiz oldu!
    pause
    exit /b %errorlevel%
)

echo Harita penceresi aciliyor...
java -cp build\classes com.yugglord.preview.MapPreviewApp
