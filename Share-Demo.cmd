@echo off
setlocal
cd /d "%~dp0" || exit /b 1
title SupportFit - Cloudflare demo
where node >nul 2>&1 || set "PATH=C:\Program Files\WindowsApps\OpenAI.CodexPrimaryRuntime.v26-1213-1200-0_26.1213.1200.0_x64__3k8sg7r9htsxt\dependencies\node\bin;%PATH%"
where node >nul || goto fail
where cloudflared >nul || goto fail
where java >nul || goto fail
set "SUPPORTFIT_REVIEW_KEY="
powershell -NoProfile -Command "if(Get-CimInstance Win32_Process -Filter 'Name=''node.exe''' | Where-Object { $_.CommandLine -match 'node(?:\.exe)?\x22? scripts/share-demo\.cjs$' }){exit 1}"
if errorlevel 1 (
 echo Demo sharing is already running. Run Stop-Demo.cmd before restarting.
 pause
 exit /b 1
)
if not exist "build\libs\SupportFit-0.0.1-SNAPSHOT.jar" goto fail
start "SupportFit - isolated demo" java -jar build/libs/SupportFit-0.0.1-SNAPSHOT.jar --server.address=127.0.0.12 --server.port=18081 "--spring.datasource.url=jdbc:h2:mem:demo;DB_CLOSE_DELAY=-1"
powershell -NoProfile -Command "for ($i=0;$i -lt 45;$i++){try{if((Invoke-WebRequest -UseBasicParsing -TimeoutSec 2 'http://127.0.0.12:18081/').Content.Contains('notice-filters')){exit 0}}catch{} Start-Sleep 1};exit 1"
if errorlevel 1 goto fail
echo Keep both windows open. Use Stop-Demo.cmd when done.
node scripts/share-demo.cjs
exit /b
:fail
echo Check Java, Node, cloudflared, and the demo JAR.
pause
