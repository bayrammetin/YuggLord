@echo off
setlocal
cd /d "%~dp0"
chcp 65001 >nul
java tools\RunTests.java
set "test_exit=%errorlevel%"
if "%~1"=="" pause
exit /b %test_exit%
