@echo off
title 校园失物招领平台 - 停止

echo.
echo ============================================================
echo   正在停止校园失物招领平台的前后端服务...
echo ============================================================
echo.

rem 按窗口标题精确关闭启动脚本拉起的两个命令行窗口
taskkill /FI "WINDOWTITLE eq 失物招领-后端*" /T /F >nul 2>&1
taskkill /FI "WINDOWTITLE eq 失物招领-前端*" /T /F >nul 2>&1

rem 兜底：释放 8080 与 5173 端口上残留的进程
for /f "tokens=5" %%p in ('netstat -ano ^| findstr ":8080" ^| findstr "LISTENING"') do (
    taskkill /PID %%p /F >nul 2>&1
)
for /f "tokens=5" %%p in ('netstat -ano ^| findstr ":5173" ^| findstr "LISTENING"') do (
    taskkill /PID %%p /F >nul 2>&1
)

echo 服务已停止。
echo.
pause
