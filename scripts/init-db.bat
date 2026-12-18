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


echo ================================================
echo   初始化数据库：%DB_NAME%  (%DB_HOST%:%DB_PORT%)
echo   警告：将删除并重建该数据库！
echo ================================================
set /p CONFIRM=确认继续？输入 Y 回车：
if /i not "%CONFIRM%"=="Y" (
  echo 已取消
  exit /b 0
)

echo [1/3] 检查 MySQL 连接 ...
%MYSQL% -e "SELECT VERSION();"
if errorlevel 1 goto :error

echo [2/3] 重建数据库 %DB_NAME% ...
%MYSQL% -e "DROP DATABASE IF EXISTS `%DB_NAME%`; CREATE DATABASE `%DB_NAME%` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;"
if errorlevel 1 goto :error

echo [3/3] 导入完整数据库 db_build_safe.sql ...
%MYSQL% %DB_NAME% < "%ROOT%\db_build_safe.sql"
if errorlevel 1 goto :error

if exist "%ROOT%\db_recent.sql" (
  echo        刷新近 7 天演示数据 db_recent.sql ...
  %MYSQL% %DB_NAME% < "%ROOT%\db_recent.sql"
  if errorlevel 1 goto :error
) else (
  echo        未找到 db_recent.sql，可执行 python scripts\generate_recent_data.py 生成
)

echo.
echo 数据库初始化完成：%DB_NAME%
pause
exit /b 0

:error
echo.
echo 初始化失败，请检查 Docker MySQL 3380 是否已启动、账号密码是否正确。
pause
exit /b 1
