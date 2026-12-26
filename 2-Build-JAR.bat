@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"
title NAFEZ - Build universal JAR
echo ================================================
echo   NAFEZ - build the universal desktop JAR
echo   (Windows + Linux + macOS inside one file)
echo ================================================
echo.

set "CODE="
set "VER="
for /f "usebackq delims=" %%L in ("%~dp0version.txt") do (
  if not defined CODE (set "CODE=%%L") else if not defined VER set "VER=%%L"
)
if not defined CODE goto noversion
if not defined VER goto noversion
echo [1/4] Version: %VER% (%CODE%)
echo.

set "JHOME="
for /d %%D in ("%~dp0tools\jdk-*") do if exist "%%~fD\bin\javac.exe" if not defined JHOME set "JHOME=%%~fD"
if not defined JHOME if exist "%~dp0tools\jdk\bin\javac.exe" set "JHOME=%~dp0tools\jdk"
if not defined JHOME if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JHOME=%JAVA_HOME%"
if not defined JHOME goto nojava
set "PATH=%JHOME%\bin;%PATH%"
echo [2/4] Java: %JHOME%

set "LIB=%~dp0tools\javafx\lib"
set "NAT=%~dp0tools\javafx\natives"
if not exist "%LIB%\javafx.web.jar" goto nojfx
if not exist "%NAT%\win-x64" call "%~dp00-Unpack-JavaFX.bat"
if not exist "%NAT%\win-x64" goto nojfx
echo [2/4] JavaFX classes: %LIB%
echo [2/4] JavaFX natives: %NAT%
echo.

set "W=%TEMP%\nafez-jar"
if exist "%W%" rmdir /s /q "%W%"
mkdir "%W%\cls\nafez" 2>nul

echo [3/4] Compiling...
pushd "%W%\cls"
for %%J in (javafx.base javafx.graphics javafx.controls javafx.web javafx.media javafx.fxml) do "%JHOME%\bin\jar.exe" xf "%LIB%\%%J.jar"
if exist module-info.class del /q module-info.class
popd
if errorlevel 1 goto buildfail

> "%W%\cls\nafez\BuildInfo.java" echo package nafez;
>> "%W%\cls\nafez\BuildInfo.java" echo public class BuildInfo { public static final int CODE = %CODE%; public static final String NAME = "%VER%"; }
"%JHOME%\bin\javac.exe" -encoding UTF-8 -nowarn -cp "%LIB%\javafx.base.jar;%LIB%\javafx.graphics.jar;%LIB%\javafx.controls.jar;%LIB%\javafx.web.jar" -d "%W%\cls" "%W%\cls\nafez\BuildInfo.java" "%~dp0desktop\src\nafez\Desktop.java" "%~dp0desktop\src\nafez\Launcher.java"
if errorlevel 1 goto buildfail
del /q "%W%\cls\nafez\BuildInfo.java"
mkdir "%W%\cls\assets\fonts" 2>nul
copy /y "%~dp0assets\tree.json" "%W%\cls\assets\" >nul
copy /y "%~dp0assets\tree_compumarts.json" "%W%\cls\assets\" >nul
copy /y "%~dp0assets\tree_elyamama.json" "%W%\cls\assets\" >nul
copy /y "%~dp0assets\tree_alfrensia.json" "%W%\cls\assets\" >nul
copy /y "%~dp0assets\sources.json" "%W%\cls\assets\" >nul
copy /y "%~dp0assets\fonts\Almarai-ExtraBold.ttf" "%W%\cls\assets\fonts\" >nul
> "%W%\manifest.txt" echo Main-Class: nafez.Launcher

echo [4/4] Packing...
if not exist "%~dp0dist" mkdir "%~dp0dist"
if exist "%~dp0dist\*.jar" del /q "%~dp0dist\*.jar"
pushd "%W%\cls"
"%JHOME%\bin\jar.exe" cfm "%~dp0dist\nafez-universal-%VER%.jar" "%W%\manifest.txt" . -C "%~dp0tools\javafx" natives
popd
if errorlevel 1 goto buildfail

echo.
echo ================================================
echo   JAR built - one file for Windows, Linux and macOS
echo ================================================
for %%F in ("%~dp0dist\nafez-universal-%VER%.jar") do echo   File: %%~fF
for %%F in ("%~dp0dist\nafez-universal-%VER%.jar") do echo   Size: %%~zF bytes
echo.
echo   sha256:
certutil -hashfile "%~dp0dist\nafez-universal-%VER%.jar" SHA256 | findstr /v ":"
echo.
echo   Run it with: 3-Run-JAR.bat
start "" explorer /select,"%~dp0dist\nafez-universal-%VER%.jar"
goto done

:noversion
echo ERROR: version.txt is missing or empty. It must hold two lines: version code, then version name.
goto done
:nojava
echo ERROR: no JDK found. Put a JDK 17 folder in tools\, or install Java 17 and set JAVA_HOME.
goto done
:nojfx
echo ERROR: JavaFX is missing.
echo Expected: tools\javafx\lib\*.jar and tools\javafx\natives\ (win-x64, linux-x64, mac-x64, mac-aarch64)
goto done
:buildfail
echo ERROR: the build failed. Read the messages above.
goto done
:done
echo.
echo Press any key to close this window.
pause >nul
endlocal
exit /b 0
