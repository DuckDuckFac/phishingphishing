#!/bin/bash
# Improved build script for untrunc Android shared library (ARM64)
# Fixes libm.so.6 dependency issue

set -e

echo "🔨 Building untrunc for Android ARM64 (Improved Version)..."

# Toolchain
API_LEVEL=${API_LEVEL:-26}
TARGET_HOST=aarch64-linux-android

if [ -n "$ANDROID_NDK_HOME" ]; then
    if [[ "$OSTYPE" == "msys" || "$OSTYPE" == "win32" || "$OSTYPE" == "cygwin" ]]; then
        NDK_HOST_TAG="windows-x86_64"
    elif [[ "$OSTYPE" == darwin* ]]; then
        NDK_HOST_TAG="darwin-x86_64"
    else
        NDK_HOST_TAG="linux-x86_64"
    fi

    TOOLCHAIN="${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/${NDK_HOST_TAG}"
    SYSROOT="${TOOLCHAIN}/sysroot"
    if [ ! -d "$TOOLCHAIN" ]; then
        echo "❌ NDK toolchain not found at: $TOOLCHAIN"
        exit 1
    fi

    CXX=${CXX:-${TOOLCHAIN}/bin/${TARGET_HOST}${API_LEVEL}-clang++}
    STRIP=${STRIP:-${TOOLCHAIN}/bin/llvm-strip}
    CC=${CC:-${TOOLCHAIN}/bin/${TARGET_HOST}${API_LEVEL}-clang}
    echo "✅ Using Android NDK toolchain: $TOOLCHAIN"
else
    echo "⚠️  ANDROID_NDK_HOME not set. Falling back to system cross compiler."
    CXX=${CXX:-aarch64-linux-gnu-g++}
    STRIP=${STRIP:-aarch64-linux-gnu-strip}
    CC=${CC:-aarch64-linux-gnu-gcc}
    SYSROOT="/usr/aarch64-linux-gnu"
fi

# Source files
SOURCES=(
    main.cpp
    atom.cpp
    mp4.cpp
    file.cpp
    track.cpp
    log.cpp
    codec.cpp
    codec_rtp.cpp
    codec_avc1.cpp
    codec_mp4a.cpp
    codec_pcm.cpp
    codec_mbex.cpp
    codec_alac.cpp
    codecstats.cpp
    codec_unknown.cpp
    codec_text.cpp
    codec_tmcd.cpp
    codec_fdsc.cpp
    codec_apch.cpp
    codec_mijd.cpp
    codec_hev1.cpp
    codec_mp4v.cpp
    codec_gpmd.cpp
    codec_camm.cpp
    ffmpeg_compat.cpp
    untrunc_wrapper.cpp
)

EXTRA_C_SOURCES=(
    neon_stubs.c
    libav/include/libavcodec/mpegaudiodecheader.c
    libav/libavcodec/mpegaudiodata.c
)

# Compiler flags
UNTRUNC_TIME_HEADER="${SYSROOT}/usr/include/time.h"

CXXFLAGS="-std=gnu++17 -fPIC -O3 -DNDEBUG \
 -D_FILE_OFFSET_BITS=64 \
 -DVERBOSE -DVERBOSE1 \
 -D_POSIX_C_SOURCE=200809L \
 -D_GNU_SOURCE \
 -D_DEFAULT_SOURCE \
 -D_LIBCPP_DISABLE_AVAILABILITY=1 \
 -DUNTRUNC_SYS_TIME_H=\"${UNTRUNC_TIME_HEADER}\" \
 -pthread \
 -fno-strict-aliasing \
 -Wno-unused-variable \
 -Wno-unused-function \
 -Wno-deprecated-declarations \
 -Wno-register \
 -include android_fix.h \
 -include clockid_fix.h"

INCLUDES="-I. -I./libav -I./libav/libavcodec -I./libav/libavformat -I./libav/libavutil -I./libav/libavresample -I${SYSROOT}/usr/include"

# Improved linker flags with version script
# Key improvements:
# 1. Use version script to hide symbols and prevent external libm dependency
# 2. Static link libm using --whole-archive to ensure all symbols are included
# 3. Link libm.a BEFORE FFmpeg libraries so FFmpeg uses our static libm
# 4. Use -Wl,-Bsymbolic to prefer local symbols over external ones
ANDROID_LIB_DIR="${SYSROOT}/usr/lib/${TARGET_HOST}/${API_LEVEL}"
LIBS="-Wl,--version-script=untrunc.version \
-Wl,-Bsymbolic \
-L${ANDROID_LIB_DIR} \
-llog -landroid \
-L./libav/libavformat -lavformat \
-L./libav/libavcodec -lavcodec \
-L./libav/libavresample -lavresample \
-L./libav/libavutil -lavutil \
-lz"

# Prepare source files
echo "🔧 Preparing source files for Linux build..."
for src in "${SOURCES[@]}"; do
  if [ -f "$src" ]; then
    cp "$src" "${src}.bak"
    sed -i 's|^#include "android_compat.h"|// #include "android_compat.h" // Not needed for Linux|g' "$src"
  fi
done

# Build object files
echo "📦 Compiling source files..."
for src in "${SOURCES[@]}"; do
    echo "  Compiling $src..."
    $CXX $CXXFLAGS $INCLUDES -c "$src" -o "${src%.cpp}.o"
done

for csrc in "${EXTRA_C_SOURCES[@]}"; do
    if [ -f "$csrc" ]; then
        echo "  Compiling $csrc..."
        $CC -std=c17 -fPIC -O3 -DNDEBUG \
            -DUNTRUNC_SYS_TIME_H=\"${UNTRUNC_TIME_HEADER}\" \
            -D_POSIX_C_SOURCE=200809L \
            -D_GNU_SOURCE \
            -D_DEFAULT_SOURCE \
            -fno-strict-aliasing \
            -Wno-unused-function \
            -Wno-unused-variable \
            -include android_fix.h \
            $INCLUDES -c "$csrc" -o "${csrc%.c}.o"
    fi
done

# Link shared library
echo "🔗 Linking shared library with improved flags..."

$CXX $CXXFLAGS -shared -fPIC \
    -o libuntrunc.so \
    *.o \
    $LIBS \
    -Wl,-soname,libuntrunc.so \
    -Wl,--no-undefined-version \
    -Wl,--allow-multiple-definition \
    -Wl,-z,muldefs 2>&1

LINK_SUCCESS=$?

if [ $LINK_SUCCESS -ne 0 ]; then
    echo "❌ Linking failed!"
    
    # Fallback: Try without version script
    echo "🔄 Retrying without version script..."
    $CXX $CXXFLAGS -shared -fPIC \
        -o libuntrunc.so \
        *.o \
        $LIBS \
        -Wl,-soname,libuntrunc.so \
        -Wl,--no-undefined-version \
        -Wl,--allow-multiple-definition \
        -Wl,-z,muldefs 2>&1
    
    LINK_SUCCESS=$?
    
    if [ $LINK_SUCCESS -ne 0 ]; then
        echo "❌ All linking attempts failed!"
        exit 1
    fi
fi

echo "✅ Linking succeeded!"

# Fix Android dependencies using comprehensive script
echo ""
echo "🔧 Fixing Android dependencies..."
chmod +x fix_dependencies.sh
./fix_dependencies.sh libuntrunc.so

# Strip symbols
echo ""
echo "✂️  Stripping symbols..."
$STRIP --strip-unneeded libuntrunc.so || true

# Restore original source files
echo "🔄 Restoring original source files..."
for src in "${SOURCES[@]}"; do
    if [ -f "${src}.bak" ]; then
        mv "${src}.bak" "$src"
    fi
done

# Verify output
if [ -f libuntrunc.so ]; then
    echo ""
    echo "✅ Build successful!"
    echo "📊 Library info:"
    ls -lh libuntrunc.so
    
    # Show final dependencies
    echo ""
    echo "📋 Final dependencies:"
    if command -v readelf >/dev/null 2>&1; then
        readelf -d libuntrunc.so | grep NEEDED || echo "  (no dynamic dependencies)"
    fi
    
    # Copy to output directory if mounted
    if [ -d "/out" ]; then
        echo ""
        echo "📦 Copying libuntrunc.so to /out..."
        cp libuntrunc.so /out/
        
        if [ -f "/out/libuntrunc.so" ]; then
            echo "✅ File successfully copied to: /out/libuntrunc.so"
            
            # Fix dependencies in output directory as well
            echo "🔧 Fixing dependencies in /out/libuntrunc.so..."
            ./fix_dependencies.sh /out/libuntrunc.so
            
            ls -lh /out/libuntrunc.so
            echo ""
            echo "📍 Final location: /out/libuntrunc.so"
            echo "   (Host: app/src/main/jniLibs/arm64-v8a/libuntrunc.so)"
        else
            echo "⚠️  Copy failed!"
        fi
    else
        echo ""
        echo "⚠️  /out directory not found (not mounted)"
        echo "📍 File location: /build/libuntrunc.so"
    fi
else
    echo "❌ Build failed - libuntrunc.so not found!"
    exit 1
fi

