@echo off
setlocal

if "%~1"=="" (
  echo Usage: %~nx0 ^<gradle-command^> [arguments...]
  exit /b 2
)

for %%I in ("%~dp0..") do set "ROOT_DIR=%%~fI"
set "CONFIG_FILE=%ROOT_DIR%\app\google-services.json"
set "CONFIG_TEMP="
set "CONFIG_CREATED=false"
set "BUILD_EXIT=1"

if exist "%CONFIG_FILE%" (
  echo ERROR: app\google-services.json must not be stored in the working tree. Remove it and provide GOOGLE_SERVICES_JSON_BASE64 instead.
  goto :cleanup
)

if not defined GOOGLE_SERVICES_JSON_BASE64 (
  if /i "%REQUIRE_GOOGLE_SERVICES_CONFIG%"=="true" (
    echo ERROR: Set GOOGLE_SERVICES_JSON_BASE64 for this build.
    goto :cleanup
  )
  echo GOOGLE_SERVICES_JSON_BASE64 is not set; building without Firebase configuration.
  goto :run
)

if not exist "%ROOT_DIR%\app\build" mkdir "%ROOT_DIR%\app\build"
set "CONFIG_TEMP=%ROOT_DIR%\app\build\google-services-%RANDOM%-%RANDOM%.tmp"
set "GOOGLE_SERVICES_CONFIG_TEMP=%CONFIG_TEMP%"
powershell -NoProfile -NonInteractive -Command "try { $bytes = [Convert]::FromBase64String(($env:GOOGLE_SERVICES_JSON_BASE64 -replace '\s','')); $json = [Text.Encoding]::UTF8.GetString($bytes) | ConvertFrom-Json -ErrorAction Stop; if (-not $json.client -or $json.client.Count -lt 1) { exit 1 }; [IO.File]::WriteAllBytes($env:GOOGLE_SERVICES_CONFIG_TEMP, $bytes) } catch { exit 1 }"
if errorlevel 1 (
  echo ERROR: GOOGLE_SERVICES_JSON_BASE64 is invalid or is not a Google Services JSON file.
  goto :cleanup
)
move /y "%CONFIG_TEMP%" "%CONFIG_FILE%" >nul
if errorlevel 1 (
  echo ERROR: Could not prepare the temporary Firebase build configuration.
  goto :cleanup
)
set "CONFIG_TEMP="
set "CONFIG_CREATED=true"

:run
call %*
set "BUILD_EXIT=%ERRORLEVEL%"

:cleanup
if "%CONFIG_CREATED%"=="true" del /f /q "%CONFIG_FILE%" >nul 2>nul
if defined CONFIG_TEMP del /f /q "%CONFIG_TEMP%" >nul 2>nul
exit /b %BUILD_EXIT%
