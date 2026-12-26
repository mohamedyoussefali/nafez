@echo off
setlocal
cd /d "%~dp0"
title NAFEZ - Unpack the JavaFX files
echo ================================================
echo   NAFEZ - unpack the JavaFX files for the JAR build
echo ================================================
echo.
if exist "%~dp0tools\javafx\natives\win-x64" goto already
if not exist "%~dp0tools\javafx\natives\jfx-natives.zip.part0" goto noparts
echo Joining the parts...
copy /b "%~dp0tools\javafx\natives\jfx-natives.zip.part0+%~dp0tools\javafx\natives\jfx-natives.zip.part1+%~dp0tools\javafx\natives\jfx-natives.zip.part2+%~dp0tools\javafx\natives\jfx-natives.zip.part3+%~dp0tools\javafx\natives\jfx-natives.zip.part4+%~dp0tools\javafx\natives\jfx-natives.zip.part5+%~dp0tools\javafx\natives\jfx-natives.zip.part6" "%TEMP%\jfx-natives.zip" >nul
if not exist "%TEMP%\jfx-natives.zip" goto joinfail
echo Extracting...
powershell -NoProfile -Command "Expand-Archive -Force -Path '%TEMP%\jfx-natives.zip' -DestinationPath '%~dp0tools\javafx'"
if errorlevel 1 goto unpackfail
del /q "%TEMP%\jfx-natives.zip" >nul 2>nul
echo.
echo Done. JavaFX natives are now in tools\javafx\natives
goto done
:already
echo Already unpacked - nothing to do.
goto done
:noparts
echo ERROR: tools\javafx\natives\jfx-natives.zip.part0 is missing.
echo Download all jfx-natives.zip.part0 .. part6 into tools\javafx\natives\ and run this again.
goto done
:joinfail
echo ERROR: could not join the parts. Make sure all 7 parts are in tools\javafx\natives\.
goto done
:unpackfail
echo ERROR: extraction failed.
goto done
:done
echo.
echo Press any key to close this window.
pause >nul
endlocal
exit /b 0
