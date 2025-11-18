# FFmpeg Remux 복구 테스트 가이드

## 📱 1. 빌드 및 설치

```bash
# Android Studio에서
# Build > Make Project (Ctrl+F9)
# Run > Run 'app' (Shift+F10)

# 또는 터미널에서
cd S13P31B104/app
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 📞 2. 테스트 방법

### 방법 A: 실제 전화 걸기
1. 앱 실행
2. 전화 걸기 (통화 시작)
3. 통화 중 녹음이 시작됨
4. 통화 종료 시 자동으로 복구 시도

### 방법 B: 테스트 화면 사용 (있는 경우)
- 앱 내 테스트 화면에서 직접 테스트 가능

## 📊 3. 결과 확인 방법

### 방법 1: Logcat으로 실시간 확인 (권장)

#### Android Studio에서:
1. **View > Tool Windows > Logcat** 열기
2. 필터 설정:
   ```
   tag:REC-TEST | tag:RecordingFinalizer | tag:UntruncContext
   ```
3. 또는 검색어:
   ```
   REC-TEST RecordingFinalizer FFmpeg remux
   ```

#### ADB 명령어로:
```bash
# 모든 관련 로그 확인
adb logcat -s REC-TEST RecordingFinalizer UntruncContext UntruncJNI UntruncNativeRaw

# 또는 특정 태그만
adb logcat REC-TEST:* *:S

# 파일로 저장
adb logcat -s REC-TEST RecordingFinalizer > recovery_test.log
```

### 방법 2: 성공/실패 판단 기준

#### ✅ 성공 로그 예시:
```
I/REC-TEST: [snapshotAndFinalize] repairWithFFmpegRemux 호출...
I/RecordingFinalizer: === FFmpeg remux 복구 시작 ===
I/RecordingFinalizer: 전략 1: 기본 remux 시도 (에러 무시)
I/RecordingFinalizer: ✅ 전략 1 성공: /path/to/file_remuxed.m4a
I/REC-TEST: [snapshotAndFinalize] ✅ 복구 성공: /path/to/file_remuxed.m4a, size=12345 bytes
I/REC-TEST: [snapshotAndFinalize] 복구된 파일 검증 결과:
I/REC-TEST: [snapshotAndFinalize]   - duration: 5000ms (5.0초)
I/REC-TEST: [snapshotAndFinalize]   - mimeType: audio/mp4
I/REC-TEST: [snapshotAndFinalize] ✅ 검증 성공 - duration > 0
```

#### ❌ 실패 로그 예시:
```
I/RecordingFinalizer: === FFmpeg remux 복구 시작 ===
I/RecordingFinalizer: 전략 1: 기본 remux 시도 (에러 무시)
W/RecordingFinalizer: FFmpeg 실패 (rc=1): ...
I/RecordingFinalizer: 전략 2: frag_keyframe 옵션 추가
W/RecordingFinalizer: FFmpeg 실패 (rc=1): ...
I/RecordingFinalizer: 전략 3: skip_initial_bytes 시도
W/RecordingFinalizer: FFmpeg 실패 (rc=1): ...
I/RecordingFinalizer: 전략 4: mp4 포맷으로 시도
W/RecordingFinalizer: FFmpeg 실패 (rc=1): ...
W/RecordingFinalizer: ⚠️ 모든 FFmpeg remux 전략 실패
I/REC-TEST: [snapshotAndFinalize] FFmpeg remux 실패, untrunc 시도...
```

### 방법 3: 파일 시스템에서 확인

#### 복구된 파일 위치:
```bash
# 앱 내부 저장소
adb shell run-as com.sajaguys.phishing ls -lh /data/data/com.sajaguys.phishing/files/recordings/

# 또는 외부 저장소 (권한 있는 경우)
adb shell ls -lh /sdcard/Android/data/com.sajaguys.phishing/files/recordings/
```

#### 파일 확인:
```bash
# 파일 목록 확인
adb shell run-as com.sajaguys.phishing find /data/data/com.sajaguys.phishing/files -name "*remuxed*" -o -name "*repaired*"

# 파일 크기 확인
adb shell run-as com.sajaguys.phishing ls -lh /data/data/com.sajaguys.phishing/files/recordings/*.m4a
```

### 방법 4: 파일 다운로드 및 재생 확인

```bash
# 파일 다운로드
adb pull /data/data/com.sajaguys.phishing/files/recordings/file_remuxed.m4a ./

# 또는 외부 저장소에서
adb pull /sdcard/Android/data/com.sajaguys.phishing/files/recordings/file_remuxed.m4a ./

# PC에서 재생 테스트 (VLC, ffplay 등)
ffplay file_remuxed.m4a
# 또는
vlc file_remuxed.m4a
```

## 🔍 4. 주요 확인 포인트

### 성공 시 확인:
- ✅ `✅ 전략 X 성공` 로그
- ✅ `✅ 복구 성공` 로그
- ✅ `duration > 0` (재생 가능)
- ✅ 파일 크기 > 0
- ✅ mimeType이 올바름 (audio/mp4, audio/mpeg 등)

### 실패 시 확인:
- ❌ 어떤 전략까지 시도했는지
- ❌ FFmpeg 에러 메시지 (rc=1 등)
- ❌ 파일이 생성되었는지 (크기 0인지)
- ❌ untrunc fallback이 시도되었는지

## 📝 5. 로그 분석 예시

### FFmpeg remux 성공:
```
I/RecordingFinalizer: === FFmpeg remux 복구 시작 ===
I/RecordingFinalizer: 깨진 파일: /path/to/broken.m4a
I/RecordingFinalizer:   - 존재: true
I/RecordingFinalizer:   - 크기: 12345 bytes
I/RecordingFinalizer: 전략 1: 기본 remux 시도 (에러 무시)
I/RecordingFinalizer: ✅ 전략 1 성공: /path/to/broken_remuxed.m4a
I/REC-TEST: [snapshotAndFinalize] ✅ 복구 성공
```

### FFmpeg remux 실패 → untrunc 시도:
```
I/RecordingFinalizer: === FFmpeg remux 복구 시작 ===
I/RecordingFinalizer: 전략 1: 기본 remux 시도 (에러 무시)
W/RecordingFinalizer: FFmpeg 실패 (rc=1): ...
I/RecordingFinalizer: 전략 2: frag_keyframe 옵션 추가
W/RecordingFinalizer: FFmpeg 실패 (rc=1): ...
W/RecordingFinalizer: ⚠️ 모든 FFmpeg remux 전략 실패
I/REC-TEST: [snapshotAndFinalize] FFmpeg remux 실패, untrunc 시도...
I/UntruncContext: === repairRecording 호출 ===
I/UntruncJNI: repairRecordingNative 시작
...
```

## 🐛 6. 문제 해결

### 문제: 로그가 안 보임
```bash
# 로그 레벨 확인
adb logcat *:V

# 특정 패키지만
adb logcat | grep "com.sajaguys.phishing"
```

### 문제: 파일이 생성되지 않음
- 권한 확인: `adb shell run-as com.sajaguys.phishing ls -l /data/data/com.sajaguys.phishing/files/`
- 디렉토리 확인: 로그에서 출력 디렉토리 경로 확인

### 문제: FFmpeg 실패
- FFmpegKit 라이브러리 로드 확인
- 에러 메시지 확인 (로그의 `FFmpeg 실패` 부분)

## 📋 7. 체크리스트

테스트 후 확인:
- [ ] Logcat에서 `✅ 전략 X 성공` 로그 확인
- [ ] Logcat에서 `✅ 복구 성공` 로그 확인
- [ ] Logcat에서 `duration > 0` 확인
- [ ] 파일 시스템에서 복구된 파일 존재 확인
- [ ] 파일 크기 > 0 확인
- [ ] 다운로드하여 실제 재생 가능한지 확인

## 💡 팁

1. **실시간 모니터링**: 테스트 전에 Logcat 필터를 미리 설정해두면 편리합니다.
2. **로그 저장**: 중요한 테스트는 로그를 파일로 저장해두세요.
3. **단계별 확인**: 각 전략이 실패하면 다음 전략으로 넘어가는지 확인하세요.
4. **파일 검증**: 복구된 파일은 실제로 재생해보는 것이 가장 확실합니다.


