@echo off
setlocal enabledelayedexpansion

REM ── Colors (limited in cmd) ─────────────────────
echo ===============================================
echo    ADS Metadata Extractor
echo ===============================================

REM ── Directories ─────────────────────────────────
set SCRIPT_DIR=%~dp0
set BASE_DIR=%SCRIPT_DIR%..

set PROPERTIES_FILE=%SCRIPT_DIR%run.properties
set LOGBACK_FILE=%BASE_DIR%\config\logback.xml

REM ── Logs directory ──────────────────────────────
set LOG_DIR=%BASE_DIR%\logs

if not exist "%LOG_DIR%" (
    mkdir "%LOG_DIR%"
)

REM ── Validate properties file ────────────────────
if not exist "%PROPERTIES_FILE%" (
    echo [ERROR] run.properties not found
    exit /b 1
)

REM ── Load properties ─────────────────────────────
for /f "tokens=1,* delims==" %%A in (%PROPERTIES_FILE%) do (
    if "%%A"=="java.path" set JAVA_PATH=%%B
    if "%%A"=="input.file" set INPUT_FILE=%%B
    if "%%A"=="jvm.xms" set JVM_XMS=%%B
    if "%%A"=="jvm.xmx" set JVM_XMX=%%B
)

REM Defaults
if "%JVM_XMS%"=="" set JVM_XMS=512m
if "%JVM_XMX%"=="" set JVM_XMX=2g

REM ── Resolve Java ────────────────────────────────
if defined JAVA_PATH (
    set JAVA_CMD=%JAVA_PATH%
) else if defined JAVA_HOME (
    set JAVA_CMD=%JAVA_HOME%\bin\java.exe
) else (
    set JAVA_CMD=java
)

where %JAVA_CMD% >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Java not found (need Java 17+)
    exit /b 1
)

REM ── Java version check ──────────────────────────
for /f "tokens=3 delims= " %%v in ('"%JAVA_CMD%" -version 2^>^&1 ^| findstr version') do (
    set VERSION=%%v
)

set VERSION=%VERSION:"=%
for /f "tokens=1 delims=." %%v in ("%VERSION%") do set JAVA_VERSION=%%v

if %JAVA_VERSION% LSS 17 (
    echo [ERROR] Java 17+ required. Found: %JAVA_VERSION%
    exit /b 1
)

echo [OK] Java version: %JAVA_VERSION%

REM ── Find JAR ────────────────────────────────────
set JAR_PATH=
for %%f in ("%BASE_DIR%\libs\ads-metadata-extractor*.jar") do (
    set JAR_PATH=%%f
    goto :jar_found
)

:jar_found
if "%JAR_PATH%"=="" (
    echo [ERROR] JAR not found in libs\
    exit /b 1
)

REM ── Validate input file ─────────────────────────
if "%INPUT_FILE%"=="" (
    echo [ERROR] input.file missing in run.properties
    exit /b 1
)

REM Convert relative → absolute
echo %INPUT_FILE% | findstr /r "^[A-Za-z]:\\" >nul
if errorlevel 1 (
    set INPUT_FILE=%BASE_DIR%\%INPUT_FILE%
)

if exist "%INPUT_FILE%\" (
    echo [ERROR] Input is a directory, expected file
    exit /b 1
)

if not exist "%INPUT_FILE%" (
    echo [ERROR] Input file not found: %INPUT_FILE%
    exit /b 1
)

REM ── Summary ─────────────────────────────────────
echo [OK] JAR   : %JAR_PATH%
echo [OK] Input : %INPUT_FILE%
echo [OK] Logs  : %LOG_DIR%

echo Starting application...
echo ===============================================

"%JAVA_CMD%" ^
  -Xms%JVM_XMS% ^
  -Xmx%JVM_XMX% ^
  -DLOG_DIR="%LOG_DIR%" ^
  -Dlogback.configurationFile="%LOGBACK_FILE%" ^
  -jar "%JAR_PATH%" ^
  "%INPUT_FILE%"

set EXIT_CODE=%ERRORLEVEL%

echo ===============================================

if %EXIT_CODE% EQU 0 (
    echo [SUCCESS] Completed
) else (
    echo [FAILED] Exit code: %EXIT_CODE%
)

exit /b %EXIT_CODE%