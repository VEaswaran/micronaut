@echo off
rem One-click local run: double-click, or run from any directory. Stop with Ctrl+C.
rem Prerequisites (one time): JDK 25+, config\local.yml, and `gcloud auth application-default login`.
setlocal EnableExtensions
cd /d "%~dp0"
title hello - local

set "JAVA_CMD=java"
if defined JAVA_HOME set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
"%JAVA_CMD%" -version >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java was not found. Install JDK 25 or later and set JAVA_HOME or add java to PATH.
    goto :fail
)
set "JAVA_SPEC="
for /f "tokens=2 delims==" %%v in ('"%JAVA_CMD%" -XshowSettings:properties -version 2^>^&1 ^| findstr /c:java.specification.version') do set "JAVA_SPEC=%%v"
if defined JAVA_SPEC set "JAVA_SPEC=%JAVA_SPEC: =%"
if not defined JAVA_SPEC (
    echo [ERROR] Could not determine the Java version. Install JDK 25 or later.
    goto :fail
)
if %JAVA_SPEC% LSS 25 (
    echo [ERROR] Java %JAVA_SPEC% found; JDK 25 or later is required.
    goto :fail
)

if not exist "config\local.yml" (
    echo [ERROR] config\local.yml is missing.
    echo         Copy config\local.example.yml to config\local.yml and set your dev secret version reference.
    goto :fail
)

set "MICRONAUT_ENVIRONMENTS=local"
set "MICRONAUT_CONFIG_FILES=%~dp0config\local.yml"
set "MICRONAUT_SERVER_HOST=127.0.0.1"
if not defined MICRONAUT_SERVER_PORT set "MICRONAUT_SERVER_PORT=8080"
if not defined APP_LOG_LEVEL set "APP_LOG_LEVEL=INFO"

echo.
echo  Starting hello on http://localhost:%MICRONAUT_SERVER_PORT%  (log level %APP_LOG_LEVEL%)
echo  The first run downloads Gradle and dependencies; later runs reuse the cache.
echo  The client ID and Basic credentials are read from Secret Manager at startup (network access and ADC required).
echo.
echo  Try it from a second PowerShell window (values stay in variables, not on screen):
echo    $p = "YOUR_PROJECT_ID"
echo    $id = gcloud secrets versions access 1 --secret=hello-dev-client-id --project=$p
echo    $u = gcloud secrets versions access 1 --secret=hello-dev-basic-username --project=$p
echo    $pw = gcloud secrets versions access 1 --secret=hello-dev-basic-password --project=$p
echo    $auth = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("${u}:${pw}"))
echo    curl.exe -i -H "Authorization: Basic $auth" -H "X-Client-Id: $id" http://localhost:%MICRONAUT_SERVER_PORT%/hello
echo.
echo  Press Ctrl+C to stop.
echo.

call "%~dp0gradlew.bat" --console=plain --quiet run
set "RC=%ERRORLEVEL%"
if "%RC%"=="0" exit /b 0
echo.
echo [ERROR] The service stopped with exit code %RC%. See the log lines above:
echo         secret.load_failed     - check "field", "category" and "action" (ADC, IAM or secret reference)
echo         port already in use    - set MICRONAUT_SERVER_PORT to another port and retry
goto :fail_rc

:fail
set "RC=1"
:fail_rc
echo.
pause
exit /b %RC%
