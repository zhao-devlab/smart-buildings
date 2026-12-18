@echo off
chcp 936 >nul
setlocal
if not defined MEDIA_HOME set "MEDIA_HOME=D:\Dev\Server\Nginx\nginx-rtmp-1.2.1"
if not defined FFMPEG set "FFMPEG=D:\Dev\Tools\ffmpeg\bin\ffmpeg.exe"
set "VIDEO=%~dp0..\frontend\ConsSafetySystem\public\videos\monitor-demo.mp4"

if not exist "%MEDIA_HOME%\nginx.exe" (
  echo [ERROR] 未找到 nginx-rtmp：%MEDIA_HOME%
  pause
  exit /b 1
)
if not exist "%FFMPEG%" (
  echo [ERROR] 未找到 FFmpeg：%FFMPEG%
  pause
  exit /b 1
)
if not exist "%VIDEO%" (
  echo [ERROR] 未找到模拟视频：%VIDEO%
  pause
  exit /b 1
)

netstat -ano | findstr ":1935" | findstr LISTENING >nul
if errorlevel 1 (
  echo [1/2] 启动 nginx-rtmp ...
  start "nginx-rtmp" /D "%MEDIA_HOME%" nginx.exe
  timeout /t 2 /nobreak >nul
) else (
  echo [1/2] nginx-rtmp 已运行
)

powershell -NoProfile -Command "$p = Get-CimInstance Win32_Process | Where-Object { $_.Name -eq 'ffmpeg.exe' -and $_.CommandLine -like '*monitor-demo.mp4*' }; if ($p) { exit 0 } else { exit 1 }"
if errorlevel 1 (
  echo [2/2] 启动模拟推流 test1 ...
  start "DemoStream" /MIN "%FFMPEG%" -re -stream_loop -1 -i "%VIDEO%" -c copy -f flv rtmp://127.0.0.1:1935/live/test1
) else (
  echo [2/2] 模拟推流已在运行
)

echo.
echo 推流地址：rtmp://127.0.0.1:1935/live/test1
echo HLS 地址：http://127.0.0.1:8068/hls/test1/index.m3u8
echo 摄像头 CM-001 会自动上线，后端每 5 秒自动识别并写告警。
echo 提示：若已在“施工场地-视频模拟”页面启用模拟，请勿再用本脚本重复推 test1。
pause
endlocal
