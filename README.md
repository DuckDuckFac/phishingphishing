# 📱 피싱 탐지 ONNX 모델 - Android 연동 가이드

> HyperCLOVAX 기반 음성 피싱 탐지 모델의 안드로이드 On-Device AI 구현 매뉴얼

---

## 📋 목차

- [프로젝트 개요](#-프로젝트-개요)
- [제공 파일](#-제공-파일)
- [기술 스택](#-기술-스택)
- [시작하기](#-시작하기)
- [모델 입출력 명세](#-모델-입출력-명세)
- [프롬프트 형식](#-프롬프트-형식)
- [구현 가이드](#-구현-가이드)
- [Python 레퍼런스 코드](#-python-레퍼런스-코드)
- [주의사항](#-주의사항)
- [문의](#-문의)

---

## 🎯 프로젝트 개요

이 프로젝트는 사용자의 통화 내용(텍스트)을 입력받아 AI 모델을 통해 '정상' 또는 '피싱' 여부를 판별하고, 그 이유를 설명하는 기능을 안드로이드 앱에 탑재하는 것을 목표로 합니다.

### 핵심 특징

- ✅ On-Device AI: 서버 없이 기기 내에서 모든 추론 수행
- ✅ 오프라인 작동: 네트워크 연결 불필요
- ✅ ONNX Runtime 사용: 크로스 플랫폼 최적화된 모델 실행
- ✅ 실시간 응답: 빠른 피싱 탐지 및 경고

---

## 📦 제공 파일

AI 팀으로부터 전달받은 파일 목록입니다. 모든 파일을 `app/src/main/assets/models/float32` 폴더에 포함시켜야 합니다.

```
models/float32/
├── model.onnx              # 핵심 AI 모델 파일
├── model.onnx_data         # 모델 가중치 데이터 (model.onnx와 동일 폴더 필수)
├── vocab.json              # 토큰 ID 매핑 정보
├── merges.txt              # BPE 토크나이저 병합 규칙
├── tokenizer.json          # 토크나이저 전체 설정
├── tokenizer_config.json   # 토크나이저 추가 설정
├── special_tokens_map.json # 특수 토큰 정의
├── added_tokens.json       # 추가 토큰 정보
└── config.json             # 모델 구조 정보
```

---

## 🛠 기술 스택

### 필수 의존성

```kotlin
// build.gradle (Module: app)
dependencies {
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.18.0")
}
```

### 개발 환경

- 언어: Kotlin
- 최소 SDK: API 24 (Android 7.0) 이상 권장
- 권장 기기: RAM 4GB 이상 (모델 크기 약 1~2GB)

---

## 🚀 시작하기

### Step 1: 프로젝트 설정

1. 전달받은 모든 파일을 `app/src/main/assets/onnx` 폴더에 복사
2. `build.gradle`에 ONNX Runtime 의존성 추가
3. Gradle Sync 실행

### Step 2: 모델 로드 (초기화)

```kotlin
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession

val ortEnv = OrtEnvironment.getEnvironment()
val modelBytes = context.assets.open("models/float32/model.onnx").readBytes()
val ortSession = ortEnv.createSession(modelBytes, OrtSession.SessionOptions())
```

---

## 📊 모델 입출력 명세

### 입력 (Input)

모델은 매 토큰 생성마다 다음 형식의 텐서를 요구합니다.

| 입력 이름 | 타입 | Shape | 설명 |
|---------|------|-------|------|
| `input_ids` | Int64 | `[1, seq_len]` | 토큰화된 ID 배열 |
| `attention_mask` | Int64 | `[1, seq_len]` | 어텐션 마스크 (1=유효, 0=패딩) |
| `position_ids` | Int64 | `[1, seq_len]` | 토큰 위치 정보 |
| `past_key_values.{i}.key` | Float32 | `[1, 8, past_len, 128]` | KV Cache (i=0~23) |
| `past_key_values.{i}.value` | Float32 | `[1, 8, past_len, 128]` | KV Cache (i=0~23) |

### 출력 (Output)

| 출력 인덱스 | 이름 | 타입 | Shape | 설명 |
|-----------|------|------|-------|------|
| 0 | `logits` | Float32 | `[1, seq_len, vocab_size]` | 다음 토큰 확률 분포 |
| 1~48 | `present_key_values` | Float32 | `[1, 8, seq_len, 128]` | 다음 스텝용 KV Cache |

---

## 💬 프롬프트 형식

절대 변경 금지: 모델이 학습한 정확한 형식입니다.

```kotlin
fun createPrompt(instruction: String, inputText: String): String {
    return """<|user|>
$instruction
$inputText<|endofturn|>
<|assistant|>
판정: """
}

// 사용 예시
val instruction = "다음 통화 내용을 분석하고 피싱 여부를 판정하세요."
val userInput = "안녕하세요 금융감독원입니다..."
val prompt = createPrompt(instruction, userInput)
```

---

## 🔧 구현 가이드

### 1️⃣ 토크나이저 구현 (최대 난관)

BPE(Byte-Pair Encoding) 토크나이저를 Kotlin으로 구현해야 합니다.

필요한 작업:

- `vocab.json` 파싱: 단어 → ID 맵 생성
- `merges.txt` 파싱: 토큰 병합 규칙 로드
- BPE 알고리즘 구현: 문자열 → 토큰 ID 배열 변환
- 특수 토큰 처리: `<|user|>`, `<|endofturn|>` 등 인식

대안:

- Java/Kotlin용 오픈소스 BPE 라이브러리 검색
- Python `transformers` 라이브러리 소스코드 분석 후 포팅

### 2️⃣ 추론 루프 (핵심 로직)

```kotlin
// 의사 코드
fun runInference(session: OrtSession, prompt: String): String {
    // 1. 프롬프트 토큰화
    val inputIds = tokenizer.encode(prompt)
    
    // 2. 초기 입력 텐서 생성
    var ortInputs = createInitialInputs(inputIds)
    
    // 3. 반복 생성
    val generatedIds = mutableListOf<Long>()
    for (i in 0 until MAX_LENGTH) {
        // 모델 실행
        val outputs = session.run(ortInputs)
        
        // 다음 토큰 결정
        val logits = outputs[0]
        val nextTokenId = argmax(logits)
        generatedIds.add(nextTokenId)
        
        // 종료 조건 확인
        if (nextTokenId == eosTokenId) break
        
        // 다음 입력 준비 (KV Cache 업데이트)
        ortInputs = updateInputs(nextTokenId, outputs)
    }
    
    // 4. 디코딩
    return tokenizer.decode(generatedIds)
}
```

### 3️⃣ KV Cache 관리

중요: `past_key_values`(입력) ↔ `present_key_values`(출력) 연결이 핵심입니다.

- 초기(t=0): 비어있는 텐서 `[1, 8, 0, 128]` 생성
- 반복(t>0): 이전 출력의 `present`를 다음 입력의 `past`로 사용

---

## 🐍 Python 레퍼런스 코드

전체 로직을 Kotlin으로 포팅하기 위한 기준 코드입니다.

```python
def create_prompt(instruction, input_text):
    return f"""<|user|>
{instruction}
{input_text}<|endofturn|>
<|assistant|>
판정: """

def run_inference(session, tokenizer, prompt):
    inputs = tokenizer(prompt, return_tensors="np")
    input_ids = inputs['input_ids']
    attention_mask = inputs['attention_mask']
    batch_size, seq_len = input_ids.shape
    position_ids = np.arange(seq_len, dtype=np.int64).reshape(batch_size, -1)
    
    ort_inputs = {
        'input_ids': input_ids,
        'attention_mask': attention_mask,
        'position_ids': position_ids
    }
    
    # KV Cache 초기화
    past_shape = (batch_size, 8, 0, 128)
    for i in range(24):
        ort_inputs[f'past_key_values.{i}.key'] = np.empty(past_shape, dtype=np.float32)
        ort_inputs[f'past_key_values.{i}.value'] = np.empty(past_shape, dtype=np.float32)
    
    generated_ids = input_ids.tolist()[0]
    
    for _ in range(150):
        ort_outs = session.run(None, ort_inputs)
        logits = ort_outs[0][0, -1, :]
        next_token_id = np.argmax(logits)
        generated_ids.append(int(next_token_id))
        
        if next_token_id == tokenizer.eos_token_id:
            break
        
        # 입력 업데이트
        ort_inputs['input_ids'] = np.array([[next_token_id]], dtype=np.int64)
        ort_inputs['position_ids'] = np.array([[seq_len]], dtype=np.int64)
        seq_len += 1
        ort_inputs['attention_mask'] = np.append(ort_inputs['attention_mask'], [[1]], axis=1)
        
        # KV Cache 업데이트
        for i in range(24):
            ort_inputs[f'past_key_values.{i}.key'] = ort_outs[i * 2 + 1]
            ort_inputs[f'past_key_values.{i}.value'] = ort_outs[i * 2 + 2]
    
    output_ids = generated_ids[len(inputs['input_ids'][0]):]
    return tokenizer.decode(output_ids, skip_special_tokens=True)
```

---

## ⚠️ 주의사항

1. 프롬프트 형식 엄수: `<|user|>`, `<|endofturn|>`, `<|assistant|>` 토큰과 개행 문자를 정확히 포함해야 합니다.
2. 메모리 관리: 모델 크기가 크므로 메모리 누수에 주의하세요.
3. 토큰 ID 일치: Python 토크나이저와 Kotlin 구현의 토큰 ID가 100% 일치해야 합니다.
4. KV Cache 형태: `past_key_values`의 Shape가 정확히 `[1, 8, past_len, 128]`이어야 합니다.
5. 성능 테스트: 저사양 기기에서 충분한 테스트가 필요합니다.

---

## 🧭 프로젝트 컨벤션 반영 (phishing.mdc)

- 의존성 방향: `ui → domain ← data` 유지. feature 간 직접 참조 금지.
- 토크나이저/ONNX 런타임 바인딩:
  - Android 시스템 연동 및 런타임 관리는 `platform/` 또는 `core/` 하위 전용 패키지에 배치 권장(예: `platform/onnx`).
  - Domain에는 추론 유스케이스 인터페이스만 노출. 구현체는 data/platform에 위치.
- ViewModel은 StateFlow(UDF) 기반으로 유스케이스를 호출하고, DesignSystem을 통해 UI 구성.
- 자산 경로 고정: `app/src/main/assets/models/float32` (다른 feature에서 하드코딩 경로 복제 금지, 상수로 중앙 관리 권장).

---

## 📮 문의

- AI/모델 관련: ML 팀 담당자에게 문의
- 앱 연동/안드로이드: Android 클라이언트 담당자에게 문의

# 피싱피싱 (PhishingPhishing)

> 음성 피싱(보이스피싱) 사기 피해를 예방하기 위한 모바일 애플리케이션 서비스

## 🚀 주요 기능

- 실시간 통화 내용 분석을 통한 피싱 의심 상황 감지

## 🛠️ 기술 스택

- **Frontend**: Android (Kotlin, Jetpack Compose)
- **Backend**: Java 21, Spring Boot 3
- **Database**: MySQL, MongoDB, Redis
- **DevOps**: Docker, Docker Compose, GitLab CI/CD

## 🏁 로컬 환경에서 시작하기

로컬 환경에서 Docker를 사용하여 전체 서비스를 실행할 수 있습니다.

### 1. 사전 준비

- [Docker](https://www.docker.com/get-started)가 설치되어 있어야 합니다.

### 2. 환경 변수 설정

프로젝트 루트 디렉토리에서 `.env.local.example` 파일을 복사하여 `.env` 파일을 생성합니다.

```bash
cp .env.local.example .env
```

생성된 `.env` 파일을 열어 아래 항목들의 `your_...` 부분을 실제 값으로 수정해야 합니다. 특히 카카오 로그인을 테스트하려면 실제 발급받은 키를 입력해야 합니다.

- `KAKAO_CLIENT_ID`
- `KAKAO_CLIENT_SECRET`
- 그 외 필요한 로컬 DB 접속 정보 등

일부 환경 변수(예: `JWT_SECRET_KEY`)는 Base64로 인코딩된 문자열이어야 합니다. `.env.local.example` 파일을 참조하여 형식에 맞게 입력해주세요.

### 3. 서비스 실행

아래 명령어를 실행하여 백엔드와 데이터베이스 등 모든 서비스를 시작합니다.

```bash
# --env-file 플래그로 .env 파일을 명시하거나,
# .env 파일 이름을 사용하는 경우 플래그 생략 가능
docker compose -f docker-compose.local.yml --env-file .env up --build -d
```

### 4. 서비스 종료

실행 중인 모든 서비스를 중지하고 컨테이너를 삭제하려면 아래 명령어를 사용합니다.

```bash
docker compose -f docker-compose.local.yml down
```

데이터까지 모두 삭제하려면 `-v` 옵션을 추가합니다.

```bash
docker compose -f docker-compose.local.yml down -v
```

## 📖 API 문서

백엔드 서비스가 실행되면, 아래 주소에서 Swagger API 문서를 확인할 수 있습니다.

- **Swagger UI**: [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html)

## 📂 디렉토리 구조

```
.
├── app/         # 안드로이드 애플리케이션 소스 코드
├── backend/     # Spring Boot 백엔드 API 서버 소스 코드
├── document/    # 프로젝트 관련 문서 (ERD, 기능 명세서 등)
└── infra/       # GitLab Runner 등 인프라 관련 설정
```
