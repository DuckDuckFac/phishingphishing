#!/bin/bash
# Script to rebuild FFmpeg/Libav for Android ARM64 with proper toolchain
# This is the most robust solution to avoid libm.so.6 dependency

set -e

echo "🔨 Rebuilding FFmpeg/Libav for Android ARM64..."
echo ""
echo "⚠️  This will take 15-30 minutes depending on your system"
echo ""

# Configuration
LIBAV_VERSION="12.3"
LIBAV_URL="https://libav.org/releases/libav-${LIBAV_VERSION}.tar.xz"
NDK_TOOLCHAIN="/usr/aarch64-linux-gnu"
BUILD_DIR="/tmp/libav-android-build"
INSTALL_DIR="/build/libav"

# Clean previous build
echo "🧹 Cleaning previous build..."
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR"
cd "$BUILD_DIR"

# Download Libav
if [ ! -f "libav-${LIBAV_VERSION}.tar.xz" ]; then
    echo "📥 Downloading Libav ${LIBAV_VERSION}..."
    wget -q "$LIBAV_URL"
fi

# Extract
echo "📦 Extracting..."
tar -xJf "libav-${LIBAV_VERSION}.tar.xz"
cd "libav-${LIBAV_VERSION}"

# Configure for Android ARM64
echo "⚙️  Configuring for Android ARM64..."

# Key flags:
# --enable-cross-compile: we're cross-compiling
# --cross-prefix=aarch64-linux-gnu-: use our cross-compiler
# --arch=aarch64: target architecture
# --target-os=linux: target OS (Android uses Linux kernel)
# --enable-static: build static libraries
# --disable-shared: don't build shared libraries
# --disable-programs: we don't need ffmpeg/ffprobe binaries
# --disable-doc: no documentation
# --enable-pic: position independent code (required for shared library)
# --extra-cflags: Android compatibility flags
# --extra-ldflags: force static libm linking

./configure \
    --prefix="$INSTALL_DIR" \
    --enable-cross-compile \
    --cross-prefix=aarch64-linux-gnu- \
    --arch=aarch64 \
    --target-os=linux \
    --enable-static \
    --disable-shared \
    --disable-programs \
    --disable-doc \
    --disable-htmlpages \
    --disable-manpages \
    --disable-podpages \
    --disable-txtpages \
    --enable-pic \
    --disable-debug \
    --disable-runtime-cpudetect \
    --disable-neon-clobber-test \
    --extra-cflags="-fPIC -DANDROID -D__ANDROID__ -D__ANDROID_API__=21 -static-libgcc" \
    --extra-ldflags="-static-libgcc -Wl,-Bstatic -lm -Wl,-Bdynamic" \
    --extra-libs="-lm -lpthread" \
    --enable-decoder=h264,aac,mp3 \
    --enable-demuxer=mov,mp4,m4a \
    --enable-parser=h264,aac,mpegaudio \
    --enable-protocol=file \
    --disable-everything \
    --enable-avformat \
    --enable-avcodec \
    --enable-avutil \
    --enable-avresample

echo "🏗️  Building (this will take a while)..."
make -j$(nproc)

echo "📦 Installing..."
make install

echo ""
echo "✅ FFmpeg/Libav built successfully!"
echo ""
echo "📊 Built libraries:"
ls -lh "$INSTALL_DIR"/lib/*.a

echo ""
echo "🔍 Checking for dynamic dependencies in static libraries..."
for lib in "$INSTALL_DIR"/lib/*.a; do
    echo ""
    echo "Checking: $(basename $lib)"
    # Extract objects and check dependencies
    TEMP_DIR=$(mktemp -d)
    cd "$TEMP_DIR"
    ar x "$lib"
    for obj in *.o; do
        if readelf -d "$obj" 2>/dev/null | grep -q NEEDED; then
            echo "  ⚠️  $obj has dynamic dependencies:"
            readelf -d "$obj" | grep NEEDED
        fi
    done
    cd - > /dev/null
    rm -rf "$TEMP_DIR"
done

echo ""
echo "✅ Done! You can now rebuild libuntrunc.so"
echo "   The new FFmpeg libraries are in: $INSTALL_DIR"

