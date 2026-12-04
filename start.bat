@echo off
rem ===========================================================================
rem  ENUVEX - Job and Skills Matching System : start the app on localhost
rem
rem  Double-click this file, or run "start.bat" in the VS Code terminal.
rem  The pages and the /api endpoints are served by one Spring Boot process,
rem  so this is the only thing that has to be started.
rem
rem  Needs: JDK 21 on your PATH, plus backend\.env with the database password
rem  and a JWT secret (copied from backend\.env.example).
rem  Maven is used from PATH when present; otherwise one private copy is
rem  downloaded into .tools\ the first time, which is git-ignored.
rem ===========================================================================
setlocal EnableExtensions
title ENUVEX - localhost

rem Work from this file's own folder, wherever it was launched from.
cd /d "%~dp0"

set "BACKEND_DIR=%~dp0backend"
set "ENV_FILE=%BACKEND_DIR%\.env"
set "ENV_EXAMPLE=%BACKEND_DIR%\.env.example"
set "APP_URL=http://localhost:8080"
set "TOOLS_DIR=%~dp0.tools"
set "MAVEN_URL=https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip"

echo ==========================================================
echo   ENUVEX - Job and Skills Matching System
echo   Local address: %APP_URL%
echo ==========================================================
echo.

rem ------------------------------------------------------------------ Java
where java >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java is not on your PATH.
    echo         This project needs JDK 21 ^(Spring Boot 3.4^).
    echo         Install it, then close and reopen VS Code:
    echo             winget install EclipseAdoptium.Temurin.21.JDK
    echo.
    pause
    exit /b 1
)
echo [ok]   Java found:
java -version 2>&1 | findstr /i /c:"version"

set "JAVA_VER="
for /f "tokens=3" %%v in ('java -version 2^>^&1 ^| findstr /i version') do if not defined JAVA_VER set "JAVA_VER=%%~v"
set "JAVA_MAJOR="
for /f "delims=." %%a in ("%JAVA_VER%") do set "JAVA_MAJOR=%%a"
if "%JAVA_MAJOR%"=="1" set "JAVA_MAJOR=8"
if not defined JAVA_MAJOR set "JAVA_MAJOR=0"
if %JAVA_MAJOR% LSS 21 (
    echo [ERROR] Java %JAVA_VER% is too old. This project compiles for Java 21.
    echo         Install JDK 21, then close and reopen VS Code:
    echo             winget install EclipseAdoptium.Temurin.21.JDK
    echo.
    pause
    exit /b 1
)
echo        Java %JAVA_VER% can run this project.

rem ----------------------------------------------------------------- Maven
rem Prefer Maven from PATH; otherwise reuse or fetch a private copy in .tools\.
set "MVN_CMD="
for /f "delims=" %%i in ('where mvn.cmd 2^>nul') do if not defined MVN_CMD set "MVN_CMD=%%i"
if defined MVN_CMD goto :maven_on_path

for /d %%d in ("%TOOLS_DIR%\apache-maven-*") do if exist "%%~fd\bin\mvn.cmd" set "MVN_CMD=%%~fd\bin\mvn.cmd"
if defined MVN_CMD goto :maven_private

echo [info] Maven is not on your PATH.
echo        Downloading a private copy into .tools\ ^(about 9 MB, once^)...
if not exist "%TOOLS_DIR%" mkdir "%TOOLS_DIR%"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; [Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; $d='%TOOLS_DIR%'; $z=Join-Path $d 'maven.zip'; Invoke-WebRequest -Uri '%MAVEN_URL%' -OutFile $z -UseBasicParsing; Expand-Archive -Path $z -DestinationPath $d -Force; Remove-Item $z -Force"
for /d %%d in ("%TOOLS_DIR%\apache-maven-*") do if exist "%%~fd\bin\mvn.cmd" set "MVN_CMD=%%~fd\bin\mvn.cmd"
if not defined MVN_CMD (
    echo [ERROR] Could not download Maven.
    echo         Check your internet connection and try again, or install it:
    echo             winget install Apache.Maven
    echo.
    pause
    exit /b 1
)
goto :maven_private

:maven_on_path
echo [ok]   Maven found on PATH.
goto :maven_ready

:maven_private
echo [ok]   Maven ready ^(private copy in .tools^).
:maven_ready

rem ------------------------------------------------ force local PostgreSQL
rem Defense runs must never reach Supabase, even if backend\.env still holds
rem the example's Supabase values. These environment variables take
rem precedence over the imported .env file.
if "%DB_HOST%"=="" set "DB_HOST=127.0.0.1"
if "%DB_PORT%"=="" set "DB_PORT=5432"
if "%DB_NAME%"=="" set "DB_NAME=enuvex_demo"
if "%DB_USERNAME%"=="" set "DB_USERNAME=postgres"
if "%DB_PASSWORD%"=="" (
    set /p "DB_PASSWORD=Local PostgreSQL password for %DB_USERNAME% (blank = trust auth): "
)
set "DB_URL=jdbc:postgresql://%DB_HOST%:%DB_PORT%/%DB_NAME%?currentSchema=enuv"
if "%JWT_SECRET%"=="" (
    echo Generating a local JWT secret...
    for /f "delims=" %%a in ('powershell -NoProfile -Command "[Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))"') do set "JWT_SECRET=%%a"
)
echo [info] Using local database: %DB_URL%
echo.

rem ------------------------------------------------------- backend\.env file
if not exist "%ENV_FILE%" goto :make_env
findstr /b /c:"DB_PASSWORD=your-database-password" "%ENV_FILE%" >nul && goto :fill_env
findstr /b /c:"JWT_SECRET=replace-with-a-long-random-string" "%ENV_FILE%" >nul && goto :fill_env

echo [ok]   backend\.env found. Connecting to:
findstr /b /c:"DB_URL=" "%ENV_FILE%"
echo        ^(password and JWT secret are not printed^)
echo.

:env_done
rem ------------------------------------------------------------ port 8080
netstat -ano | findstr /c:"LISTENING" | findstr /c:":8080 " >nul
if not errorlevel 1 (
    echo [info] Something is already listening on port 8080.
    echo        If it is this app, it is already running - opening it now.
    echo        If not, close that program and run this file again.
    start "" "%APP_URL%"
    echo.
    pause
    exit /b 0
)

rem --------------------------------------------------- open the browser later
rem Wait until the app actually answers, then open the page. A fixed delay
rem would open the browser before Spring Boot is ready on a slow machine.
start "" /min powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -Command "for ($i = 0; $i -lt 120; $i++) { try { $r = Invoke-WebRequest -Uri '%APP_URL%/api/health' -UseBasicParsing -TimeoutSec 3; if ($r.StatusCode -eq 200) { Start-Process '%APP_URL%'; break } } catch { } Start-Sleep -Seconds 2 }"

rem ------------------------------------------------------------------ run
echo [run]  mvn spring-boot:run   ^(first build downloads dependencies^)
echo        Press Ctrl+C in this window to stop the server.
echo.
pushd "%BACKEND_DIR%"
call "%MVN_CMD%" spring-boot:run
set "RUN_EXIT=%ERRORLEVEL%"
popd

echo.
if not "%RUN_EXIT%"=="0" (
    echo [ERROR] The server stopped with exit code %RUN_EXIT%.
    echo         Scroll up for the first error. Common causes:
    echo           - wrong DB_PASSWORD in backend\.env
    echo           - port 8080 taken by another program
    echo           - JWT_SECRET missing or shorter than 32 characters
) else (
    echo [done] Server stopped.
)
echo.
pause
exit /b %RUN_EXIT%

rem ------------------------------------------------------- .env missing
:make_env
echo [setup] backend\.env is missing. Creating a local PostgreSQL config...
if "%DB_PASSWORD%"=="" set /p "DB_PASSWORD=Local PostgreSQL password for postgres (blank = trust auth): "
(
    echo DB_URL=jdbc:postgresql://127.0.0.1:5432/enuvex_demo?currentSchema=enuv
    echo DB_USERNAME=postgres
    echo DB_PASSWORD=%DB_PASSWORD%
    echo PORT=8080
) > "%ENV_FILE%"
if "%JWT_SECRET%"=="" (
    for /f "delims=" %%a in ('powershell -NoProfile -Command "[Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))"') do set "JWT_SECRET=%%a"
)
echo JWT_SECRET=%JWT_SECRET% >> "%ENV_FILE%"
echo [ok]   backend\.env created for local PostgreSQL.
echo.
goto :env_done

rem --------------------------------------------- .env still has placeholders
:fill_env
echo [setup] backend\.env still holds placeholder values.
echo         Runtime overrides will use local PostgreSQL anyway.
echo.
goto :env_done
