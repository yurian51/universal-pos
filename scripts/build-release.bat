@echo off
setlocal enabledelayedexpansion

REM Universal POS (Altavox Tech) — Windows Android Release Build & Packaging Automation
REM Required env vars for signed release:
REM   GOOGLE_SERVICES_JSON_BASE64 (Firebase Android client config)
REM   KEYSTORE_PATH (defaults to my-upload-key.jks in repo root)
REM   STORE_PASSWORD
REM   KEY_PASSWORD

set "ROOT_DIR=%~dp0.."
pushd "%ROOT_DIR%"

set "DEBUG_ONLY=false"
if /i "%~1"=="--debug-only" set "DEBUG_ONLY=true"

if exist "gradlew.bat" (
  set "GRADLE_CMD=gradlew.bat"
) else (
  where gradle >nul 2>nul
  if errorlevel 1 (
    echo ERROR: Neither gradlew.bat nor gradle was found in PATH.
    popd
    exit /b 1
  )
  set "GRADLE_CMD=gradle"
)

echo Using Gradle runner: %GRADLE_CMD%

if not exist "src\releases" mkdir "src\releases"

if "%DEBUG_ONLY%"=="true" (
  echo Building DEBUG APK and AAB ^(testing only - NOT a production release^)...
  call %GRADLE_CMD% clean || goto :fail
  call scripts\with-firebase-config.bat %GRADLE_CMD% :app:assembleDebug :app:bundleDebug --stacktrace || goto :fail

  if not exist "app\build\outputs\apk\debug\app-debug.apk" goto :fail
  if not exist "app\build\outputs\bundle\debug\app-debug.aab" goto :fail

  copy /y "app\build\outputs\apk\debug\app-debug.apk" "src\releases\app-debug.apk" >nul
  copy /y "app\build\outputs\bundle\debug\app-debug.aab" "src\releases\app-debug.aab" >nul

  certutil -hashfile "src\releases\app-debug.apk" SHA256 > "src\releases\app-debug.apk.sha256"
  certutil -hashfile "src\releases\app-debug.aab" SHA256 > "src\releases\app-debug.aab.sha256"
  echo Debug build artifacts copied to src\releases\
  popd
  exit /b 0
)

if "%KEYSTORE_PATH%"=="" set "KEYSTORE_PATH=%CD%\my-upload-key.jks"
if not exist "%KEYSTORE_PATH%" (
  echo ERROR: Upload keystore not found at "%KEYSTORE_PATH%"
  echo Set KEYSTORE_PATH, STORE_PASSWORD, and KEY_PASSWORD before running release builds.
  echo See docs\SIGNING_AND_RELEASE.md for instructions.
  popd
  exit /b 1
)

if "%STORE_PASSWORD%"=="" (
  echo ERROR: STORE_PASSWORD environment variable is not set.
  popd
  exit /b 1
)
if "%KEY_PASSWORD%"=="" (
  echo ERROR: KEY_PASSWORD environment variable is not set.
  popd
  exit /b 1
)
if not defined GOOGLE_SERVICES_JSON_BASE64 (
  echo ERROR: GOOGLE_SERVICES_JSON_BASE64 must be set for production release builds.
  popd
  exit /b 1
)

echo Running clean, unit tests, assembleRelease, and bundleRelease...
call %GRADLE_CMD% clean || goto :fail
call scripts\with-firebase-config.bat %GRADLE_CMD% :app:testDebugUnitTest --stacktrace || goto :fail
set "REQUIRE_GOOGLE_SERVICES_CONFIG=true"
call scripts\with-firebase-config.bat %GRADLE_CMD% :app:assembleRelease :app:bundleRelease --stacktrace || goto :fail
set "REQUIRE_GOOGLE_SERVICES_CONFIG="

set "APK_SRC=app\build\outputs\apk\release\app-release.apk"
set "AAB_SRC=app\build\outputs\bundle\release\app-release.aab"

if not exist "%APK_SRC%" goto :fail
if not exist "%AAB_SRC%" goto :fail

copy /y "%APK_SRC%" "src\releases\app-release.apk" >nul
copy /y "%AAB_SRC%" "src\releases\app-release.aab" >nul

certutil -hashfile "src\releases\app-release.apk" SHA256 > "src\releases\app-release.apk.sha256"
certutil -hashfile "src\releases\app-release.aab" SHA256 > "src\releases\app-release.aab.sha256"

echo Production release artifacts copied to src\releases\:
dir "src\releases\app-release.apk" "src\releases\app-release.aab"
popd
exit /b 0

:fail
echo ERROR: Android release build failed.
popd
exit /b 1
