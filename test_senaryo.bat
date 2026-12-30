@echo off
rem Ucuncu sunusu bitmis hazir koloniyi acar. Lord: 1 Korhan, 2 Tasata, 3 Morya
set "lord=%~1"
if not defined lord set "lord=1"
call "%~dp0run_preview.bat" --scenario %lord%
if errorlevel 1 if "%~1"=="" pause
