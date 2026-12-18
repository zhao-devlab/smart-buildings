@echo off
chcp 936 >nul
setlocal
if not defined MEDIA_HOME set "MEDIA_HOME=D:\Dev\Server\Nginx\nginx-rtmp-1.2.1"
if not exist "%MEDIA_HOME%\nginx.exe" (
  echo [ERROR] 未找到 nginx-rtmp：%MEDIA_HOME%
  echo 请检查 MEDIA_HOME，或从备份包重新解压到该目录。
  pause
  exit /b 1
)
netstat -ano | findstr ":1935" | findstr LISTENING >nul
if not errorlevel 1 (
  echo nginx-rtmp 已在运行（1935）。
) else (
  cd /d "%MEDIA_HOME%"
  start "nginx-rtmp" nginx.exe
  echo nginx-rtmp 已启动。
)
echo.
echo RTMP 推流：rtmp://127.0.0.1:1935/live/{推流码}
echo HLS 播放：http://127.0.0.1:8068/hls/{推流码}/index.m3u8
echo 状态页面：http://127.0.0.1:8068/stat
echo 示例视频：%MEDIA_HOME%\video\大屏演示.mp4
echo.
pause
endlocal
