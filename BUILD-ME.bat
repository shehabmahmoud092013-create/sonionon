@echo off
cd /d "%~dp0"
call gradlew.bat build
if errorlevel 1 (pause & exit /b)
explorer build\libs
pause
