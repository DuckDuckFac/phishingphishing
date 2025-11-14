# Untrunc Android 빌드 가이드 (Docker Cross-compile)

이 가이드는 Docker를 사용하여 untrunc을 Android ARM64용 shared library로 빌드하는 방법을 설명합니다.

## 전제 조건

1. **Docker 설치**
   - Windows: [Docker Desktop](https://www.docker.com/products/docker-desktop)
   - Linux/Mac: `sudo apt install docker.io` 또는 Homebrew

2. **Docker 실행 확인**
   ```bash
   docker --version
   ```

## 빌드 방법

### Windows

```cmd
cd app\src\main\cpp\untrunc
build-android.bat
```

### Linux/Mac

```bash
cd app/src/main/cpp/untrunc
chmod +x build-android.sh build.sh
./build-android.sh
```

## 빌드 과정

1. **Docker 이미지 빌드**
   - Ubuntu 22.04 기반
   - ARM64 cross-compiler (gcc-aarch64-linux-gnu) 설치

2. **컴파일**
   - untrunc 소스 파일들을 ARM64용으로 컴파일
   - FFmpeg 정적 라이브러리 링크

3. **Shared Library 생성**
   - `libuntrunc.so` 생성
   - `app/src/main/jniLibs/arm64-v8a/`에 복사

## 결과물

빌드 성공 시:
```
app/src/main/jniLibs/arm64-v8a/libuntrunc.so
```

이 파일은 Android 앱 빌드 시 자동으로 APK에 포함됩니다.

## Android 프로젝트 설정

### 1. CMakeLists.txt 수정 (선택사항)

현재 `CMakeLists.txt`에서 untrunc 빌드가 활성화되어 있지만, prebuilt `.so`를 사용할 경우 충돌할 수 있습니다.

**옵션 A: untrunc 빌드 비활성화 (권장)**

`app/src/main/cpp/CMakeLists.txt`에서 untrunc 블록을 조건부로 비활성화:

```cmake
# untrunc은 prebuilt library 사용
set(USE_PREBUILT_UNTRUNC TRUE)

if(EXISTS "${UNTRUNC_DIR}/main.cpp" AND NOT USE_PREBUILT_UNTRUNC)
    # 기존 untrunc 빌드 코드...
endif()
```

**옵션 B: 그대로 두기**

prebuilt `.so`가 있으면 Gradle이 자동으로 우선 사용합니다.

### 2. JNI 로딩

Kotlin/Java에서:
```kotlin
System.loadLibrary("untrunc")
```

### 3. 함수 시그니처

JNI 함수는 기존과 동일하게 유지:
- 함수명: `Java_패키지명_클래스명_함수명`
- 네이티브 메서드 선언과 일치해야 함

## 문제 해결

### Docker 빌드 실패
- Docker가 실행 중인지 확인
- 디스크 공간 확인
- 권한 문제 확인 (Linux/Mac: `sudo`)

### .so 파일이 생성되지 않음
- 빌드 로그 확인
- FFmpeg 라이브러리 경로 확인
- 소스 파일 누락 확인

### Android에서 로드 실패
- 아키텍처 확인: `arm64-v8a`만 지원
- 파일명 확인: `libuntrunc.so` (lib 접두사 필수)
- JNI 함수 시그니처 확인

## 참고

- 빌드된 .so는 glibc 기반이지만 Android bionic과 호환됩니다
- FFmpeg는 정적으로 링크되어 런타임 의존성이 없습니다
- Android API 레벨 26 이상에서 테스트되었습니다

