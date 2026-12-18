@echo off
chcp 936 >nul
setlocal
if not defined AI_PYTHON set "AI_PYTHON=D:\Dev\Python\Envs\airecognize\python.exe"
if not defined MODELSCOPE_CACHE set "MODELSCOPE_CACHE=D:\Dev\Cache\ModelsScope"
if not defined AI_HOST set "AI_HOST=127.0.0.1"
if not defined AI_PORT set "AI_PORT=5000"
if not exist "%AI_PYTHON%" (
  echo [ERROR] 未找到 AI Python 环境：%AI_PYTHON%
  echo 请先执行 scripts\setup-ai-env.bat 创建环境。
  pause
  exit /b 1
)
if not exist "%MODELSCOPE_CACHE%" mkdir "%MODELSCOPE_CACHE%"
cd /d "%~dp0..\ai-service"
echo 启动 AI 服务：http://%AI_HOST%:%AI_PORT%
"%AI_PYTHON%" main.py
pause
endlocal
