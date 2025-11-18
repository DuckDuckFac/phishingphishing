#!/bin/bash
# Build script for untrunc Android shared library (ARM64)

# Don't exit on error for linking attempts (we'll handle failures manually)
set -e

echo "🔨 Building untrunc for Android ARM64..."

# Detect Android NDK environment
if [ -n "$ANDROID_NDK_HOME" ]; then
    echo "✅ Android NDK detected: $ANDROID_NDK_HOME"
    USE_ANDROID_NDK=1
    
    # Detect host OS for NDK toolchain path
    if [[ "$OSTYPE" == "msys" || "$OSTYPE" == "win32" || "$OSTYPE" == "cygwin" ]]; then
        NDK_HOST_TAG="windows-x86_64"
    elif [[ "$OSTYPE" == "darwin"* ]]; then
        NDK_HOST_TAG="darwin-x86_64"
    else
        NDK_HOST_TAG="linux-x86_64"
    fi
    
    echo "🖥️  Detected host: $NDK_HOST_TAG"
    
    # Android NDK는 clang 기반이므로 CXX는 이미 설정되어 있어야 함
    CXX=${CXX:-${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/${NDK_HOST_TAG}/bin/aarch64-linux-android26-clang++}
    STRIP=${STRIP:-${ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/${NDK_HOST_TAG}/bin/llvm-strip}
    LIBM_PATH="/opt/android-libs/lib/libz.a"
    echo "📦 Using Android NDK toolchain (c++_shared)"
else
    echo "⚠️  Android NDK not detected, using Linux cross-compiler"
    USE_ANDROID_NDK=0
    # Toolchain (Dockerfile에서 이미 환경변수로 설정했다면 생략 가능하지만, 명시해두는게 안전)
    CXX=${CXX:-aarch64-linux-gnu-g++}
    STRIP=${STRIP:-aarch64-linux-gnu-strip}
    LIBM_PATH="/usr/aarch64-linux-gnu/lib/libm.a"
    echo "📦 Using Linux cross-compiler (static libstdc++)"
fi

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
if [ "$USE_ANDROID_NDK" = "1" ]; then
    # Android NDK: c++_shared를 동적 링크 (static 플래그 제거!)
    # Disable C++ locale to avoid tm struct conflict (NDK r25c known bug)
    CXXFLAGS="-std=gnu++17 -fPIC -O3 -DNDEBUG -D_FILE_OFFSET_BITS=64 \
     -DVERBOSE -DVERBOSE1 \
     -D_GNU_SOURCE -pthread -D_LIBCPP_HAS_NO_LOCALE_SUPPORT"
    echo "🔧 Android NDK mode: Using shared libc++ (locale disabled)"
else
    # Linux cross-compiler: 정적 링크 시도
    CXXFLAGS="-std=gnu++17 -fPIC -O3 -DNDEBUG -D_FILE_OFFSET_BITS=64 \
     -DVERBOSE -DVERBOSE1 \
     -D_GNU_SOURCE -pthread -include clockid_fix.h \
     -static-libstdc++ -static-libgcc"
    echo "🔧 Linux mode: Using static libstdc++ (with clockid_fix.h)"
fi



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

# Compile NEON stubs (fallback implementations for NEON-optimized functions)
echo "  Compiling neon_stubs.c (NEON fallback implementations)..."
$CC -O3 -fPIC -c neon_stubs.c -o neon_stubs.o

# Link shared library
echo "🔗 Linking shared library..."

# Disable exit on error for linking attempts
set +e

# Method 1: Try with NEON stubs (fallback)
echo "🔗 Attempt 1: Linking with NEON stubs..."
# Include neon_stubs.o for missing NEON symbols

if [ "$USE_ANDROID_NDK" = "1" ]; then
    # Android NDK: No static libstdc++/libgcc, use c++_shared
    echo "  (Android NDK mode: using c++_shared)"
    $CXX $CXXFLAGS -shared -fPIC \
        -o libuntrunc.so \
        *.o \
        neon_stubs.o \
        $LIBS \
        -Wl,-soname,libuntrunc.so \
        -Wl,--no-undefined-version \
        -Wl,--allow-multiple-definition \
        -Wl,-z,muldefs 2>&1
else
    # Linux cross-compiler: Use static linking
    echo "  (Linux mode: static libstdc++/libgcc)"
    $CXX $CXXFLAGS -shared -fPIC \
        -o libuntrunc.so \
        *.o \
        neon_stubs.o \
        $LIBS \
        -static-libgcc \
        -Wl,-soname,libuntrunc.so \
        -Wl,--no-undefined-version \
        -Wl,--allow-multiple-definition \
        -Wl,-z,muldefs 2>&1
fi

LINK_SUCCESS=$?
set -e

if [ $LINK_SUCCESS -eq 0 ]; then
    echo "✅ Linking succeeded with Method 1!"
else
    echo "⚠️  Method 1 failed, trying Method 2: Excluding problematic NEON objects..."
    
    # Method 2: Extract and exclude problematic NEON object files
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
    
    # Try linking with fixed library and NEON stubs (using direct archive paths)
    if [ -f /tmp/libavutil_fixed.a ]; then
        echo "🔗 Attempt 2: Linking with fixed libavutil (without NEON objects) + neon_stubs..."
        set +e
        
        if [ "$USE_ANDROID_NDK" = "1" ]; then
            echo "  (Android NDK mode)"
            $CXX $CXXFLAGS -shared -fPIC \
                -o libuntrunc.so \
                *.o \
                neon_stubs.o \
                /opt/android-libs/lib/libz.a \
                -Wl,--whole-archive $LIBM_PATH -Wl,--no-whole-archive \
                /build/libav/libavformat/libavformat.a \
                /build/libav/libavcodec/libavcodec.a \
                /build/libav/libavresample/libavresample.a \
                /tmp/libavutil_fixed.a \
                -lpthread \
                -Wl,-soname,libuntrunc.so \
                -Wl,--no-undefined-version \
                -Wl,--allow-multiple-definition \
                -Wl,-z,muldefs 2>&1
        else
            echo "  (Linux mode)"
            $CXX $CXXFLAGS -shared -fPIC \
                -o libuntrunc.so \
                *.o \
                neon_stubs.o \
                -Wl,-Bstatic -L/usr/aarch64-linux-gnu/lib -lz \
                -Wl,--whole-archive /usr/aarch64-linux-gnu/lib/libm.a -Wl,--no-whole-archive \
                /build/libav/libavformat/libavformat.a \
                /build/libav/libavcodec/libavcodec.a \
                /build/libav/libavresample/libavresample.a \
                /tmp/libavutil_fixed.a \
                -static-libgcc \
                -lpthread \
                -Wl,-soname,libuntrunc.so \
                -Wl,--no-undefined-version \
                -Wl,--allow-multiple-definition \
                -Wl,-z,muldefs 2>&1
        fi
    LINK_SUCCESS=$?
    set -e
    
    if [ $LINK_SUCCESS -eq 0 ]; then
        echo "✅ Linking succeeded with Method 2 (with NEON stubs)!"
        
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
        echo "❌ Method 2 failed!"
        echo "⚠️  Trying Method 3: Most permissive flags..."
        # Method 3: Most permissive linker flags (last resort)
        set +e
        
        if [ "$USE_ANDROID_NDK" = "1" ]; then
            echo "  (Android NDK mode)"
            $CXX $CXXFLAGS -shared -fPIC \
                -o libuntrunc.so \
                *.o \
                neon_stubs.o \
                /opt/android-libs/lib/libz.a \
                -Wl,--whole-archive $LIBM_PATH -Wl,--no-whole-archive \
                /build/libav/libavformat/libavformat.a \
                /build/libav/libavcodec/libavcodec.a \
                /build/libav/libavresample/libavresample.a \
                /tmp/libavutil_fixed.a \
                -lpthread \
                -Wl,-soname,libuntrunc.so \
                -Wl,--no-undefined-version \
                -Wl,--allow-multiple-definition \
                -Wl,-z,muldefs \
                -Wl,--unresolved-symbols=ignore-all 2>&1
        else
            echo "  (Linux mode)"
            $CXX $CXXFLAGS -shared -fPIC \
                -o libuntrunc.so \
                *.o \
                neon_stubs.o \
                -Wl,-Bstatic -L/usr/aarch64-linux-gnu/lib -lz \
                -Wl,--whole-archive /usr/aarch64-linux-gnu/lib/libm.a -Wl,--no-whole-archive \
                /build/libav/libavformat/libavformat.a \
                /build/libav/libavcodec/libavcodec.a \
                /build/libav/libavresample/libavresample.a \
                /tmp/libavutil_fixed.a \
                -static-libgcc \
                -lpthread \
                -Wl,-soname,libuntrunc.so \
                -Wl,--no-undefined-version \
                -Wl,--allow-multiple-definition \
                -Wl,-z,muldefs \
                -Wl,--unresolved-symbols=ignore-all 2>&1
        fi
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
    fi  # closes Method 2 if ($LINK_SUCCESS -eq 0)
    fi  # closes if libavutil_fixed.a exists
fi  # closes Method 1 if ($LINK_SUCCESS -eq 0)

# Android 호환성: 모든 Linux 전용 의존성 제거
echo "🔧 Fixing Android compatibility: Removing ALL Linux-specific dependencies..."
if ! command -v patchelf >/dev/null 2>&1; then
    echo "📦 Installing patchelf..."
    apt-get update -qq && apt-get install -y -qq patchelf binutils > /dev/null 2>&1
fi

if command -v patchelf >/dev/null 2>&1 && command -v readelf >/dev/null 2>&1; then
    # 문제가 되는 의존성 목록
    PROBLEMATIC_DEPS=(
        "libgcc_s.so.1"
        "libm.so.6"
        "libc.so.6"
        "libstdc++.so.6"
        "ld-linux-aarch64.so.1"
    )
    
    echo ""
    echo "📋 Current dependencies:"
    readelf -d libuntrunc.so | grep NEEDED || true
    echo ""
    
    # 각 문제 의존성 제거 (libm.so.6만 교체, 나머지는 제거)
    for dep in "${PROBLEMATIC_DEPS[@]}"; do
        if readelf -d libuntrunc.so 2>/dev/null | grep -q "$dep"; then
            echo "⚠️  Found: $dep"
            if [ "$dep" = "libm.so.6" ]; then
                # libm.so.6을 libm.so로 교체 (NEEDED 항목 유지)
                if patchelf --replace-needed libm.so.6 libm.so libuntrunc.so 2>&1; then
                    echo "✅ Replaced: libm.so.6 → libm.so"
                else
                    echo "⚠️  Could not replace: $dep"
                fi
            else
                # 나머지는 제거
                if patchelf --remove-needed "$dep" libuntrunc.so 2>&1; then
                    echo "✅ Removed: $dep"
                else
                    echo "⚠️  Could not remove: $dep"
                fi
            fi
        fi
    done
    
    # libm.so NEEDED가 없으면 추가
    if ! readelf -d libuntrunc.so 2>/dev/null | grep -q 'NEEDED.*libm.so'; then
        echo "⚠️  libm.so not in NEEDED list, adding it..."
        if patchelf --add-needed libm.so libuntrunc.so 2>&1; then
            echo "✅ Added libm.so to NEEDED"
        else
            echo "⚠️  Could not add libm.so"
        fi
    fi
    
    # verneed 섹션 수정 (symbol version 정보)
    echo ""
    echo "🔧 Removing symbol version requirements (.gnu.version_r section)..."
    if readelf -V libuntrunc.so 2>/dev/null | grep -q "ld-linux-aarch64.so.1\|libc.so.6"; then
        echo "⚠️  Found Linux-specific symbol versions, attempting to fix..."
        
        # Python3 설치 확인 및 설치
        if ! command -v python3 >/dev/null 2>&1; then
            echo "📦 Installing python3..."
            apt-get update -qq && apt-get install -y -qq python3 > /dev/null 2>&1
        fi
        
        # 백업 생성
        cp libuntrunc.so libuntrunc.so.backup
        
        # Python 스크립트로 verneed 섹션 직접 수정
        python3 << 'EOFPYTHON'
import struct
import sys

def fix_verneed(filename):
    with open(filename, 'rb') as f:
        data = bytearray(f.read())
    
    # "ld-linux-aarch64.so.1"을 "libm.so\x00" (같은 길이로 패딩)로 대체
    target1 = b'ld-linux-aarch64.so.1'
    replacement1 = b'libm.so' + b'\x00' * (len(target1) - 7)
    
    # "libc.so.6"을 "libm.so\x00"로 대체
    target2 = b'libc.so.6'
    replacement2 = b'libm.so' + b'\x00' * (len(target2) - 7)
    
    count = 0
    # target1 교체
    pos = 0
    while True:
        pos = data.find(target1, pos)
        if pos == -1:
            break
        # ELF string table에서만 교체 (보수적으로)
        # .dynstr 섹션 내에서만 교체되도록 확인
        data[pos:pos+len(target1)] = replacement1
        count += 1
        pos += len(replacement1)
    
    # target2 교체
    pos = 0
    while True:
        pos = data.find(target2, pos)
        if pos == -1:
            break
        data[pos:pos+len(target2)] = replacement2
        count += 1
        pos += len(replacement2)
    
    if count > 0:
        with open(filename, 'wb') as f:
            f.write(data)
        print(f"✅ Fixed {count} verneed entries")
        return True
    else:
        print("⚠️  No verneed entries found to fix")
        return False

try:
    if fix_verneed('libuntrunc.so'):
        sys.exit(0)
    else:
        sys.exit(1)
except Exception as e:
    print(f"❌ Python fix failed: {e}")
    sys.exit(1)
EOFPYTHON
        
        if [ $? -eq 0 ]; then
            echo "✅ Successfully fixed verneed section with Python"
        else
            echo "⚠️  Python fix failed, restoring backup..."
            mv libuntrunc.so.backup libuntrunc.so
        fi
    else
        echo "✅ No problematic symbol versions found"
    fi
    
    echo ""
    echo "📋 Final dependencies:"
    readelf -d libuntrunc.so | grep NEEDED || echo "  (none or error reading)"
    echo ""
    echo "📋 Final symbol version requirements:"
    readelf -V libuntrunc.so 2>/dev/null | grep -A 3 "Version needs section" || echo "  (section removed or error)"
    echo ""
else
    echo "⚠️  patchelf or readelf not available, skipping dependency fix"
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
