@echo off
rem ===========================================================================
rem  ENUVEX - Job & Skills Matching System : start the app on localhost
rem
rem  Double-click this file, or run "start.bat" in the VS Code terminal.
rem  The pages and the /api endpoints are served by one Spring Boot process,
rem  so this is the only thing that has to be started.
rem
rem  Needs: JDK 21 and Maven 3.9+ on your PATH, plus backend\.env with the
rem  database password and a JWT secret (copied from backend\.env.example).
rem ===========================================================================
setlocal EnableExtensions
title ENUVEX - localhost

rem Work from this file's own folder, wherever it was launched from.
cd /d "%~dp0"

set "BACKEND_DIR=%~dp0backend"
set "ENV_FILE=%BACKEND_DIR%\.env"
set "ENV_EXAMPLE=%BACKEND_DIR%\.env.example"
set "APP_URL=http://localhost:8080"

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
echo        The app targets JDK 21. A newer JDK works too; an older one fails the build.

rem ----------------------------------------------------------------- Maven
where mvn >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Maven is not on your PATH ^(the "mvn" command^).
    echo         Install it, then close and reopen VS Code:
    echo             winget install Apache.Maven
    echo         Maven still needs JAVA_HOME set to your JDK 21 folder.
    echo.
    pause
    exit /b 1
)
echo [ok]   Maven found.

rem ------------------------------------------------------- backend\.env file
if not exist "%ENV_FILE%" goto :make_env
findstr /b /c:"DB_PASSWORD=your-database-password" "%ENV_FILE%" >nul && goto :fill_env
findstr /b /c:"JWT_SECRET=replace-with-a-long-random-string" "%ENV_FILE%" >nul && goto :fill_env

echo [ok]   backend\.env found. Connecting to:
findstr /b /c:"DB_URL=" "%ENV_FILE%"
echo        ^(password and JWT secret are not printed^)
echo.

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
call mvn spring-boot:run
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
echo [setup] backend\.env is missing.
echo         Creating it from backend\.env.example with a fresh JWT secret...
copy /y "%ENV_EXAMPLE%" "%ENV_FILE%" >nul
powershell -NoProfile -Command "$p='%ENV_FILE%'; $s=[guid]::NewGuid().ToString('N')+[guid]::NewGuid().ToString('N'); $c=[IO.File]::ReadAllText($p); $c=$c -replace 'JWT_SECRET=[^\r\n]*', ('JWT_SECRET=' + $s); [IO.File]::WriteAllText($p, $c)"
if errorlevel 1 (
    echo [warn] Could not generate a JWT secret automatically - set it by hand.
) else (
    echo [ok]   JWT_SECRET generated and written.
)
echo.
echo         Still needed: DB_PASSWORD, from Supabase
echo         Project Settings -> Database. Edit the file that just opened,
echo         save it, then run this start.bat again.
echo.
start "" notepad "%ENV_FILE%"
pause
exit /b 2

rem --------------------------------------------- .env still has placeholders
:fill_env
echo [setup] backend\.env still holds the example placeholder values.
echo         Fill in DB_PASSWORD ^(Supabase -^> Project Settings -^> Database^)
echo         and a JWT_SECRET of at least 32 characters, save the file,
echo         then run this start.bat again.
echo.
start "" notepad "%ENV_FILE%"
pause
exit /b 2
