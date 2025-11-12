# 프론트엔드 (APK 다운로드 페이지) 배포 가이드

## 개요

이 디렉토리는 안드로이드 APK 다운로드를 위한 정적 웹 페이지를 포함합니다. 도메인의 메인 경로(`/`)로 접근하면 사용자는 최신 APK를 다운로드할 수 있습니다.

## 구조

```
infra/frontend/
├── public/                    # 정적 파일 디렉토리
│   ├── index.html            # 메인 페이지
│   ├── styles.css            # 스타일시트
│   ├── app.js                # JavaScript (QR 코드 생성 등)
│   ├── version-info.json     # 버전 정보 (CI/CD에서 자동 생성)
│   └── app.apk               # 안드로이드 APK (CI/CD에서 자동 생성)
└── README.md                 # 이 문서
```

## 기능

- **APK 다운로드**: 최신 버전의 안드로이드 APK 다운로드
- **QR 코드**: 모바일에서 쉽게 다운로드할 수 있는 QR 코드 제공
- **버전 정보**: 앱 버전, 빌드 날짜, 커밋 SHA 표시
- **변경사항**: 최신 업데이트 내용 표시
- **설치 가이드**: APK 설치 방법 안내

## CI/CD 파이프라인

### 빌드 단계 (build-android)

`main` 브랜치에 푸시될 때 자동으로 실행됩니다:

1. **안드로이드 APK 빌드**
   - Gradle을 사용하여 Release APK 빌드
   - `app/app/build/outputs/apk/release/app-release.apk` 생성

2. **버전 정보 생성**
   - Gradle에서 버전 정보 추출
   - `version-info.json` 파일 생성
   - 빌드 날짜, 커밋 SHA, 변경사항 포함

3. **Artifact 저장**
   - APK와 version-info.json을 GitLab artifact로 저장
   - 30일간 보관

### 배포 단계 (deploy-frontend)

빌드가 완료된 후 자동으로 실행됩니다:

1. **서버에 파일 전송**
   - rsync를 사용하여 `public/` 디렉토리를 서버에 동기화
   - 경로: `${DEPLOY_PATH}/infra/frontend/public/`

2. **Caddy가 자동으로 서빙**
   - Caddy 컨테이너가 `/srv/frontend` 경로에서 파일 읽기
   - 도메인 루트 경로(`/`)로 접근 가능

## 로컬 개발

### 로컬에서 웹 페이지 테스트

```bash
# 간단한 HTTP 서버 실행
cd infra/frontend/public
python3 -m http.server 8000

# 브라우저에서 http://localhost:8000 접속
```

### 버전 정보 샘플 생성

`version-info.json` 파일을 수동으로 편집하여 테스트할 수 있습니다:

```json
{
  "versionName": "1.0",
  "versionCode": 1,
  "buildDate": "2024-11-10T00:00:00Z",
  "commitSha": "abc123def456",
  "changelog": [
    {
      "type": "feature",
      "message": "새로운 기능 추가"
    },
    {
      "type": "fix",
      "message": "버그 수정"
    },
    {
      "type": "improvement",
      "message": "성능 개선"
    }
  ]
}
```

## Caddy 설정

`infra/caddy/Caddyfile`:

```caddyfile
k13b104.p.ssafy.io {
    # ... 다른 핸들러 ...

    handle {
        root * /srv/frontend
        file_server
        try_files {path} /index.html
    }
}
```

`infra/caddy/docker-compose.yml`:

```yaml
services:
  caddy:
    # ...
    volumes:
      - ./Caddyfile:/etc/caddy/Caddyfile
      - caddy_data:/data
      - caddy_config:/config
      - ../frontend/public:/srv/frontend:ro  # 읽기 전용으로 마운트
```

## 변경사항 커스터마이징

### 스타일 변경

`public/styles.css` 파일에서 CSS 변수를 수정하여 테마를 변경할 수 있습니다:

```css
:root {
    --primary-color: #2563eb;
    --primary-hover: #1d4ed8;
    /* ... */
}
```

### 변경사항 자동 생성

현재는 CI/CD 파이프라인에서 기본 메시지를 사용합니다. Git 커밋 메시지나 변경사항을 자동으로 파싱하려면 `.gitlab-ci.yml`의 `build-android` job을 수정하세요.

예시:
```bash
# Git 커밋 메시지에서 변경사항 추출
git log --pretty=format:"%s" -n 5 | jq -R -s 'split("\n") | map({type: "feature", message: .})'
```

## 수동 배포

필요한 경우 수동으로 배포할 수 있습니다:

```bash
# 서버에 SSH 접속
ssh ${SSH_USER}@${SSH_HOST}

# 프로젝트 디렉토리로 이동
cd ${DEPLOY_PATH}/infra/frontend/public/

# APK 파일 복사
cp /path/to/app.apk ./app.apk

# version-info.json 업데이트
nano version-info.json

# Caddy가 자동으로 변경사항을 감지하여 서빙
```

## 문제 해결

### APK 다운로드가 되지 않을 때

1. **파일 권한 확인**
   ```bash
   ls -la infra/frontend/public/app.apk
   # 읽기 권한이 있는지 확인
   ```

2. **Caddy 로그 확인**
   ```bash
   docker logs caddy
   ```

3. **Caddy 설정 재로드**
   ```bash
   curl -X POST "http://localhost:2019/load" \
     -H "Content-Type: text/caddyfile" \
     --data-binary @infra/caddy/Caddyfile
   ```

### QR 코드가 표시되지 않을 때

- 브라우저 콘솔에서 JavaScript 오류 확인
- qrcode.js 라이브러리 CDN 로드 확인

### 버전 정보가 업데이트되지 않을 때

- `version-info.json` 파일이 서버에 올바르게 배포되었는지 확인
- 브라우저 캐시를 지우고 다시 시도

## 보안 고려사항

- APK 파일은 HTTPS를 통해 제공되어야 합니다 (Caddy가 자동 처리)
- 정적 파일은 읽기 전용(`:ro`)으로 마운트됩니다
- APK는 release 빌드로 서명되어야 합니다 (서명 설정은 `app/app/build.gradle.kts` 참조)

## 추가 개선 사항

- [ ] Git 커밋 메시지에서 자동으로 변경사항 파싱
- [ ] 여러 버전의 APK 보관 및 제공
- [ ] 다운로드 통계 추적
- [ ] 사용자 피드백 폼 추가
- [ ] 앱 스크린샷 갤러리 추가