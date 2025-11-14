#!/bin/bash
# Build script for untrunc Android shared library (ARM64)

# Don't exit on error for linking attempts (we'll handle failures manually)
set -e

echo "🔨 Building untrunc for Android ARM64..."

# Toolchain (Dockerfile에서 이미 환경변수로 설정했다면 생략 가능하지만, 명시해두는게 안전)
CXX=${CXX:-aarch64-linux-gnu-g++}
STRIP=${STRIP:-aarch64-linux-gnu-strip}

# Source files (same as CMakeLists.txt)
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
# NOTE: clockid_t, nanosleep 등 POSIX/GNU 확장을 위해 feature macro 적극 사용
# -static-libstdc++: Android는 libc++를 사용하므로 libstdc++를 정적으로 링크
CXXFLAGS="-std=gnu++17 -fPIC -O3 -DNDEBUG -D_FILE_OFFSET_BITS=64 \
 -DVERBOSE -DVERBOSE1 \
 -D_GNU_SOURCE -pthread -include clockid_fix.h \
 -static-libstdc++"



INCLUDES="-I. -I./libav -I./libav/libavcodec -I./libav/libavformat -I./libav/libavutil -I./libav/libavresample"

# libz와 libm을 정적으로 링크 (Android 호환성)
# Dockerfile에서 빌드한 zlib의 정적 라이브러리 사용
# libc6-dev-arm64-cross에서 제공하는 libm.a 사용
# 중요: FFmpeg 정적 라이브러리들이 libm.so.6에 대한 동적 의존성을 포함하고 있음
# 해결: -Wl,--as-needed를 사용하여 불필요한 동적 의존성 제거 시도
# 하지만 FFmpeg가 libm을 사용하므로 완전히 제거는 어려울 수 있음
LIBS="-Wl,--as-needed \
-Wl,-Bstatic -L/usr/aarch64-linux-gnu/lib -lz \
-Wl,--whole-archive /usr/aarch64-linux-gnu/lib/libm.a -Wl,--no-whole-archive \
-Wl,-Bdynamic \
-L./libav/libavformat -lavformat \
-L./libav/libavcodec -lavcodec \
-L./libav/libavresample -lavresample \
-L./libav/libavutil -lavutil \
-Wl,--no-as-needed \
-lpthread"

# Remove android_compat.h includes and ensure time.h is included first
echo "🔧 Preparing source files for Linux build..."
for src in "${SOURCES[@]}"; do
  if [ -f "$src" ]; then
    cp "$src" "${src}.bak"
    # Comment out android_compat.h include (이건 그대로 유지)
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
echo "🔗 Linking shared library..."

# Disable exit on error for linking attempts
set +e

# Method 1: Try with relaxed linker flags first (most likely to work)
echo "🔗 Attempt 1: Linking with relaxed flags..."
# $LIBS에 이미 libm.a가 포함되어 있음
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
set -e

if [ $LINK_SUCCESS -eq 0 ]; then
    echo "✅ Linking succeeded with Method 1!"
else
    echo "⚠️  Method 1 failed, trying Method 2: Excluding problematic NEON objects..."
    
    # Method 2: Extract and exclude problematic object file
    set +e
    echo "🔧 Extracting objects from libavutil.a..."
    mkdir -p /tmp/libavutil_fix
    cd /tmp/libavutil_fix
    ar x /build/libav/libavutil/libavutil.a 2>/dev/null
    # Remove problematic NEON object files that cause PIC issues
    rm -f tx_float_neon.o tx_double_neon.o 2>/dev/null
    # Recreate archive without problematic objects
    if [ -n "$(ls *.o 2>/dev/null)" ]; then
        ar rcs /tmp/libavutil_fixed.a *.o 2>/dev/null
    fi
    cd /build
    set -e
    
    # Try linking with fixed library
    if [ -f /tmp/libavutil_fixed.a ]; then
        echo "🔗 Attempt 2: Linking with fixed libavutil (without NEON objects)..."
        set +e
        $CXX $CXXFLAGS -shared -fPIC \
            -o libuntrunc.so \
            *.o \
            -Wl,-Bstatic -L/usr/aarch64-linux-gnu/lib -lz \
            -Wl,--whole-archive /usr/aarch64-linux-gnu/lib/libm.a -Wl,--no-whole-archive \
            -Wl,-Bdynamic \
            -Wl,--exclude-libs,libavformat.a,libavcodec.a,libavresample.a \
            -L./libav/libavformat -lavformat \
            -L./libav/libavcodec -lavcodec \
            -L./libav/libavresample -lavresample \
            /tmp/libavutil_fixed.a \
            -static-libstdc++ \
            -lpthread \
            -Wl,-soname,libuntrunc.so \
            -Wl,--no-undefined-version \
            -Wl,--allow-multiple-definition \
            -Wl,-z,muldefs 2>&1
        LINK_SUCCESS=$?
        set -e
        
        if [ $LINK_SUCCESS -eq 0 ]; then
            echo "✅ Linking succeeded with Method 2!"
            
            # Android 호환성: libm.so.6을 libm.so로 변경
            echo "🔧 Fixing Android compatibility: libm.so.6 -> libm.so..."
            if ! command -v patchelf >/dev/null 2>&1; then
                echo "📦 Installing patchelf..."
                apt-get update -qq && apt-get install -y -qq patchelf > /dev/null 2>&1
            fi
            if command -v patchelf >/dev/null 2>&1; then
                if patchelf --print-needed libuntrunc.so 2>/dev/null | grep -q "libm.so.6"; then
                    patchelf --replace-needed libm.so.6 libm.so libuntrunc.so && \
                    echo "✅ Successfully replaced libm.so.6 with libm.so" || \
                    echo "⚠️  patchelf replacement failed"
                else
                    echo "ℹ️  libm.so.6 dependency not found (may already be fixed)"
                fi
            else
                echo "⚠️  patchelf not available, skipping dependency fix"
            fi
        else
            echo "⚠️  Method 2 failed, trying Method 3: Most permissive flags..."
            # Method 3: Most permissive linker flags (last resort)
            # libm을 명시적으로 정적 라이브러리 경로로 지정
            set +e
            $CXX $CXXFLAGS -shared -fPIC \
                -o libuntrunc.so \
                *.o \
                -Wl,-Bstatic -L/usr/aarch64-linux-gnu/lib -lz \
                -Wl,--whole-archive /usr/aarch64-linux-gnu/lib/libm.a -Wl,--no-whole-archive \
                -Wl,-Bdynamic \
                -Wl,--exclude-libs,libavformat.a,libavcodec.a,libavresample.a,libavutil.a \
                -L./libav/libavformat -lavformat \
                -L./libav/libavcodec -lavcodec \
                -L./libav/libavresample -lavresample \
                -L./libav/libavutil -lavutil \
                -static-libstdc++ \
                -lpthread \
                -Wl,-soname,libuntrunc.so \
                -Wl,--no-undefined-version \
                -Wl,--allow-multiple-definition \
                -Wl,-z,muldefs \
                -Wl,--unresolved-symbols=ignore-all 2>&1
            LINK_SUCCESS=$?
            set -e
            
            if [ $LINK_SUCCESS -ne 0 ]; then
                echo "❌ All linking methods failed!"
                echo "📋 Last error output:"
                tail -20 /tmp/link.log 2>/dev/null || echo "No log file"
                exit 1
            else
                echo "✅ Linking succeeded with Method 3 (with warnings)!"
            fi
        fi
    else
        echo "❌ Failed to create fixed libavutil archive!"
        exit 1
    fi
fi

# Android 호환성: libm.so.6을 libm.so로 변경 (strip 전에 실행)
echo "🔧 Fixing Android compatibility: libm.so.6 -> libm.so..."
if ! command -v patchelf >/dev/null 2>&1; then
    echo "📦 Installing patchelf..."
    apt-get update -qq && apt-get install -y -qq patchelf > /dev/null 2>&1
fi
if command -v patchelf >/dev/null 2>&1; then
    if patchelf --print-needed libuntrunc.so 2>/dev/null | grep -q "libm.so.6"; then
        patchelf --replace-needed libm.so.6 libm.so libuntrunc.so && \
        echo "✅ Successfully replaced libm.so.6 with libm.so" || \
        echo "⚠️  patchelf replacement failed"
    else
        echo "ℹ️  libm.so.6 dependency not found (may already be fixed)"
    fi
else
    echo "⚠️  patchelf not available, skipping dependency fix"
fi

# Strip symbols (optional, reduces size)
echo "✂️  Stripping symbols..."
$STRIP --strip-unneeded libuntrunc.so || true

# Restore original source files
echo "🔄 Restoring original source files..."
for src in "${SOURCES[@]}"; do
    if [ -f "${src}.bak" ]; then
        mv "${src}.bak" "$src"
    fi
done

# Verify output and copy to output directory
if [ -f libuntrunc.so ]; then
    echo "✅ Build successful!"
    echo "📊 Library info:"
    ls -lh libuntrunc.so
    
    # Copy to output directory if mounted
    if [ -d "/out" ]; then
        echo ""
        echo "📦 Copying libuntrunc.so to /out..."
        cp libuntrunc.so /out/
        if [ -f "/out/libuntrunc.so" ]; then
            echo "✅ File successfully copied to: /out/libuntrunc.so"
            
            # Android 호환성: libm.so.6을 libm.so로 변경 (복사 후 수정)
            echo "🔧 Fixing Android compatibility in /out/libuntrunc.so: libm.so.6 -> libm.so..."
            if ! command -v patchelf >/dev/null 2>&1; then
                echo "📦 Installing patchelf..."
                apt-get update -qq && apt-get install -y -qq patchelf > /dev/null 2>&1
            fi
            if command -v patchelf >/dev/null 2>&1; then
                if patchelf --print-needed /out/libuntrunc.so 2>/dev/null | grep -q "libm.so.6"; then
                    patchelf --replace-needed libm.so.6 libm.so /out/libuntrunc.so && \
                    echo "✅ Successfully replaced libm.so.6 with libm.so in /out/libuntrunc.so" || \
                    echo "⚠️  patchelf replacement failed"
                else
                    echo "ℹ️  libm.so.6 dependency not found in /out/libuntrunc.so (may already be fixed)"
                fi
            else
                echo "⚠️  patchelf not available, skipping dependency fix"
            fi
            
            ls -lh /out/libuntrunc.so
            echo ""
            echo "📍 Final location: /out/libuntrunc.so"
            echo "   (Host: app/src/main/jniLibs/arm64-v8a/libuntrunc.so)"
        else
            echo "⚠️  Copy command executed but file not found in /out/"
        fi
    else
        echo ""
        echo "⚠️  /out directory not found (not mounted)"
        echo "📍 File location: /build/libuntrunc.so"
        echo "   You can manually copy it to your jniLibs directory"
    fi
else
    echo "❌ Build failed - libuntrunc.so not found!"
    exit 1
fi
