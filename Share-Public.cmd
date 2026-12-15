@echo off
setlocal
cd /d "%~dp0" || exit /b 1
title SupportFit - Cloudflare demo
where node >nul 2>&1 || set "PATH=C:\Program Files\WindowsApps\OpenAI.CodexPrimaryRuntime.v26-1213-1200-0_26.1213.1200.0_x64__3k8sg7r9htsxt\dependencies\node\bin;%PATH%"
where node >nul || goto fail
where cloudflared >nul || goto fail
where java >nul || goto fail
set "SUPPORTFIT_REVIEW_KEY="
powershell -NoProfile -Command "if(Get-CimInstance Win32_Process -Filter 'Name=''node.exe''' | Where-Object { $_.CommandLine -match 'node(?:\.exe)?\x22? scripts/public-demo\.cjs$' }){exit 1}"
if errorlevel 1 (
 echo Demo sharing is already running. Run Stop-Public.cmd before restarting.
 pause
 exit /b 1
)
if not exist "build\libs\SupportFit-Public.jar" goto fail
start "SupportFit - isolated demo" java -jar build/libs/SupportFit-Public.jar --server.address=127.0.0.13 --server.port=18082 "--spring.datasource.url=jdbc:h2:mem:publicdemo;DB_CLOSE_DELAY=-1"
powershell -NoProfile -Command "for ($i=0;$i -lt 45;$i++){try{if((Invoke-WebRequest -UseBasicParsing -TimeoutSec 2 'http://127.0.0.13:18082/').Content.Contains('gov-benefits')){exit 0}}catch{} Start-Sleep 1};exit 1"
if errorlevel 1 goto fail
echo Keep both windows open. Use Stop-Public.cmd when done.
node scripts/public-demo.cjs
exit /b
:fail
echo Check Java, Node, cloudflared, and the demo JAR.
pause
