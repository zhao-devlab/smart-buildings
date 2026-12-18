@echo off
chcp 936 >nul
setlocal
if not defined MEDIA_HOME set "MEDIA_HOME=D:\Dev\Server\Nginx\nginx-rtmp-1.2.1"

echo 停止模拟推流 ...
powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.Name -eq 'ffmpeg.exe' -and $_.CommandLine -like '*monitor-demo.mp4*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }"

if exist "%MEDIA_HOME%\nginx.exe" (
  pushd "%MEDIA_HOME%"
  nginx.exe -s stop
  popd
)
echo 模拟推流已停止。
pause
endlocal
