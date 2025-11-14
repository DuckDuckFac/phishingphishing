#!/bin/bash
# Improved build script for untrunc Android shared library (ARM64)
# Fixes libm.so.6 dependency issue

set -e

echo "🔨 Building untrunc for Android ARM64 (Improved Version)..."

# Toolchain
CXX=${CXX:-aarch64-linux-gnu-g++}
STRIP=${STRIP:-aarch64-linux-gnu-strip}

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

# Compiler flags
CXXFLAGS="-std=gnu++17 -fPIC -O3 -DNDEBUG -D_FILE_OFFSET_BITS=64 \
 -DVERBOSE -DVERBOSE1 \
 -D_GNU_SOURCE -pthread -include clockid_fix.h \
 -static-libstdc++"

INCLUDES="-I. -I./libav -I./libav/libavcodec -I./libav/libavformat -I./libav/libavutil -I./libav/libavresample"

# Improved linker flags with version script
# Key improvements:
# 1. Use version script to hide symbols and prevent external libm dependency
# 2. Static link libm using --whole-archive to ensure all symbols are included
# 3. Link libm.a BEFORE FFmpeg libraries so FFmpeg uses our static libm
# 4. Use -Wl,-Bsymbolic to prefer local symbols over external ones
LIBS="-Wl,--version-script=untrunc.version \
-Wl,-Bsymbolic \
-Wl,-Bstatic \
-L/usr/aarch64-linux-gnu/lib \
-Wl,--whole-archive /usr/aarch64-linux-gnu/lib/libm.a -Wl,--no-whole-archive \
-lz \
-Wl,-Bdynamic \
-L./libav/libavformat -lavformat \
-L./libav/libavcodec -lavcodec \
-L./libav/libavresample -lavresample \
-L./libav/libavutil -lavutil \
-lpthread"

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

# Link shared library
echo "🔗 Linking shared library with improved flags..."

$CXX $CXXFLAGS -shared -fPIC \
    -o libuntrunc.so \
    *.o \
    $LIBS \
    -static-libstdc++ \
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
        -Wl,-Bsymbolic \
        -Wl,-Bstatic \
        -L/usr/aarch64-linux-gnu/lib \
        -Wl,--whole-archive /usr/aarch64-linux-gnu/lib/libm.a -Wl,--no-whole-archive \
        -lz \
        -Wl,-Bdynamic \
        -L./libav/libavformat -lavformat \
        -L./libav/libavcodec -lavcodec \
        -L./libav/libavresample -lavresample \
        -L./libav/libavutil -lavutil \
        -lpthread \
        -static-libstdc++ \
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

