# 🎙️ Whisper.cpp STT 실행 가이드 (Windows)

## 📌 개요
이 문서는 **S13P31B104/ai/stt** 폴더 환경에서  
`whisper.cpp`를 활용해 **음성(STT: Speech-to-Text)** 변환을 실행하는 방법을 단계별로 안내합니다.  
모델은 `ggml-small` 기준이며, 다른 모델(`tiny`, `base`, `medium` 등)도 동일한 방식으로 사용할 수 있습니다.

---

## ✅ 1. whisper.cpp 클론

```powershell
cd S13P31B104/ai/stt
git clone https://github.com/ggerganov/whisper.cpp.git
````

---

## ✅ 2. whisper.cpp 빌드 (Release 모드)

```powershell
cd whisper.cpp
cmake -S . -B build -DWHISPER_NO_FEATURES=ON -DCMAKE_BUILD_TYPE=Release
cmake --build build --config Release
```

빌드 완료 후 아래 파일들이 생성됩니다:

* `build/bin/Release/whisper-cli.exe`
* `build/bin/Release/quantize.exe`
* 기타 예제 실행 파일들

---

## ✅ 3. 빌드 테스트

```powershell
.\build\bin\Release\whisper-cli.exe -h
```

도움말이 출력되면 빌드 성공입니다.

---

## ✅ 4. STT용 폴더 구성

`ai/stt` 루트 경로로 돌아와 다음 폴더를 생성합니다.

```powershell
cd ..
mkdir .\input, .\work, .\output, .\models, .\scripts
```

폴더 구조 예시:

```
ai/stt
 ┣ whisper.cpp/
 ┣ input/      ← 원본 오디오(mp3/m4a/wav)
 ┣ work/       ← 정규화된 오디오(WAV 16kHz)
 ┣ output/     ← STT 결과(txt/json)
 ┣ models/     ← 모델 파일(.bin)
 ┗ scripts/
```

---

## ✅ 5. 테스트 오디오 준비 및 정규화

`input` 폴더에 테스트 오디오(`test.mp3` 등)를 넣고
다음 명령어로 16kHz, mono, PCM 포맷으로 변환합니다.

```powershell
ffmpeg -y -i ".\input\test.mp3" -ac 1 -ar 16000 -c:a pcm_s16le ".\work\normalized.wav"
```

> 🎧 *모든 오디오는 16kHz 모노 WAV로 맞춰야 인식률이 높습니다.*

---

## ✅ 6. 모델 다운로드 (예: small)

```powershell
cd whisper.cpp
.\models\download-ggml-model.cmd small
```

다운로드가 완료되면 `ggml-small.bin` 파일이 생성됩니다.

---

## ✅ 7. 모델 이동

다운로드한 모델을 `ai/stt/models` 폴더로 복사합니다.
(경로는 본인 환경에 맞게 수정)

```powershell
Copy-Item "C:\Users\SSAFY\Documents\GitLab\S13P31B104\ai\stt\whisper.cpp\models\ggml-small.bin" "C:\Users\SSAFY\Documents\GitLab\S13P31B104\ai\stt\models\"
```

---

## ✅ 8. STT 실행

```powershell
$cli = "C:\Users\SSAFY\Documents\GitLab\S13P31B104\ai\stt\whisper.cpp\build\bin\Release\whisper-cli.exe"

& $cli `
  -m "C:\Users\SSAFY\Documents\GitLab\S13P31B104\ai\stt\models\ggml-small.bin" `
  -f "C:\Users\SSAFY\Documents\GitLab\S13P31B104\ai\stt\work\normalized.wav" `
  -l ko -t 4 -otxt -oj `
  -of "C:\Users\SSAFY\Documents\GitLab\S13P31B104\ai\stt\output\call_1234"
```

### 🔍 옵션 설명

| 옵션      | 의미                                   |
| ------- | ------------------------------------ |
| `-m`    | 사용할 모델 파일 경로 (`.bin`)                |
| `-f`    | 입력 오디오 파일 경로 (`.wav`)                |
| `-l`    | 언어 설정 (예: `ko` = 한국어, `en` = 영어)     |
| `-t`    | 스레드 수 (CPU 코어 수에 맞게 조정, Flip3 권장: 4) |
| `-otxt` | 텍스트 파일(`.txt`)로 출력                   |
| `-oj`   | JSON 파일(`.json`)로 출력                 |
| `-of`   | 출력 파일 이름 접두어                         |

---

## ✅ 9. 결과 확인

STT 결과는 `output` 폴더 내에 생성됩니다.

예시:

```
output/
 ┣ call_1234.txt   ← 변환된 텍스트
 ┗ call_1234.json  ← 세그먼트별 타임스탬프 포함
```

---

## ✅ 10. 실행 예시 코드 (요약)

```powershell
$cli = ".\whisper.cpp\build\bin\Release\whisper-cli.exe"

& $cli `
  -m ".\models\ggml-small.bin" `       # 모델 파일 경로
  -f ".\work\normalized.wav" `         # 정규화된 오디오
  -l ko `                              # 한국어 고정 (auto 가능)
  -t 4 `                               # CPU 스레드 개수
  -otxt -oj `                          # txt / json 결과 모두 출력
  -of ".\output\call_1234"             # 출력 파일 접두어
```

---

## ⚡ 참고 팁

* **모델 종류**

  * `tiny` (가장 빠름, 정확도 낮음)
  * `base` (균형형)
  * `small` (정확도↑, 속도↓)
* **한국어 인식률 향상 팁**

  * `-l ko` 명시
  * `16kHz mono PCM` 입력
* **CPU 스레드 조절**

  * Flip3 기준 `-t 4` 권장
  * 발열/과부하 시 3~4로 유지

---

## 📁 결과 예시

```
call_1234.txt
> 네 고객님, 잠시만 기다려주세요. OTP 인증번호는 482937입니다.

call_1234.json
{
  "segments": [
    {"start": 0.00, "end": 4.50, "text": "네 고객님, 잠시만 기다려주세요."},
    {"start": 4.50, "end": 8.20, "text": "OTP 인증번호는 482937입니다."}
  ]
}
```

---

> ✨ **정상적으로 결과가 생성되면 STT 파이프라인 준비 완료입니다.**
> 다음 단계에서는 Whisper.cpp를 JNI로 연결하거나, 앱 내부에서 온디바이스 음성 인식으로 통합할 수 있습니다.