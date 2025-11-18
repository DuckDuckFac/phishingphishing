# Untrunc Android 통합 가이드

## 개요

이 문서는 [untrunc](https://github.com/ponchio/untrunc)를 Android 앱에 온디바이스로 통합하는 방법을 설명합니다.

## 현재 통합 상태

✅ **완료된 작업:**
1. untrunc 소스코드 통합 (`app/src/main/cpp/untrunc/`)
2. JNI 래퍼 구현 (`untrunc_jni.cpp`)
3. C 스타일 래퍼 구현 (`untrunc_wrapper.cpp`)
4. Kotlin 인터페이스 구현 (`UntruncContext.kt`)
5. CMake 빌드 설정 완료
6. libav 정적 라이브러리 포함

## 아키텍처

```
┌─────────────────────────────────────────┐
│  Kotlin Layer                           │
│  └─ UntruncContext.kt                   │
│     └─ repairRecording()                │
└─────────────────┬───────────────────────┘
                  │ JNI
┌─────────────────▼───────────────────────┐
│  JNI Layer                              │
│  └─ untrunc_jni.cpp                     │
│     └─ Java_..._repairRecordingNative() │
└─────────────────┬───────────────────────┘
                  │ C interface
┌─────────────────▼───────────────────────┐
│  Wrapper Layer                          │
│  └─ untrunc_wrapper.cpp                 │
│     └─ untrunc_repair()                 │
└─────────────────┬───────────────────────┘
                  │ C++
┌─────────────────▼───────────────────────┐
│  Untrunc Core                           │
│  └─ mp4.cpp, track.cpp, etc.            │
│     └─ Mp4::repair()                    │
└─────────────────┬───────────────────────┘
                  │ static libs
┌─────────────────▼───────────────────────┐
│  FFmpeg/Libav                           │
│  └─ libavformat.a                       │
│  └─ libavcodec.a                        │
│  └─ libavutil.a                         │
│  └─ libavresample.a                     │
└─────────────────────────────────────────┘
```

## 빌드 설정

### CMakeLists.txt

`app/src/main/cpp/CMakeLists.txt`에 untrunc 빌드 설정이 포함되어 있습니다:

```cmake
# untrunc 소스 목록에 untrunc_jni.cpp 포함
set(UNTRUNC_SOURCE_FILES
    ...
    ${CMAKE_CURRENT_SOURCE_DIR}/untrunc_jni.cpp
    ...
)

# untrunc shared library 생성
add_library(untrunc SHARED ${UNTRUNC_SOURCE_FILES})

# libav 정적 라이브러리 링크
target_link_libraries(untrunc
    ${LOG_LIB}
    ${ANDROID_LIB}
    ${ZLIB_LIB}
    ${UNTRUNC_LIBAV_DIR}/libavformat/libavformat.a
    ${UNTRUNC_LIBAV_DIR}/libavcodec/libavcodec.a
    ${UNTRUNC_LIBAV_DIR}/libavutil/libavutil.a
    ${UNTRUNC_LIBAV_DIR}/libavresample/libavresample.a
)
```

### 링커 스크립트

`untrunc_export.lds`에 JNI 함수 export 설정이 포함되어 있습니다:

```lds
{
  global:
    avpriv_mpegaudio_decode_header;
    Java_*;              # 모든 JNI 함수 export
    untrunc_repair;      # C wrapper 함수 export
  local:
    *;
};
```

## 사용 방법

### 1. 레퍼런스 파일 준비

앱에서 녹음한 정상적인 m4a 파일을 assets에 추가하세요:

```
app/src/main/assets/untrunc/ok.m4a
```

이 파일은 같은 카메라/앱에서 녹화한 정상 파일이어야 합니다.

### 2. Kotlin에서 호출

```kotlin
import com.sajaguys.phishing.platform.call.UntruncContext

// 라이브러리 로드 확인
if (UntruncContext.isLibraryAvailable()) {
    // 깨진 파일 복구
    val success = UntruncContext.repairRecording(
        referenceFile = "/path/to/reference.m4a",
        brokenFile = "/path/to/broken.m4a",
        outputFile = "/path/to/repaired.m4a"
    )
    
    if (success) {
        // 복구 성공
    } else {
        // 복구 실패
    }
}
```

### 3. RecordingSnapshotter 통합

`RecordingSnapshotter`는 이미 untrunc를 통합하고 있습니다:

```kotlin
val repaired = RecordingSnapshotter.snapshotAndFinalize(
    source = sourceFile,
    workDir = workDir,
    outDir = outDir,
    context = context
)
```

## 파일 구조

```
app/src/main/
├── cpp/
│   ├── CMakeLists.txt              # untrunc 빌드 설정 포함
│   ├── untrunc_jni.cpp             # JNI 래퍼
│   └── untrunc/
│       ├── *.cpp                   # untrunc 코어 소스
│       ├── untrunc_wrapper.cpp     # C 스타일 래퍼
│       ├── untrunc_export.lds      # 링커 스크립트
│       └── libav/                  # FFmpeg/Libav 정적 라이브러리
│           ├── libavformat/
│           │   └── libavformat.a
│           ├── libavcodec/
│           │   └── libavcodec.a
│           ├── libavutil/
│           │   └── libavutil.a
│           └── libavresample/
│               └── libavresample.a
├── java/.../UntruncContext.kt      # Kotlin 인터페이스
└── assets/
    └── untrunc/
        └── ok.m4a                  # 레퍼런스 파일
```

## 빌드

### Gradle 빌드

앱을 빌드하면 자동으로 untrunc가 포함됩니다:

```bash
./gradlew assembleDebug
```

### 수동 빌드 (필요 시)

NDK를 사용하여 수동으로 빌드할 수 있습니다:

```bash
cd S13P31B104/app/app/src/main/cpp/untrunc
./build_improved.sh
```

## 문제 해결

### 라이브러리 로드 실패

**증상:** `UnsatisfiedLinkError` 발생

**해결 방법:**
1. `libuntrunc.so`가 `jniLibs/arm64-v8a/`에 있는지 확인
2. 라이브러리 의존성 확인 (`readelf -d libuntrunc.so`)
3. ABI 필터 확인 (`build.gradle.kts`의 `abiFilters`)

### JNI 함수 찾을 수 없음

**증상:** `NoSuchMethodError` 또는 `UnsatisfiedLinkError`

**해결 방법:**
1. `untrunc_jni.cpp`가 소스 목록에 포함되어 있는지 확인
2. 링커 스크립트에 `Java_*` 패턴이 있는지 확인
3. 함수 시그니처가 일치하는지 확인

### libav 심볼 오류

**증상:** `undefined reference to ...`

**해결 방법:**
1. libav 정적 라이브러리 파일 존재 확인
2. 링커 순서 확인 (FFmpeg 라이브러리는 circular dependency 가능)
3. `--start-group` / `--end-group` 사용 확인

## 참고 자료

- [untrunc GitHub](https://github.com/ponchio/untrunc)
- [FFmpeg Android 빌드](https://github.com/tanersener/ffmpeg-kit)
- [Android NDK 문서](https://developer.android.com/ndk)

## 라이선스

untrunc는 GPL-2.0 라이선스입니다. 앱 배포 시 라이선스 고지가 필요합니다.


