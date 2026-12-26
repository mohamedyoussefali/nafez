@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"
title NAFEZ - Build APK
echo ================================================
echo   NAFEZ - build the Android APK
echo ================================================
echo.

rem ---------- version: one file for the APK and the desktop JAR ----------
set "CODE="
set "VER="
for /f "usebackq delims=" %%L in ("%~dp0version.txt") do (
  if not defined CODE (set "CODE=%%L") else if not defined VER set "VER=%%L"
)
if not defined CODE goto noversion
if not defined VER goto noversion
echo [1/6] Version: %VER% (%CODE%)
echo.

rem ---------- Java 17: the JDK inside tools comes first ----------
set "JHOME="
for /d %%D in ("%~dp0tools\jdk-*") do if exist "%%~fD\bin\javac.exe" if not defined JHOME set "JHOME=%%~fD"
if not defined JHOME if exist "%~dp0tools\jdk\bin\javac.exe" set "JHOME=%~dp0tools\jdk"
if not defined JHOME if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JHOME=%JAVA_HOME%"
if not defined JHOME goto nojava
set "PATH=%JHOME%\bin;%PATH%"
echo [2/6] Java: %JHOME%
echo.

rem ---------- Android SDK ----------
set "SDK="
if exist "%~dp0tools\android-sdk\build-tools" set "SDK=%~dp0tools\android-sdk"
if not defined SDK if defined ANDROID_HOME if exist "%ANDROID_HOME%\build-tools" set "SDK=%ANDROID_HOME%"
if not defined SDK goto nosdk
set "ANDROID_HOME=%SDK%"
set "ANDROID_SDK_ROOT=%SDK%"
echo [3/6] Android SDK: %SDK%

rem newest build-tools
set "BT="
set "BTNUM="
for /f "delims=" %%D in ('dir /b /ad "%SDK%\build-tools" 2^>nul') do (
  set "N=%%D"
  set "N=!N:.=!"
  if not defined BTNUM (set "BTNUM=!N!" & set "BT=%SDK%\build-tools\%%D") else if !N! GTR !BTNUM! (set "BTNUM=!N!" & set "BT=%SDK%\build-tools\%%D")
)
if not defined BT goto nosdk
rem newest platform
set "AJ="
set "PLNUM="
for /f "delims=" %%D in ('dir /b /ad "%SDK%\platforms" 2^>nul') do (
  set "N=%%D"
  set "N=!N:android-=!"
  if not defined PLNUM (set "PLNUM=!N!" & set "AJ=%SDK%\platforms\%%D\android.jar") else if !N! GTR !PLNUM! (set "PLNUM=!N!" & set "AJ=%SDK%\platforms\%%D\android.jar")
)
if not exist "!AJ!" goto nosdk
echo [3/6] build-tools: %BT%
echo [3/6] android.jar: !AJ!
echo.

rem ---------- signing key ----------
set "KS=%~dp0key\nafez-trial.jks"
if not exist "%KS%" goto nokey
set "KSPASS="
if exist "%~dp0key\keystore-password.txt" set /p KSPASS=<"%~dp0key\keystore-password.txt"
if not defined KSPASS set /p KSPASS=Keystore password: 
if not defined KSPASS goto nopass
echo [4/6] Signing key: %KS%
echo.

rem ---------- build ----------
set "W=%TEMP%\nafez-apk"
if exist "%W%" rmdir /s /q "%W%"
mkdir "%W%\cls" 2>nul
mkdir "%W%\dex" 2>nul
mkdir "%W%\gen" 2>nul
copy /y "%~dp0src\com\nafez\app\*.java" "%W%\" >nul
copy /y "%~dp0AndroidManifest.xml" "%W%\AndroidManifest.xml" >nul

rem version into the manifest copy
powershell -NoProfile -Command "$p='%W%\AndroidManifest.xml'; $t=Get-Content -Raw -Encoding UTF8 $p; $t=$t -replace 'android:versionCode=\"[0-9]*\"','android:versionCode=\"%CODE%\"'; $t=$t -replace 'android:versionName=\"[^\"]*\"','android:versionName=\"%VER%\"'; Set-Content -NoNewline -Encoding UTF8 $p $t"
if errorlevel 1 goto manifestfail

echo [5/6] Building (resources, java, dex, align, sign)...
echo.
"%BT%\aapt2.exe" compile --dir "%~dp0res" -o "%W%\res.zip"
if errorlevel 1 goto buildfail
"%BT%\aapt2.exe" link -o "%W%\base.apk" -I "!AJ!" --manifest "%W%\AndroidManifest.xml" -A "%~dp0assets" --min-sdk-version 24 --target-sdk-version 34 -R "%W%\res.zip" --auto-add-overlay --java "%W%\gen"
if errorlevel 1 goto buildfail
"%JHOME%\bin\javac.exe" -encoding UTF-8 -nowarn -source 8 -target 8 -bootclasspath "!AJ!" -cp "!AJ!" -d "%W%\cls" "%W%\*.java" "%W%\gen\com\nafez\app\R.java"
if errorlevel 1 goto buildfail
pushd "%W%\cls"
"%JHOME%\bin\jar.exe" cf "%W%\classes.jar" .
popd
call "%BT%\d8.bat" --min-api 24 --lib "!AJ!" --output "%W%\dex" "%W%\classes.jar"
if errorlevel 1 goto buildfail
pushd "%W%\dex"
"%JHOME%\bin\jar.exe" ufM "%W%\base.apk" classes.dex
popd
"%BT%\zipalign.exe" -f -p 4 "%W%\base.apk" "%W%\aligned.apk"
if errorlevel 1 goto buildfail
if not exist "%~dp0dist" mkdir "%~dp0dist"
if exist "%~dp0dist\*.apk" del /q "%~dp0dist\*.apk"
if exist "%~dp0dist\*.idsig" del /q "%~dp0dist\*.idsig"
echo %KSPASS%> "%W%\pw.txt"
echo %KSPASS%>> "%W%\pw.txt"
"%BT%\apksigner.bat" sign --ks "%KS%" --ks-pass stdin --key-pass stdin --out "%~dp0dist\nafez-%VER%.apk" "%W%\aligned.apk" < "%W%\pw.txt"
if errorlevel 1 goto signfail
del /q "%W%\pw.txt" >nul 2>nul

echo.
echo ================================================
echo   APK built
echo ================================================
for %%F in ("%~dp0dist\nafez-%VER%.apk") do echo   File: %%~fF
for %%F in ("%~dp0dist\nafez-%VER%.apk") do echo   Size: %%~zF bytes
echo.
echo   sha256:
certutil -hashfile "%~dp0dist\nafez-%VER%.apk" SHA256 | findstr /v ":"
echo.
start "" explorer /select,"%~dp0dist\nafez-%VER%.apk"
goto done

:noversion
echo ERROR: version.txt is missing or empty. It must hold two lines: version code, then version name.
goto done
:nojava
echo ERROR: no JDK found. Put a JDK 17 folder in tools\ (name starting with jdk-), or install Java 17 and set JAVA_HOME.
goto done
:nosdk
echo ERROR: no Android SDK found in tools\android-sdk, and ANDROID_HOME is not set.
echo Put the SDK folder in tools\android-sdk (it must contain build-tools and platforms).
goto done
:nokey
echo ERROR: the signing key is not at key\nafez-trial.jks
echo Put nafez-trial.jks in the key folder. Every build must be signed with the same key.
goto done
:nopass
echo ERROR: no keystore password given.
goto done
:manifestfail
echo ERROR: could not write the version number into the manifest copy.
goto done
:buildfail
echo ERROR: the build failed. Read the messages above.
goto done
:signfail
echo ERROR: signing failed. Check the keystore and its password.
goto done
:done
echo.
echo Press any key to close this window.
pause >nul
endlocal
exit /b 0
