@echo off
echo.
echo ================================================================
echo   FFmpeg Android Builder (Docker)
echo ================================================================
echo.

set UNTRUNC_DIR=%~dp0
cd /d "%UNTRUNC_DIR%"

echo Running Docker container...
echo This will take approximately 20 minutes.
echo.

docker run --rm -v "%CD%:/build" ffmpeg-android-builder bash -c "export ANDROID_NDK_HOME=/opt/android-ndk && cd /build && apt-get update && apt-get install -y dos2unix && dos2unix build-ffmpeg-android.sh && chmod +x build-ffmpeg-android.sh && ./build-ffmpeg-android.sh"

if %ERRORLEVEL% EQU 0 (
    echo.
    echo ================================================================
    echo   FFmpeg build complete!
    echo ================================================================
    echo.
    pause
) else (
    echo.
    echo ================================================================
    echo   Build failed!
    echo ================================================================
    echo.
    pause
)

