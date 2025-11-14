#!/bin/bash
# Improved build script for Linux/Mac - uses enhanced build process
# Fixes libm.so.6 dependency issue

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$SCRIPT_DIR/../../../../../"
UNTRUNC_DIR="$SCRIPT_DIR"
OUTPUT_DIR="$PROJECT_ROOT/app/src/main/jniLibs/arm64-v8a"

echo ""
echo "================================================================"
echo "  Untrunc Android Builder (Improved)"
echo "  Fixes libm.so.6 dependency issue"
echo "================================================================"
echo ""
echo "🐳 Building untrunc for Android using Docker..."
echo "📁 Untrunc source: $UNTRUNC_DIR"
echo "📁 Output directory: $OUTPUT_DIR"
echo ""

# Create output directory
mkdir -p "$OUTPUT_DIR"

# Choose build method
echo ""
echo "Select build method:"
echo "  [1] Quick Fix (patchelf + linker script) - 5 minutes"
echo "  [2] Rebuild FFmpeg (most reliable) - 30 minutes"
echo "  [3] Quick Fix only if FFmpeg already built"
echo ""
read -p "Enter choice (1-3) [default: 1]: " BUILD_METHOD
BUILD_METHOD=${BUILD_METHOD:-1}

# Build Docker image
echo ""
echo "🔨 Building Docker image..."
if [ "$BUILD_METHOD" = "2" ]; then
    echo "   (This may take a while for first-time build)"
fi

docker build -f "$UNTRUNC_DIR/Dockerfile.android.improved" -t untrunc-android-builder-improved "$UNTRUNC_DIR"

# Run appropriate build command
echo ""
echo "🚀 Running build in container..."

case "$BUILD_METHOD" in
    1)
        echo "   Method: Quick Fix with improved linker"
        docker run --rm \
            -v "$UNTRUNC_DIR:/build" \
            -v "$OUTPUT_DIR:/out" \
            untrunc-android-builder-improved \
            bash -c "cd /build && chmod +x build_improved.sh fix_dependencies.sh && ./build_improved.sh"
        ;;
    2)
        echo "   Method: Rebuild FFmpeg + Build untrunc"
        echo ""
        echo "⏳ Step 1/2: Rebuilding FFmpeg for Android (this will take 15-30 minutes)..."
        docker run --rm \
            -v "$UNTRUNC_DIR:/build" \
            untrunc-android-builder-improved \
            bash -c "cd /build && chmod +x rebuild_ffmpeg_android.sh && ./rebuild_ffmpeg_android.sh"
        
        echo ""
        echo "⏳ Step 2/2: Building untrunc..."
        docker run --rm \
            -v "$UNTRUNC_DIR:/build" \
            -v "$OUTPUT_DIR:/out" \
            untrunc-android-builder-improved \
            bash -c "cd /build && chmod +x build_improved.sh fix_dependencies.sh && ./build_improved.sh"
        ;;
    *)
        echo "   Method: Quick Fix (assuming FFmpeg exists)"
        docker run --rm \
            -v "$UNTRUNC_DIR:/build" \
            -v "$OUTPUT_DIR:/out" \
            untrunc-android-builder-improved \
            bash -c "cd /build && chmod +x build_improved.sh fix_dependencies.sh && ./build_improved.sh"
        ;;
esac

# Verify output
echo ""
echo "📊 Verifying output..."
if [ -f "$OUTPUT_DIR/libuntrunc.so" ]; then
    echo ""
    echo "================================================================"
    echo "  ✅ SUCCESS!"
    echo "================================================================"
    echo ""
    echo "📦 Library built and copied to:"
    echo "   $OUTPUT_DIR/libuntrunc.so"
    echo ""
    echo "📊 File info:"
    ls -lh "$OUTPUT_DIR/libuntrunc.so"
    echo ""
    echo "🔍 Verifying dependencies:"
    docker run --rm \
        -v "$OUTPUT_DIR:/check" \
        untrunc-android-builder-improved \
        bash -c "readelf -d /check/libuntrunc.so 2>/dev/null | grep NEEDED || echo '(no dynamic dependencies)'"
    echo ""
    echo "📝 Next steps:"
    echo "   1. Build your Android app in Android Studio"
    echo "   2. Test on device/emulator"
    echo "   3. Check logs: adb logcat | grep untrunc"
    echo ""
    echo "📖 For troubleshooting, see SOLUTION_GUIDE.md"
    echo ""
    echo "================================================================"
    echo ""
else
    echo ""
    echo "❌ Build failed - libuntrunc.so not found in output directory"
    echo ""
    echo "💡 Try running with Method 2 (Rebuild FFmpeg)"
    exit 1
fi

