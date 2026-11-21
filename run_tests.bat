@echo off
chcp 65001 >nul
echo Derleniyor (Compiling Yugg Lord)...
if not exist build\classes mkdir build\classes
javac -encoding UTF-8 -d build\classes src\main\java\com\yugglord\world\*.java src\main\java\com\yugglord\core\*.java src\test\java\com\yugglord\world\*.java src\test\java\com\yugglord\core\*.java
if %errorlevel% neq 0 (
    echo [HATA] Derleme basarisiz oldu!
    pause
    exit /b %errorlevel%
)

echo.
java -cp build\classes com.yugglord.world.Phase1GridTest
echo.
java -cp build\classes com.yugglord.core.Phase2TickTest
echo.
java -cp build\classes com.yugglord.world.Phase3AltarStep1Test
echo.
java -cp build\classes com.yugglord.world.Phase3StorageAndWorkerTest
echo.
java -cp build\classes com.yugglord.world.Phase3MineAndTunnelTest
echo.
pause
