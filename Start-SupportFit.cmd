@echo off
setlocal
cd /d "%~dp0" || exit /b 1
title SupportFit
set "APP_URL=http://127.0.0.14:18084/"
set "APP_JAR=build\libs\SupportFit-0.0.1-SNAPSHOT.jar"
where java.exe >nul 2>&1
if errorlevel 1 (
    echo Java 17 or newer is required. Check PATH.
    goto failed
)
powershell.exe -NoProfile -Command "try { $page=Invoke-WebRequest -UseBasicParsing -TimeoutSec 2 -Uri $env:APP_URL; if ($page.Content.Contains('official-panel')) { exit 0 } } catch {} exit 1"
if not errorlevel 1 (
    echo SupportFit is already running at %APP_URL%
    if /i not "%~1"=="--no-browser" start "" "%APP_URL%"
    exit /b 0
)
if not exist "%APP_JAR%" (
    call gradlew.bat bootJar
    if errorlevel 1 goto failed
)
if not exist ".supportfit\ansan\body\*.json" echo Local Ansan notice details are missing. Search results may be limited.
echo Starting SupportFit at %APP_URL%
echo Keep this window open. Press Ctrl+C to stop the server.
if /i not "%~1"=="--no-browser" start "" /b powershell.exe -NoProfile -Command "for ($n=0; $n -lt 60; $n++) { try { $page=Invoke-WebRequest -UseBasicParsing -TimeoutSec 2 -Uri $env:APP_URL; if ($page.Content.Contains('official-panel')) { Start-Process -FilePath $env:APP_URL; break } } catch {} Start-Sleep -Seconds 1 }"
java -jar "%APP_JAR%" --server.address=127.0.0.14 --server.port=18084
if errorlevel 1 goto failed
exit /b 0
:failed
echo SupportFit could not start. Check the message above.
if /i not "%~1"=="--no-browser" pause
exit /b 1