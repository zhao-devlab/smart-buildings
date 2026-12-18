@echo off
chcp 936 >nul
setlocal
set ROOT=%~dp0..

echo ================================================
echo   建筑安全智能监控平台 - 一键启动
echo ================================================

rem ---------- 1. Docker MySQL 8.0 ----------
powershell -NoProfile -ExecutionPolicy Bypass -File "%ROOT%\scripts\start-mysql80.ps1" || exit /b 1

rem ---------- 2. nginx-rtmp ----------
if not defined MEDIA_HOME set "MEDIA_HOME=D:\Dev\Server\Nginx\nginx-rtmp-1.2.1"
netstat -ano | findstr ":1935" | findstr LISTENING >nul
if errorlevel 1 (
  if exist "%MEDIA_HOME%\nginx.exe" (
    echo [2/6] 启动 nginx-rtmp（1935/8068）...
    start "nginx-rtmp" /D "%MEDIA_HOME%" nginx.exe
    timeout /t 2 /nobreak >nul
  ) else (
    echo [2/6] 未找到 nginx-rtmp：%MEDIA_HOME%
    echo       视频模拟将无法推流，请检查 MEDIA_HOME
  )
) else (
  echo [2/6] nginx-rtmp 已在运行（1935）
)

rem ---------- 3. 后端 ----------
rem 清理上次异常退出遗留的模拟推流，避免 Already publishing
powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { $_.Name -eq 'ffmpeg.exe' -and $_.CommandLine -like '*rtmp://127.0.0.1:1935/live/*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }"
if not defined FFMPEG_PATH set "FFMPEG_PATH=D:\Dev\Tools\ffmpeg\bin\ffmpeg.exe"
echo [3/6] 启动 Spring Boot 后端（端口 8080）...
start "Backend-8080" /D "%ROOT%\backend" cmd /k "mvn -DskipTests spring-boot:run"

rem ---------- 4. 前端 ----------
echo [4/6] 启动 Vue 前端（端口 5173）...
start "Frontend-5173" /D "%ROOT%\frontend\ConsSafetySystem" cmd /k "npm run dev -- --host 127.0.0.1 --port 5173"

rem ---------- 5. AI 推理服务 ----------
if not defined AI_PYTHON set "AI_PYTHON=D:\Dev\Python\Envs\airecognize\python.exe"
netstat -ano | findstr ":5000" | findstr LISTENING >nul
if not errorlevel 1 (
  echo [5/6] AI 推理服务已在运行（5000）
) else if exist "%AI_PYTHON%" (
  echo [5/6] 启动 AI 推理服务（5000）...
  start "AI-5000" /D "%ROOT%" cmd /k "scripts\start-ai.bat"
  timeout /t 2 /nobreak >nul
) else (
  echo [5/6] 未找到 AI Python 环境：%AI_PYTHON%
  echo       视频可播放，但不会产生 AI 告警
)

rem ---------- 6. 模拟器 ----------
echo [6/6] 启动 TCP 设备模拟器（端口 3000，自动模拟模式）...
start "Simulator-3000" /D "%ROOT%\tcpClient\tcpClient" cmd /k "set AUTO_DEMO=1&& npm start"

echo.
echo 全部服务已提交启动，请等待约 20 秒后访问：
echo   前端：http://127.0.0.1:5173
echo   模拟器：http://127.0.0.1:3000
echo   账号：admin / 123456
echo   数据库：127.0.0.1:3380 / db_build_safe
echo.
echo 课程演示模式：
echo   - TCP 模拟器自动发送全部设备数据（塔吊/升降机/高支模/深基坑/环境/喷淋）
echo   - 后端自动启动 4 路模拟视频流，AI 自动巡检
echo   - 关闭自动设备模拟：设置 AUTO_DEMO=0 后启动模拟器
echo   - 无需连接任何真实硬件
echo.
pause
endlocal
