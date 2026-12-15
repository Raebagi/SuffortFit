@echo off
setlocal
cd /d "%~dp0" || exit /b 1
powershell -NoProfile -Command "$nodes=Get-CimInstance Win32_Process -Filter 'Name=''node.exe''' | Where-Object { $_.CommandLine -match 'node(?:\.exe)?\x22? scripts/share-demo\.cjs$' }; Get-CimInstance Win32_Process -Filter 'Name=''cloudflared.exe''' | Where-Object { $_.ParentProcessId -in $nodes.ProcessId -and $_.CommandLine -match 'tunnel --no-autoupdate --protocol http2 --url http://127\.0\.0\.1:\d+$' } | ForEach-Object { Stop-Process -Id $_.ProcessId }; Get-CimInstance Win32_Process -Filter 'Name=''java.exe''' | Where-Object { $_.CommandLine.Contains('SupportFit-0.0.1-SNAPSHOT.jar --server.address=127.0.0.12 --server.port=18081') -and $_.CommandLine.Contains('jdbc:h2:mem:demo;') } | ForEach-Object { Stop-Process -Id $_.ProcessId }"
echo Demo stop requested.
pause
