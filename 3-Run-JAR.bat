@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"
title NAFEZ - Run the desktop JAR
echo ================================================
echo   NAFEZ - run the desktop JAR
echo ================================================
echo.

set "VER="
for /f "usebackq delims=" %%L in ("%~dp0version.txt") do if not defined CODE (set "CODE=%%L") else if not defined VER set "VER=%%L"
set "JAR=%~dp0dist\nafez-universal-%VER%.jar"
if not exist "%JAR%" goto nojar

set "JHOME="
for /d %%D in ("%~dp0tools\jdk-*") do if exist "%%~fD\bin\javaw.exe" if not defined JHOME set "JHOME=%%~fD"
if not defined JHOME if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JHOME=%JAVA_HOME%"
if not defined JHOME goto nojava

echo Starting %JAR%
start "" "%JHOME%\bin\javaw.exe" -jar "%JAR%"
echo.
echo The window should open in a moment. This console closes by itself.
timeout /t 3 >nul
exit /b 0

:nojar
echo ERROR: dist\nafez-universal-%VER%.jar is not there.
echo Run 2-Build-JAR.bat first.
goto done
:nojava
echo ERROR: no Java found. Install Java 17, or put a JDK in tools\.
goto done
:done
echo.
echo Press any key to close this window.
pause >nul
endlocal
exit /b 0
