# Untrunc Android 포팅 문제점 및 해결 현황

## 📋 문제점 목록

### 1. **빌드 타임 문제**

#### 1.1 JNI 헤더 충돌
- **문제**: `untrunc/libav/libavcodec/jni.h`와 Android NDK의 `jni.h` 충돌
- **해결**: 
  - `untrunc_jni.cpp`에서 `<jni.h>` 직접 포함
  - CMakeLists.txt에서 `BEFORE PRIVATE`로 JNI 헤더 경로 최우선 설정
  - `-isystem${JNI_INCLUDE_DIR}` 플래그 추가

#### 1.2 FFmpeg/Libav 정적 라이브러리 링크
- **문제**: 순환 의존성으로 인한 링크 실패
- **해결**: 
  - `--start-group` / `--end-group` 사용
  - `lld` 링커 강제 사용 (`-fuse-ld=lld`)
  - `-Wl,--allow-multiple-definition` 플래그 추가

#### 1.3 mpegaudio 심볼 문제
- **문제**: `avpriv_mpegaudio_decode_header` 심볼이 링크 시 제거됨
- **해결**: 
  - `untrunc_export.lds`에서 심볼 명시적 익스포트
  - `-u avpriv_mpegaudio_decode_header` 플래그 추가
  - `--no-gc-sections` 플래그 추가

#### 1.4 Android NDK 호환성
- **문제**: POSIX 함수 및 타입 정의 누락
- **해결**: 
  - `android_fix.h` 생성 (nanosleep, time_t 등 정의)
  - `_POSIX_C_SOURCE=200809L`, `_GNU_SOURCE` 매크로 정의
  - `HAVE_*` 매크로로 libm.h 충돌 방지

#### 1.5 C++ 표준 라이브러리 호환성
- **문제**: `_LIBCPP_DISABLE_AVAILABILITY` 관련 오류
- **해결**: 
  - `-D_LIBCPP_DISABLE_AVAILABILITY=1` 플래그 추가
  - `-Wno-register` 플래그 추가 (FFmpeg 코드의 register 키워드 경고 억제)

### 2. **런타임 문제**

#### 2.1 라이브러리 로드 실패
- **가능한 원인**:
  - `libuntrunc.so`가 `jniLibs/arm64-v8a/`에 없음
  - 의존성 라이브러리 누락 (libc++_shared.so 등)
  - 아키텍처 불일치
- **해결 상태**: 
  - `UntruncContext.kt`에서 `System.loadLibrary("c++_shared")` 먼저 로드
  - 상세한 로깅 추가 (`UnsatisfiedLinkError` 캐치 및 로그)

#### 2.2 네이티브 메서드 호출 실패
- **가능한 원인**:
  - JNI 함수 시그니처 불일치
  - 심볼 익스포트 누락
- **해결 상태**: 
  - `untrunc_export.lds`에서 `Java_*` 심볼 명시적 익스포트
  - `untrunc_repair` 함수도 익스포트

#### 2.3 복구 프로세스 실패
- **가능한 원인**:
  - `mp4.open()` 실패 (파일 읽기 실패, 파싱 실패)
  - `mp4.repair()` 실패 (모든 전략 실패)
  - `mp4.saveVideo()` 실패 (파일 쓰기 실패)
- **해결 상태**: 
  - `untrunc_wrapper.cpp`에 상세한 로깅 추가
  - 각 단계별 예외 처리 추가
  - 4가지 전략 (FIRST, SAME, SEARCH, LAST) 순차 시도

### 3. **현재 미해결 문제**

#### 3.1 실제 런타임 에러 미확인
- **상태**: 사용자가 구체적인 에러 메시지를 제공하지 않음
- **필요한 작업**: 
  - Logcat에서 `UntruncContext`, `UntruncJNI`, `UntruncNativeRaw` 태그 로그 확인
  - `UnsatisfiedLinkError` 발생 여부 확인
  - 네이티브 함수 호출 시 예외 발생 여부 확인

#### 3.2 파일 경로 문제 가능성
- **가능한 원인**:
  - Android 파일 시스템 권한 문제
  - 경로 인코딩 문제 (UTF-8 변환)
- **해결 상태**: 
  - `untrunc_jni.cpp`에서 `ScopedUtfChars` 사용하여 UTF-8 변환
  - 파일 존재 여부 및 읽기 권한 검증 (`RecordingFinalizer.kt`)

#### 3.3 FFmpeg 초기화 문제 가능성
- **가능한 원인**:
  - FFmpeg 라이브러리 초기화 실패
  - 코덱 찾기 실패
- **해결 상태**: 
  - `Mp4::open()`에서 `avformat_open_input()` 호출 시 에러 처리
  - 예외 처리 추가

## 🔧 해결 방법

### 즉시 확인해야 할 사항

1. **Logcat 로그 확인**:
   ```bash
   adb logcat | grep -E "UntruncContext|UntruncJNI|UntruncNativeRaw"
   ```

2. **라이브러리 로드 상태 확인**:
   - `UntruncContext` init 블록에서 로그 확인
   - `isLibraryAvailable()` 반환값 확인

3. **네이티브 메서드 호출 확인**:
   - `repairRecordingNative` 호출 전후 로그 확인
   - 반환값 확인 (0: 성공, -1: 실패)

4. **파일 경로 확인**:
   - 입력 파일 존재 여부
   - 출력 디렉토리 쓰기 권한
   - 파일 경로가 올바른지 확인

### 추가 디버깅 방법

1. **라이브러리 심볼 확인**:
   ```bash
   nm -D libuntrunc.so | grep -E "Java_|untrunc_repair"
   ```

2. **의존성 확인**:
   ```bash
   readelf -d libuntrunc.so | grep NEEDED
   ```

3. **크래시 로그 확인**:
   ```bash
   adb logcat | grep -E "FATAL|SIGSEGV|SIGABRT"
   ```

## 📝 다음 단계

1. 실제 에러 로그 수집
2. 문제점 특정
3. 구체적인 수정 적용
4. 테스트 및 검증

## ⚠️ 주의사항

- 현재 코드는 로깅이 충분히 추가되어 있으므로, 실제 에러 로그를 확인하면 문제를 빠르게 파악할 수 있습니다.
- `libuntrunc.so` 파일이 제대로 빌드되었는지 확인하세요.
- Android 디바이스의 아키텍처가 `arm64-v8a`인지 확인하세요.


