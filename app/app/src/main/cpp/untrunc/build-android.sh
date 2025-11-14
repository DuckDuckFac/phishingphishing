#!/bin/bash
# Build script to run Docker container and extract the .so file

set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/../../../../.." && pwd)"
UNTRUNC_DIR="$SCRIPT_DIR"
OUTPUT_DIR="$PROJECT_ROOT/app/src/main/jniLibs/arm64-v8a"

echo "🐳 Building untrunc for Android using Docker..."
echo "📁 Untrunc source: $UNTRUNC_DIR"
echo "📁 Output directory: $OUTPUT_DIR"

# Create output directory
mkdir -p "$OUTPUT_DIR"

# Build Docker image
echo "🔨 Building Docker image..."
docker build -f "$UNTRUNC_DIR/Dockerfile.android" -t untrunc-android-builder "$UNTRUNC_DIR"

# Run container and build
echo "🚀 Running build in container..."
docker run --rm \
    -v "$UNTRUNC_DIR:/build" \
    -v "$OUTPUT_DIR:/output" \
    untrunc-android-builder \
    bash -c "cd /build && chmod +x build.sh && ./build.sh && cp libuntrunc.so /output/"

# Verify output
if [ -f "$OUTPUT_DIR/libuntrunc.so" ]; then
    echo ""
    echo "✅ Success! Library built and copied to:"
    echo "   $OUTPUT_DIR/libuntrunc.so"
    echo ""
    echo "📊 File info:"
    file "$OUTPUT_DIR/libuntrunc.so"
    ls -lh "$OUTPUT_DIR/libuntrunc.so"
else
    echo "❌ Build failed - libuntrunc.so not found in output directory"
    exit 1
fi

