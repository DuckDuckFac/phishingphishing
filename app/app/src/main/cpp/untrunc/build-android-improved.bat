@echo off
REM Improved build script for Windows - uses enhanced build process
REM Fixes libm.so.6 dependency issue

setlocal enabledelayedexpansion

set SCRIPT_DIR=%~dp0
set PROJECT_ROOT=%SCRIPT_DIR%..\..\..\..\..
set UNTRUNC_DIR=%SCRIPT_DIR%
set OUTPUT_DIR=%PROJECT_ROOT%\app\src\main\jniLibs\arm64-v8a

echo.
echo ================================================================
echo   Untrunc Android Builder (Improved)
echo   Fixes libm.so.6 dependency issue
echo ================================================================
echo.
echo 🐳 Building untrunc for Android using Docker...
echo 📁 Untrunc source: %UNTRUNC_DIR%
echo 📁 Output directory: %OUTPUT_DIR%
echo.

REM Create output directory
if not exist "%OUTPUT_DIR%" (
    echo 📁 Creating output directory...
    mkdir "%OUTPUT_DIR%"
)

REM Choose build method
echo.
echo Select build method:
echo   [1] Quick Fix (patchelf + linker script) - 5 minutes
echo   [2] Rebuild FFmpeg (most reliable) - 30 minutes
echo   [3] Quick Fix only if FFmpeg already built
echo.
set /p BUILD_METHOD="Enter choice (1-3) [default: 1]: "

if "%BUILD_METHOD%"=="" set BUILD_METHOD=1

REM Build Docker image
echo.
echo 🔨 Building Docker image...
if "%BUILD_METHOD%"=="2" (
    echo    (This may take a while for first-time build)
)

docker build -f "%UNTRUNC_DIR%Dockerfile.android.improved" -t untrunc-android-builder-improved "%UNTRUNC_DIR%"
if errorlevel 1 (
    echo.
    echo ❌ Docker build failed!
    echo    Make sure Docker Desktop is running
    exit /b 1
)

REM Run appropriate build command
echo.
echo 🚀 Running build in container...

if "%BUILD_METHOD%"=="1" (
    echo    Method: Quick Fix with improved linker
    docker run --rm -v "%UNTRUNC_DIR%:/build" -v "%OUTPUT_DIR%:/out" untrunc-android-builder-improved bash -c "cd /build && chmod +x build_improved.sh fix_dependencies.sh && ./build_improved.sh"
) else if "%BUILD_METHOD%"=="2" (
    echo    Method: Rebuild FFmpeg + Build untrunc
    echo.
    echo ⏳ Step 1/2: Rebuilding FFmpeg for Android (this will take 15-30 minutes)...
    docker run --rm -v "%UNTRUNC_DIR%:/build" untrunc-android-builder-improved bash -c "cd /build && chmod +x rebuild_ffmpeg_android.sh && ./rebuild_ffmpeg_android.sh"
    if errorlevel 1 (
        echo.
        echo ❌ FFmpeg rebuild failed!
        exit /b 1
    )
    echo.
    echo ⏳ Step 2/2: Building untrunc...
    docker run --rm -v "%UNTRUNC_DIR%:/build" -v "%OUTPUT_DIR%:/out" untrunc-android-builder-improved bash -c "cd /build && chmod +x build_improved.sh fix_dependencies.sh && ./build_improved.sh"
) else (
    echo    Method: Quick Fix (assuming FFmpeg exists)
    docker run --rm -v "%UNTRUNC_DIR%:/build" -v "%OUTPUT_DIR%:/out" untrunc-android-builder-improved bash -c "cd /build && chmod +x build_improved.sh fix_dependencies.sh && ./build_improved.sh"
)

if errorlevel 1 (
    echo.
    echo ❌ Build failed!
    echo.
    echo 💡 Troubleshooting:
    echo    - Try Method 2 (Rebuild FFmpeg)
    echo    - Check Docker logs for details
    echo    - See SOLUTION_GUIDE.md for more help
    exit /b 1
)

REM Verify output
echo.
echo 📊 Verifying output...
if exist "%OUTPUT_DIR%\libuntrunc.so" (
    echo.
    echo ================================================================
    echo   ✅ SUCCESS!
    echo ================================================================
    echo.
    echo 📦 Library built and copied to:
    echo    %OUTPUT_DIR%\libuntrunc.so
    echo.
    echo 📊 File info:
    dir "%OUTPUT_DIR%\libuntrunc.so" | findstr libuntrunc.so
    echo.
    echo 🔍 Verifying dependencies (using Docker)...
    docker run --rm -v "%OUTPUT_DIR%:/check" untrunc-android-builder-improved bash -c "readelf -d /check/libuntrunc.so 2>/dev/null | grep NEEDED || echo 'No readelf available'"
    echo.
    echo 📝 Next steps:
    echo    1. Build your Android app in Android Studio
    echo    2. Test on device/emulator
    echo    3. Check logs: adb logcat ^| findstr untrunc
    echo.
    echo 📖 For troubleshooting, see SOLUTION_GUIDE.md
    echo.
) else (
    echo.
    echo ❌ Build failed - libuntrunc.so not found in output directory
    echo.
    echo 💡 Try running with Method 2 (Rebuild FFmpeg)
    exit /b 1
)

echo ================================================================
echo.

