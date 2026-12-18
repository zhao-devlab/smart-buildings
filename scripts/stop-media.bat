@echo off
chcp 936 >nul
setlocal
if not defined MEDIA_HOME set "MEDIA_HOME=D:\Dev\Server\Nginx\nginx-rtmp-1.2.1"
if not exist "%MEDIA_HOME%\nginx.exe" (
  echo [ERROR] Œ¥’“µΩ nginx-rtmp£∫%MEDIA_HOME%
  pause
  exit /b 1
)
cd /d "%MEDIA_HOME%"
nginx.exe -s stop
echo nginx-rtmp “—Õ£÷π°£
pause
endlocal
