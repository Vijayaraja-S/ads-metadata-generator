@echo off

echo ========================================================
echo   ADS Metadata Extractor
echo ========================================================

set SCRIPT_DIR=%~dp0
set BASE_DIR=%SCRIPT_DIR%..

set JAR_NAME=ads-metadata-extractor-1.0.0.jar
set JAR_PATH=%BASE_DIR%\lib\%JAR_NAME%
set PROPERTIES_FILE=%SCRIPT_DIR%run.properties
set LOGBACK_FILE=%BASE_DIR%\config\logback.xml

REM ── check properties ─────────────────────────────────────
if not exist "%PROPERTIES_FILE%" (
    echo [ERROR] run.properties not found
    pause
    exit /b 1
)

REM ── load properties ──────────────────────────────────────
for /f "tokens=2 delims==" %%a in ('findstr "^java.path=" "%PROPERTIES_FILE%"') do set JAVA_PATH=%%a
for /f "tokens=2 delims==" %%a in ('findstr "^input.file=" "%PROPERTIES_FILE%"') do set INPUT_FILE=%%a
for /f "tokens=2 delims==" %%a in ('findstr "^jvm.xms=" "%PROPERTIES_FILE%"') do set JVM_XMS=%%a
for /f "tokens=2 delims==" %%a in ('findstr "^jvm.xmx=" "%PROPERTIES_FILE%"') do set JVM_XMX=%%a

if "%JVM_XMS%"=="" set JVM_XMS=512m
if "%JVM_XMX%"=="" set JVM_XMX=2g

REM ── resolve java ─────────────────────────────────────────
if defined JAVA_PATH (
    set JAVA_CMD=%JAVA_PATH%
) else if defined JAVA_HOME (
    set JAVA_CMD=%JAVA_HOME%\bin\java
) else (
    set JAVA_CMD=java
)

"%JAVA_CMD%" -version >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java not found
    pause
    exit /b 1
)

echo [OK] Java detected

REM ── validate jar ─────────────────────────────────────────
if not exist "%JAR_PATH%" (
    echo [ERROR] JAR not found: %JAR_PATH%
    pause
    exit /b 1
)

REM ── validate input ───────────────────────────────────────
if "%INPUT_FILE%"=="" (
    echo [ERROR] input.file missing in run.properties
    pause
    exit /b 1
)

if not "%INPUT_FILE:~1,1%"==":" (
    set INPUT_FILE=%BASE_DIR%\%INPUT_FILE%
)

if not exist "%INPUT_FILE%" (
    echo [ERROR] Input file not found: %INPUT_FILE%
    pause
    exit /b 1
)

echo [OK] JAR   : %JAR_PATH%
echo [OK] Input : %INPUT_FILE%
echo [OK] JVM   : -Xms%JVM_XMS% -Xmx%JVM_XMX%

echo ========================================================

REM ── run ──────────────────────────────────────────────────
"%JAVA_CMD%" ^
 -Xms%JVM_XMS% ^
 -Xmx%JVM_XMX% ^
 -XX:+UseG1GC ^
 -Dfile.encoding=UTF-8 ^
 -Dlogback.configurationFile="%LOGBACK_FILE%" ^
 -jar "%JAR_PATH%" ^
 "%INPUT_FILE%"

set EXIT_CODE=%ERRORLEVEL%

echo ========================================================

if %EXIT_CODE%==0 (
    echo [SUCCESS] Completed successfully
) else if %EXIT_CODE%==1 (
    echo [PARTIAL] Completed with warnings
) else (
    echo [FAILED] Execution failed
)

pause
exit /b %EXIT_CODE%