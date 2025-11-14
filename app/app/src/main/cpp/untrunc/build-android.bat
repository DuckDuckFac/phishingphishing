@echo off
REM Build script for Windows to run Docker container and extract the .so file

setlocal enabledelayedexpansion

set SCRIPT_DIR=%~dp0
set PROJECT_ROOT=%SCRIPT_DIR%..\..\..\..\..
set UNTRUNC_DIR=%SCRIPT_DIR%
set OUTPUT_DIR=%PROJECT_ROOT%\app\src\main\jniLibs\arm64-v8a

echo 🐳 Building untrunc for Android using Docker...
echo 📁 Untrunc source: %UNTRUNC_DIR%
echo 📁 Output directory: %OUTPUT_DIR%

REM Create output directory
if not exist "%OUTPUT_DIR%" mkdir "%OUTPUT_DIR%"

REM Build Docker image
echo 🔨 Building Docker image...
docker build -f "%UNTRUNC_DIR%Dockerfile.android" -t untrunc-android-builder "%UNTRUNC_DIR%"
if errorlevel 1 (
    echo ❌ Docker build failed!
    exit /b 1
)

REM Run container and build
echo 🚀 Running build in container...
docker run --rm ^
    -v "%UNTRUNC_DIR%:/build" ^
    -v "%OUTPUT_DIR%:/output" ^
    untrunc-android-builder ^
    bash -c "cd /build && chmod +x build.sh && ./build.sh && cp libuntrunc.so /output/"

if errorlevel 1 (
    echo ❌ Docker run failed!
    exit /b 1
)

REM Verify output
if exist "%OUTPUT_DIR%\libuntrunc.so" (
    echo.
    echo ✅ Success! Library built and copied to:
    echo    %OUTPUT_DIR%\libuntrunc.so
    echo.
    echo 📊 File info:
    dir "%OUTPUT_DIR%\libuntrunc.so"
) else (
    echo ❌ Build failed - libuntrunc.so not found in output directory
    exit /b 1
)

