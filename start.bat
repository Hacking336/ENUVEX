@echo off
setlocal enabledelayedexpansion
title ENUVEX - local defense runner

rem Always run from the folder that contains this script.
set "ROOT=%~dp0"
cd /d "%ROOT%backend"

echo ============================================
echo  ENUVEX - local defense startup
echo ============================================

rem ---------------------------------------------------------------------------
rem Local PostgreSQL settings. These OVERRIDE any Supabase values so the app
rem never tries to reach the remote database (and its password) during defense.
rem ---------------------------------------------------------------------------
if "%DB_HOST%"=="" set "DB_HOST=127.0.0.1"
if "%DB_PORT%"=="" set "DB_PORT=5432"
if "%DB_NAME%"=="" set "DB_NAME=enuvex_demo"
if "%DB_USERNAME%"=="" set "DB_USERNAME=postgres"

if "%DB_PASSWORD%"=="" (
    set /p "DB_PASSWORD=Local PostgreSQL password for user %DB_USERNAME% (blank = trust auth): "
)

set "DB_URL=jdbc:postgresql://%DB_HOST%:%DB_PORT%/%DB_NAME%?currentSchema=enuv"

rem JWT secret is mandatory; generate a local one if it is not provided.
if "%JWT_SECRET%"=="" (
    echo Generating a local JWT secret...
    for /f "delims=" %%a in ('powershell -NoProfile -Command "[Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))"') do set "JWT_SECRET=%%a"
)

if "%PORT%"=="" set "PORT=8080"

echo.
echo DB_URL      = %DB_URL%
echo DB_USERNAME = %DB_USERNAME%
echo PORT        = %PORT%
echo.

rem Best-effort: start a local PostgreSQL service (Windows) if it is installed.
net start postgresql-x64-16 >nul 2>nul
net start postgresql-x64-15 >nul 2>nul
net start postgresql >nul 2>nul

rem Best-effort: create the demo database if psql is on PATH. Errors are ignored
rem (the database may already exist, which is fine).
where psql >nul 2>nul
if %errorlevel%==0 (
    echo Ensuring database "%DB_NAME%" exists...
    set "PGPASSWORD=%DB_PASSWORD%"
    psql -h %DB_HOST% -p %DB_PORT% -U %DB_USERNAME% -d postgres -c "CREATE DATABASE %DB_NAME%;" >nul 2>nul
)

rem Write a git-ignored .env next to the jar so Spring Boot reads it automatically.
(
    echo DB_URL=%DB_URL%
    echo DB_USERNAME=%DB_USERNAME%
    echo DB_PASSWORD=%DB_PASSWORD%
    echo JWT_SECRET=%JWT_SECRET%
    echo PORT=%PORT%
) > .env
echo Wrote backend\.env (git-ignored, local only).

rem ---------------------------------------------------------------------------
rem Build (skip with SKIP_BUILD=1 if a jar already exists).
rem ---------------------------------------------------------------------------
if "%SKIP_BUILD%"=="1" goto :run
echo.
echo Building the application (mvn -DskipTests package)...
call mvn -B -DskipTests package
if errorlevel 1 (
    echo.
    echo BUILD FAILED. See the errors above.
    pause
    exit /b 1
)

:run
rem ---------------------------------------------------------------------------
rem Run the most recently built jar.
rem ---------------------------------------------------------------------------
set "JAR="
for %%j in (target\*.jar) do set "JAR=%%j"
if "%JAR%"=="" (
    echo No jar found in backend\target. Build first.
    pause
    exit /b 1
)
echo.
echo Starting %JAR% on port %PORT% ...
echo Open http://127.0.0.1:%PORT%/login.html
echo.
java -jar "%JAR%"
pause