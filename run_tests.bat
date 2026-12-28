@echo off
setlocal
cd /d "%~dp0"
chcp 65001 >nul
if not exist build\classes mkdir build\classes
javac -encoding UTF-8 -d build\classes src\main\java\com\yugglord\world\*.java src\main\java\com\yugglord\core\*.java src\test\java\com\yugglord\world\*.java src\test\java\com\yugglord\core\*.java
if errorlevel 1 goto fail
if exist build\lib\ready-1.13.1 (
    echo LibGDX ekranlari derleniyor...
    javac -encoding UTF-8 -cp "build\classes;build\lib\*" -d build\classes src\main\java\com\yugglord\preview\*.java src\test\java\com\yugglord\preview\*.java
    if errorlevel 1 goto fail
)
if exist build\lib\ready-1.13.1 (
    java -cp build\classes com.yugglord.preview.UnitAnimatorTest
    if errorlevel 1 goto fail
    java -cp build\classes com.yugglord.preview.BuildingArtTest
    if errorlevel 1 goto fail
    java -cp "build\classes;build\lib\*" com.yugglord.preview.SettingsTest
    if errorlevel 1 goto fail
    java -cp build\classes com.yugglord.preview.LangTest
    if errorlevel 1 goto fail
    java -cp build\classes com.yugglord.preview.FontsTest
    if errorlevel 1 goto fail
    java -cp build\classes com.yugglord.preview.UpdateCheckTest
    if errorlevel 1 goto fail
)
for %%T in (world.Phase1GridTest core.Phase2TickTest world.Phase3AltarStep1Test world.Phase3StorageAndWorkerTest world.Phase3MineAndTunnelTest world.CampaignTest world.RefundTest world.SaveSlotsTest world.GuideTest world.Phase7Test world.Phase8Test world.Phase9Test world.CodexTest) do (
    java -cp build\classes com.yugglord.%%T
    if errorlevel 1 goto fail
)
if "%~1"=="" pause
exit /b 0
:fail
if "%~1"=="" pause
exit /b 1
