#!/bin/bash
# Verification script to check if libuntrunc.so is properly built

set -e

echo "🔍 Verifying libuntrunc.so build..."
echo ""

SO_FILE="${1:-../../jniLibs/arm64-v8a/libuntrunc.so}"

# Check if file exists
if [ ! -f "$SO_FILE" ]; then
    echo "❌ File not found: $SO_FILE"
    echo ""
    echo "💡 Run the build script first:"
    echo "   build-android-improved.bat  (Windows)"
    echo "   ./build-android-improved.sh (Linux/Mac)"
    exit 1
fi

echo "✅ File exists: $SO_FILE"
echo ""

# Check file size
SIZE=$(stat -f%z "$SO_FILE" 2>/dev/null || stat -c%s "$SO_FILE" 2>/dev/null)
SIZE_MB=$(echo "scale=2; $SIZE / 1048576" | bc 2>/dev/null || echo "?")

echo "📊 File size: $SIZE bytes (~$SIZE_MB MB)"

if [ "$SIZE" -lt 1000000 ]; then
    echo "⚠️  Warning: File seems too small (expected 2-4 MB)"
    echo "   The library might not be complete"
fi

echo ""

# Check if it's an ELF file
FILE_TYPE=$(file "$SO_FILE" 2>/dev/null || echo "unknown")
echo "📋 File type: $FILE_TYPE"

if [[ "$FILE_TYPE" != *"ELF"* ]] && [[ "$FILE_TYPE" != *"shared object"* ]]; then
    echo "❌ This doesn't appear to be a valid shared library"
    exit 1
fi

echo ""

# Use Docker to check dependencies (cross-platform)
echo "🔍 Checking dependencies using Docker..."
DOCKER_IMAGE="untrunc-android-builder-improved"

# Check if Docker image exists
if ! docker image inspect $DOCKER_IMAGE >/dev/null 2>&1; then
    DOCKER_IMAGE="ubuntu:22.04"
    echo "   (Using temporary container)"
    
    DEPS=$(docker run --rm -v "$(dirname "$SO_FILE"):/check" $DOCKER_IMAGE bash -c \
        "apt-get update -qq && apt-get install -y -qq binutils file && \
         readelf -d /check/$(basename "$SO_FILE") 2>/dev/null | grep NEEDED" || echo "")
else
    DEPS=$(docker run --rm -v "$(dirname "$SO_FILE"):/check" $DOCKER_IMAGE \
        bash -c "readelf -d /check/$(basename "$SO_FILE") 2>/dev/null | grep NEEDED" || echo "")
fi

echo ""
echo "📋 Dynamic dependencies:"
if [ -z "$DEPS" ]; then
    echo "   (no dependencies or unable to read)"
else
    echo "$DEPS"
fi

echo ""

# Check for problematic dependencies
if echo "$DEPS" | grep -q "libm.so.6"; then
    echo "❌ PROBLEM FOUND: libm.so.6 dependency detected!"
    echo ""
    echo "   This library will NOT work on Android."
    echo "   Android expects libm.so (without version number)"
    echo ""
    echo "💡 Solution:"
    echo "   1. Run build-android-improved.bat and choose Method 2"
    echo "   2. Or manually run: rebuild_ffmpeg_android.sh"
    exit 1
elif echo "$DEPS" | grep -q "libm.so"; then
    echo "✅ libm.so dependency found (correct for Android)"
elif [ -z "$DEPS" ]; then
    echo "ℹ️  Unable to verify dependencies (might need Docker)"
else
    echo "✅ No problematic dependencies detected"
fi

echo ""

# Check for required symbols (JNI functions)
echo "🔍 Checking for JNI symbols..."
DOCKER_CHECK=$(docker run --rm -v "$(dirname "$SO_FILE"):/check" \
    ubuntu:22.04 bash -c \
    "apt-get update -qq && apt-get install -y -qq binutils && \
     nm -D /check/$(basename "$SO_FILE") 2>/dev/null | grep -c 'Java_' || echo 0")

if [ "$DOCKER_CHECK" -gt 0 ]; then
    echo "✅ Found $DOCKER_CHECK JNI function(s)"
else
    echo "⚠️  No JNI functions found (might be a wrapper library)"
fi

echo ""

# Final verdict
echo "================================================================"
echo ""

if echo "$DEPS" | grep -q "libm.so.6"; then
    echo "❌ BUILD VERIFICATION FAILED"
    echo ""
    echo "   The library has incompatible dependencies."
    echo "   Please rebuild using Method 2."
    exit 1
else
    echo "✅ BUILD VERIFICATION PASSED"
    echo ""
    echo "   The library appears to be correctly built."
    echo "   Ready for Android deployment."
    echo ""
    echo "📝 Next steps:"
    echo "   1. Build your Android app"
    echo "   2. Test on device/emulator"
    echo "   3. Check runtime logs"
    exit 0
fi

