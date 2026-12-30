@echo off
title 校园失物招领平台 - 启动

rem ============================================================
rem  基于物品特征匹配的校园失物招领平台 - 一键启动
rem  双击本文件即可启动前后端服务并打开浏览器
rem ============================================================

rem 切换到本脚本所在目录（项目根目录），移动项目后依然可用
cd /d "%~dp0"

rem 避免系统环境变量劫持 Spring Boot 端口
set "SERVER__PORT="
set "SERVER__HOST="

echo.
echo ============================================================
echo   基于物品特征匹配的校园失物招领平台
echo ============================================================
echo.

rem ---------- 1. 定位 JDK（必须是 17 及以上） ----------
set "JAVA_BIN="
if exist "C:\Program Files\Java\jdk-25.0.2\bin\java.exe" set "JAVA_BIN=C:\Program Files\Java\jdk-25.0.2\bin\java.exe"
if not defined JAVA_BIN if exist "C:\Program Files\Java\jdk-21\bin\java.exe" set "JAVA_BIN=C:\Program Files\Java\jdk-21\bin\java.exe"
if not defined JAVA_BIN if exist "C:\Program Files\Java\jdk-17\bin\java.exe" set "JAVA_BIN=C:\Program Files\Java\jdk-17\bin\java.exe"
if not defined JAVA_BIN (
    echo [错误] 未找到 JDK 17 或更高版本。
    echo        请安装 JDK 17+，或手动修改本脚本中 JAVA_BIN 的路径。
    echo.
    pause
    exit /b 1
)
echo [环境] Java  : %JAVA_BIN%

rem ---------- 2. 定位 Node ----------
set "NODE_BIN="
if exist "D:\nodejes\node.exe" set "NODE_BIN=D:\nodejes\node.exe"
if not defined NODE_BIN if exist "C:\Program Files\nodejs\node.exe" set "NODE_BIN=C:\Program Files\nodejs\node.exe"
if not defined NODE_BIN (
    for /f "delims=" %%i in ('where node 2^>nul') do (
        if not defined NODE_BIN set "NODE_BIN=%%i"
    )
)
if not defined NODE_BIN (
    echo [错误] 未找到 Node.js，请先安装 Node.js 18 或更高版本。
    echo.
    pause
    exit /b 1
)
echo [环境] Node  : %NODE_BIN%

rem ---------- 3. 检查构建产物 ----------
if not exist "backend\target\campus-lost-found.jar" (
    echo [错误] 未找到后端构建产物 backend\target\campus-lost-found.jar
    echo        请先在 backend 目录执行：mvn clean package -DskipTests
    echo.
    pause
    exit /b 1
)
if not exist "frontend\node_modules" (
    echo [错误] 未找到前端依赖 frontend\node_modules
    echo        请先在 frontend 目录执行：npm install
    echo.
    pause
    exit /b 1
)
echo [检查] 后端 jar 与前端依赖均正常
echo.

rem ---------- 4. 启动后端（8080） ----------
echo [1/3] 正在启动后端服务（端口 8080）...
start "失物招领-后端" cmd /k ""%JAVA_BIN%" -jar "backend\target\campus-lost-found.jar" --server.port=8080"

rem ---------- 5. 启动前端（5173） ----------
echo [2/3] 正在启动前端服务（端口 5173）...
start "失物招领-前端" /D "%~dp0frontend" cmd /k ""%NODE_BIN%" "node_modules\vite\bin\vite.js" --port 5173"

rem ---------- 6. 等待就绪后打开浏览器 ----------
echo [3/3] 等待服务就绪（约 15 秒）...
timeout /t 15 /nobreak >nul

start "" "http://127.0.0.1:5173/"

echo.
echo ============================================================
echo   启动完成，已在浏览器打开
echo.
echo   访问地址： http://127.0.0.1:5173/
echo   管理员　： admin     / admin123
echo   普通用户： wuzongyu  / 123456
echo             wenwenjie / 123456
echo             caishenqi / 123456
echo             xiexinbo  / 123456
echo.
echo   关闭服务：双击「停止网站.bat」，或直接关掉两个弹出的命令行窗口
echo ============================================================
echo.
pause
