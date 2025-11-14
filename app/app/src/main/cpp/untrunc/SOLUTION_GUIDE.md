# libm.so.6 의존성 문제 해결 가이드

## 문제 요약

Android 앱에서 untrunc 라이브러리를 빌드할 때 `libm.so.6` 의존성으로 인해 실행 시 `dlopen failed: library "libm.so.6" not found` 오류가 발생합니다.

### 근본 원인
- FFmpeg/Libav 정적 라이브러리(.a)가 Linux glibc의 `libm.so.6`을 참조
- Android는 `libm.so`만 제공 (버전 번호 없음)
- 정적 링크 플래그만으로는 이미 빌드된 라이브러리 내부의 의존성을 제거할 수 없음

## 해결 방법 (3가지 접근)

### ✅ 방법 1: 링커 스크립트 + patchelf (빠른 해결)

**장점**: 기존 FFmpeg 라이브러리 재사용, 빠름 (5분 이내)
**단점**: 100% 완벽하지 않을 수 있음

**구현됨**:
1. `untrunc.version` - 링커 버전 스크립트로 심볼 숨김
2. `fix_dependencies.sh` - 포괄적인 의존성 수정 스크립트
3. `build_improved.sh` - 개선된 빌드 스크립트

**사용 방법**:
```bash
# 기존 Dockerfile 사용
docker build -f Dockerfile.android -t untrunc-android-builder .

# 개선된 빌드 스크립트 실행
docker run --rm \
    -v "$(pwd):/build" \
    -v "$(pwd)/../../jniLibs/arm64-v8a:/out" \
    untrunc-android-builder \
    bash -c "cd /build && chmod +x build_improved.sh fix_dependencies.sh && ./build_improved.sh"
```

또는 개선된 Dockerfile 사용:
```bash
docker build -f Dockerfile.android.improved -t untrunc-android-builder-improved .
docker run --rm \
    -v "$(pwd):/build" \
    -v "$(pwd)/../../jniLibs/arm64-v8a:/out" \
    untrunc-android-builder-improved
```

### ✅ 방법 2: FFmpeg Android 전용 재빌드 (근본적 해결)

**장점**: 가장 확실하고 안정적, Android 최적화
**단점**: 시간 소요 (15-30분)

**구현됨**: `rebuild_ffmpeg_android.sh`

**사용 방법**:
```bash
# FFmpeg 재빌드 (Docker 컨테이너 내부에서)
docker run --rm \
    -v "$(pwd):/build" \
    untrunc-android-builder \
    bash -c "cd /build && chmod +x rebuild_ffmpeg_android.sh && ./rebuild_ffmpeg_android.sh"

# 그 다음 untrunc 빌드
docker run --rm \
    -v "$(pwd):/build" \
    -v "$(pwd)/../../jniLibs/arm64-v8a:/out" \
    untrunc-android-builder \
    bash -c "cd /build && chmod +x build_improved.sh && ./build_improved.sh"
```

### 💡 방법 3: Android NDK 사용 (궁극적 해결)

**장점**: 완벽한 Android 호환성
**단점**: 빌드 환경 재구성 필요

**가이드**:
1. Android NDK 다운로드
2. FFmpeg를 NDK 툴체인으로 빌드
3. untrunc를 NDK로 빌드

## 빌드 프로세스 비교

### 기존 방법 (build.sh)
```
소스 컴파일 → FFmpeg 링크 → patchelf 시도 (3곳) → 결과 불확실
```

### 개선된 방법 (build_improved.sh)
```
소스 컴파일 → 링커 스크립트 적용 → FFmpeg 링크 → 
포괄적 의존성 검사/수정 → 검증 → 성공 확인
```

## 검증 방법

### 빌드된 라이브러리 확인
```bash
# Linux/Docker에서
readelf -d libuntrunc.so | grep NEEDED

# 올바른 결과 (libm.so만 또는 없음):
#  0x0000000000000001 (NEEDED)             Shared library: [libc.so]
#  0x0000000000000001 (NEEDED)             Shared library: [libm.so]
#  0x0000000000000001 (NEEDED)             Shared library: [libdl.so]

# 잘못된 결과 (libm.so.6 포함):
#  0x0000000000000001 (NEEDED)             Shared library: [libm.so.6]  ❌
```

### Android 기기에서 테스트
```bash
# ADB로 라이브러리 확인
adb push app/src/main/jniLibs/arm64-v8a/libuntrunc.so /data/local/tmp/
adb shell "cd /data/local/tmp && readelf -d libuntrunc.so | grep NEEDED"
```

### Kotlin/Java에서 로드 테스트
```kotlin
try {
    System.loadLibrary("untrunc")
    Log.d("Untrunc", "✅ Library loaded successfully")
} catch (e: UnsatisfiedLinkError) {
    Log.e("Untrunc", "❌ Failed to load library: ${e.message}")
}
```

## 트러블슈팅

### 문제: patchelf가 실패함
**해결**: 
- `fix_dependencies.sh`가 자동으로 patchelf를 설치
- Method 1 실패 시 Method 2 (완전 제거) 시도

### 문제: 여전히 libm.so.6 의존성이 남음
**해결**: 
1. 방법 2 (FFmpeg 재빌드) 사용
2. 또는 빌드 로그를 확인하여 어느 단계에서 실패했는지 파악

### 문제: Android에서 "undefined symbol" 오류
**해결**:
- libm 함수가 정적으로 링크되지 않음
- `--whole-archive` 플래그 확인
- FFmpeg를 Android 툴체인으로 재빌드

### 문제: 빌드는 성공하지만 실행 시 크래시
**해결**:
- `adb logcat | grep untrunc` 로 크래시 로그 확인
- JNI 함수 시그니처 확인
- 메모리 할당 문제 확인

## 권장 사항

### 개발 단계
1. **방법 1**부터 시도 (빠름)
2. 실패 시 **방법 2** 사용 (확실함)

### 프로덕션
- **방법 2** 또는 **방법 3** 사용 (안정성)
- CI/CD에 FFmpeg 재빌드 포함
- 여러 Android 버전에서 테스트 (API 21-34)

## 추가 리소스

- [Android NDK 가이드](https://developer.android.com/ndk/guides)
- [FFmpeg Cross-compile 가이드](https://trac.ffmpeg.org/wiki/CompilationGuide)
- [patchelf 문서](https://github.com/NixOS/patchelf)

## 기술적 세부사항

### 링커 버전 스크립트 작동 원리
```
{
  global: Java_*;  // JNI 함수만 export
  local: *;        // 나머지(libm 포함)는 숨김
}
```

### patchelf 작동 원리
```bash
# ELF 파일의 NEEDED 섹션 수정
patchelf --replace-needed libm.so.6 libm.so library.so

# 또는 완전 제거
patchelf --remove-needed libm.so.6 library.so
```

### 정적 링크 vs 동적 링크
| 항목 | 정적 링크 | 동적 링크 |
|------|----------|----------|
| 파일 크기 | 큰 | 작음 |
| 의존성 | 없음 | 있음 |
| 호환성 | 높음 | 낮음 (버전 의존) |
| 권장 사용 | Android 네이티브 라이브러리 | 시스템 라이브러리 (libc) |

## 결론

`libm.so.6` 문제는 크로스 컴파일 시 흔히 발생하는 이슈입니다. 이 가이드에서 제공한 3가지 방법 중 하나를 선택하여 해결할 수 있습니다:

1. **빠른 해결**: `build_improved.sh` + `fix_dependencies.sh`
2. **확실한 해결**: FFmpeg Android 재빌드
3. **궁극적 해결**: Android NDK 전환

프로젝트 특성에 맞는 방법을 선택하세요!

