# Quick Start: Docker 빌드

## Windows에서 빌드

```cmd
cd app\src\main\cpp\untrunc
build-android.bat
```

## Linux/Mac에서 빌드

```bash
cd app/src/main/cpp/untrunc
chmod +x build-android.sh build.sh
./build-android.sh
```

## 결과

빌드 성공 시 `app/src/main/jniLibs/arm64-v8a/libuntrunc.so` 파일이 생성됩니다.

이 파일은 Android 앱 빌드 시 자동으로 APK에 포함됩니다.

## 다음 단계

1. Android Studio에서 앱 빌드
2. JNI에서 `System.loadLibrary("untrunc")` 호출
3. 디바이스에서 테스트

자세한 내용은 `BUILD_ANDROID.md`를 참조하세요.

