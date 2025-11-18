#!/bin/bash
set -e

echo "🔨 Building FFmpeg for Android ARM64..."

# Check Android NDK
if [ -z "$ANDROID_NDK_HOME" ]; then
    echo "❌ Error: ANDROID_NDK_HOME not set"
    echo "Please set: export ANDROID_NDK_HOME=/path/to/ndk"
    exit 1
fi

echo "✅ Android NDK: $ANDROID_NDK_HOME"

# Detect host OS
if [[ "$OSTYPE" == "msys" || "$OSTYPE" == "win32" || "$OSTYPE" == "cygwin" ]]; then
    NDK_HOST_TAG="windows-x86_64"
elif [[ "$OSTYPE" == "darwin"* ]]; then
    NDK_HOST_TAG="darwin-x86_64"
else
    NDK_HOST_TAG="linux-x86_64"
fi

echo "🖥️  Host: $NDK_HOST_TAG"

# Android settings
API_LEVEL=26
ARCH=aarch64
TARGET=aarch64-linux-android
TOOLCHAIN=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$NDK_HOST_TAG

# Set up toolchain
export CC=$TOOLCHAIN/bin/$TARGET$API_LEVEL-clang
export CXX=$TOOLCHAIN/bin/$TARGET$API_LEVEL-clang++
export AR=$TOOLCHAIN/bin/llvm-ar
export AS=$TOOLCHAIN/bin/$TARGET$API_LEVEL-clang
export LD=$TOOLCHAIN/bin/ld
export RANLIB=$TOOLCHAIN/bin/llvm-ranlib
export STRIP=$TOOLCHAIN/bin/llvm-strip
export NM=$TOOLCHAIN/bin/llvm-nm

# Download FFmpeg source (always fresh copy to avoid line ending issues)
echo "📦 Downloading FFmpeg 4.4 source..."
if [ -d "ffmpeg-source" ]; then
    echo "⚠️  Removing old FFmpeg source..."
    rm -rf ffmpeg-source
fi

git clone --depth 1 --branch release/4.4 https://github.com/FFmpeg/FFmpeg.git ffmpeg-source
if [ $? -ne 0 ]; then
    echo "❌ Failed to download FFmpeg source"
    exit 1
fi

# Create output directory
mkdir -p libav

cd ffmpeg-source

# Clean previous build
echo "🧹 Cleaning previous build..."
make clean 2>/dev/null || true

# Configure FFmpeg for Android
echo "⚙️  Configuring FFmpeg..."
./configure \
    --prefix=$(pwd) \
    --enable-cross-compile \
    --target-os=android \
    --arch=$ARCH \
    --cpu=armv8-a \
    --cc=$CC \
    --cxx=$CXX \
    --ar=$AR \
    --ranlib=$RANLIB \
    --strip=$STRIP \
    --nm=$NM \
    --sysroot=$TOOLCHAIN/sysroot \
    --extra-cflags="-O3 -fPIC -DANDROID -D__ANDROID_API__=$API_LEVEL" \
    --extra-ldflags="-L$TOOLCHAIN/sysroot/usr/lib/$TARGET/$API_LEVEL" \
    --enable-static \
    --disable-shared \
    --disable-programs \
    --disable-doc \
    --disable-htmlpages \
    --disable-manpages \
    --disable-podpages \
    --disable-txtpages \
    --enable-protocol=file \
    --enable-demuxer=mov \
    --enable-parser=h264,aac \
    --enable-decoder=h264,aac,pcm_s16le \
    --disable-everything \
    --enable-avformat \
    --enable-avcodec \
    --enable-avutil \
    --enable-swresample

# Build
echo "🔨 Building FFmpeg (this will take ~20 minutes)..."
make -j4

echo ""
echo "✅ FFmpeg build complete!"
echo ""
echo "📦 Copying static libraries to ../libav/..."

# Copy to libav directory structure
cp -r libavformat ../libav/
cp -r libavcodec ../libav/
cp -r libavutil ../libav/
cp -r libswresample ../libav/ 2>/dev/null || echo "⚠️  swresample not found"
cp -r libavresample ../libav/ 2>/dev/null || echo "⚠️  avresample not found (optional)"

# Copy headers
mkdir -p ../libav/include
cp -r libavformat ../libav/include/ 2>/dev/null || true
cp -r libavcodec ../libav/include/ 2>/dev/null || true
cp -r libavutil ../libav/include/ 2>/dev/null || true

cd ..
echo ""
echo "📦 Static libraries created:"
ls -lh libav/libavformat/libavformat.a libav/libavcodec/libavcodec.a libav/libavutil/libavutil.a 2>/dev/null || echo "⚠️  Some libraries not found"

echo ""
echo "✅ Ready to build libuntrunc.so with Android Studio CMake"

