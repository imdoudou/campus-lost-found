@echo off
rem =====================================================================
rem  Production launcher for Windows Server / Windows 10+
rem  Reads deploy\.env, then starts the backend jar with prod profile.
rem  Usage: double-click, or run in a service wrapper (nssm / WinSW).
rem =====================================================================
setlocal enabledelayedexpansion
cd /d "%~dp0.."

set "ENV_FILE=deploy\.env"
if not exist "%ENV_FILE%" (
    echo [ERROR] %ENV_FILE% not found.
    echo         Copy deploy\.env.example to deploy\.env and fill in real values.
    pause
    exit /b 1
)

rem ---- load KEY=VALUE pairs, skipping lines that start with # ----
for /f "usebackq eol=# tokens=1,* delims==" %%a in ("%ENV_FILE%") do (
    if not "%%~a"=="" set "%%~a=%%~b"
)

rem ---- prod profile is mandatory here ----
set "SPRING_PROFILES_ACTIVE=prod"

rem ---- locate jar ----
set "JAR=backend\target\campus-lost-found.jar"
if not exist "%JAR%" (
    echo [ERROR] %JAR% not found. Build it first:
    echo         cd backend ^&^& mvn clean package -DskipTests
    pause
    exit /b 1
)

rem ---- locate java: prefer JAVA_HOME (needs JDK 17+) ----
set "JAVA_EXE=java"
if defined JAVA_HOME set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"

echo =============================================================
echo  Campus Lost and Found - production mode
echo  Java   : %JAVA_EXE%
echo  Jar    : %JAR%
echo  DB     : %DB_HOST%:%DB_PORT%/%DB_NAME%
echo  Port   : %SERVER_PORT%
echo  Upload : %UPLOAD_DIR%
echo =============================================================
echo.

"%JAVA_EXE%" -XX:MaxRAMPercentage=75 -jar "%JAR%"
pause
