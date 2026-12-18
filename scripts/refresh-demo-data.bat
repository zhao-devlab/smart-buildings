@echo off
chcp 936 >nul
setlocal
set ROOT=%~dp0..
set DB_HOST=127.0.0.1
set DB_PORT=3380
set DB_USER=legacyapp
set DB_NAME=db_build_safe
set "MYSQL_PWD="
set /p MYSQL_PWD=<"D:\Dev\Docker\Secrets\legacy80-app"
if not defined MYSQL_PWD exit /b 1
set "MYSQL=D:\Dev\Tools\MySQLClient-8.0.44\bin\mysql.exe --no-defaults --protocol=TCP -h%DB_HOST% -P%DB_PORT% -u%DB_USER% --default-character-set=utf8mb4"


if not defined PYTHON set "PYTHON=python"

echo ================================================
echo   刷新近 7 天演示数据
echo ================================================
pushd "%ROOT%"
"%PYTHON%" scripts\generate_recent_data.py || goto :error
%MYSQL% %DB_NAME% < db_recent.sql || goto :error
popd

echo.
echo 演示数据已刷新：db_recent.sql
echo 真实 AI 检测抓拍图（/ai_image/ai-*.png）不会被清理。
pause
exit /b 0

:error
echo.
echo 刷新失败，请检查 Python 与 MySQL 是否可用。
pause
exit /b 1
