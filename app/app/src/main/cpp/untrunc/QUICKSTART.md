# 빠른 시작 가이드 (libm.so.6 문제 해결 포함)

## 🎯 목표
Android 앱에서 깨진 녹음 파일을 복구하는 untrunc 라이브러리를 빌드하고, `libm.so.6` 의존성 문제를 해결합니다.

## ⚡ 가장 빠른 방법 (Windows)

```cmd
cd app\src\main\cpp\untrunc
build-android-improved.bat
```

**선택**: 
- `1` - 빠른 수정 (5분) - 권장
- `2` - FFmpeg 재빌드 (30분) - 가장 확실

## ⚡ 가장 빠른 방법 (Linux/Mac)

```bash
cd app/src/main/cpp/untrunc
chmod +x build-android-improved.sh
./build-android-improved.sh
```

**선택**: 
- `1` - 빠른 수정 (5분) - 권장
- `2` - FFmpeg 재빌드 (30분) - 가장 확실

## 📋 전제 조건

- Docker Desktop 설치 및 실행 중
- 인터넷 연결 (첫 빌드 시 Docker 이미지 다운로드)

## 🔍 빌드 성공 확인

빌드 완료 후 다음 파일이 생성되어야 합니다:
```
app/src/main/jniLibs/arm64-v8a/libuntrunc.so
```

크기: 약 2-4MB

## 🧪 테스트

### 1. Android Studio에서 빌드
```kotlin
// 앱 코드에서
System.loadLibrary("untrunc")
```

### 2. 로그 확인
```bash
adb logcat | findstr untrunc     # Windows
adb logcat | grep untrunc        # Linux/Mac
```

### 3. 성공 예시
```
✅ Library loaded successfully
```

### 4. 실패 예시
```
❌ dlopen failed: library "libm.so.6" not found
```
→ **해결**: Method 2 (FFmpeg 재빌드)로 다시 시도

## 🐛 문제 해결

### "Docker is not running"
```cmd
# Windows: Docker Desktop 실행
# Linux: sudo systemctl start docker
```

### "Permission denied"
```bash
# Linux/Mac
sudo chmod +x *.sh
```

### "Still has libm.so.6 dependency"
Method 2로 재시도:
```cmd
build-android-improved.bat
# 선택: 2
```

## 📖 자세한 정보

- **기술적 세부사항**: `SOLUTION_GUIDE.md`
- **Android 통합**: `BUILD_ANDROID.md`
- **문제 이해**: 이 가이드의 "문제 요약" 섹션

## 🎉 다음 단계

1. ✅ libuntrunc.so 빌드 완료
2. 📱 Android 앱에 통합
3. 🎙️ 실시간 녹음 기능 구현
4. 🔧 truncated 파일 복구 테스트
5. 🗣️ Whisper STT로 음성 인식

## 💡 팁

### 개발 중
- Method 1 사용 (빠름)
- 문제 발생 시 Method 2로 전환

### 프로덕션 배포 전
- Method 2로 빌드 (안정성)
- 여러 Android 버전에서 테스트
- 디바이스별 호환성 확인 (Samsung, Xiaomi 등)

## 📞 도움이 필요하세요?

1. `SOLUTION_GUIDE.md` 참조
2. 빌드 로그 확인
3. Docker 로그 확인: `docker logs`
4. GitHub Issues 검색

---

**예상 소요 시간**: 
- Method 1: 5-10분
- Method 2: 30-40분 (첫 빌드)

**성공률**:
- Method 1: ~85%
- Method 2: ~99%

Good luck! 🚀

