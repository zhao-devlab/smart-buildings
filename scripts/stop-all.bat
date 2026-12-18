@echo off
chcp 936 >nul
setlocal

echo ================================================
echo   建筑安全智能监控平台 - 一键暂停
echo ================================================

if /i "%~1"=="--with-mysql" (
  echo Docker MySQL 3380 is shared. Use --with-mysql only when idle.
  powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0stop-all.ps1" -WithMysql
) else (
  powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0stop-all.ps1"
)

echo.
echo 说明：
echo   - 默认停止后端、前端、模拟器，以及已启动的 AI/媒体服务；MySQL80 保持运行
echo   - 连同数据库一起停止：stop-all.bat --with-mysql
echo.
pause
endlocal
