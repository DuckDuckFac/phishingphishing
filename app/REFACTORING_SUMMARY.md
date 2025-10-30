# MainActivity 리팩토링 완료 요약

## 📋 작업 개요
MainActivity에 집중되어 있던 모든 로직을 책임별로 분리하여, 향후 main 수정 없이 feature 단위로 개발할 수 있는 구조로 개선했습니다.

## 🎯 목표 달성
✅ MainActivity는 이제 "배선(Composition Root)"만 담당  
✅ 로그인, 알림, 전화상태, 카카오 초기화 로직 모두 분리  
✅ 각 feature는 독립적으로 개발 가능  

## 📁 새로운 폴더 구조

```
app/
├─ MainActivity.kt              # 배선만 (38줄)
└─ app/
   └─ navigation/
      └─ AppNavHost.kt         # Navigation 설정

platform/                      # Android OS 의존 로직
├─ notification/
│  ├─ NotificationChannelProvider.kt
│  └─ AppNotificationManager.kt
├─ call/
│  ├─ CallStateObserver.kt
│  └─ CallStateObserverImpl.kt
└─ startup/
   ├─ KakaoInitializer.kt      # App Startup
   └─ NotificationsInitializer.kt

core/
├─ session/
│  ├─ SessionState.kt
│  ├─ SessionManager.kt
│  ├─ SessionManagerModule.kt
│  ├─ rememberSessionState.kt
│  └─ viewmodel/
│     └─ SessionViewModel.kt
├─ network/
│  └─ NetworkModule.kt
└─ ...

feature/
├─ auth/                       # 로그인 기능
│  ├─ ui/screen/
│  │  ├─ LoginScreen.kt
│  │  └─ LoginRoute.kt
│  └─ ui/viewmodel/
│     └─ LoginViewModel.kt
├─ home/                       # 로그인 후 홈
│  ├─ ui/screen/
│  │  └─ HomeScreen.kt
│  └─ ui/viewmodel/
│     └─ HomeViewModel.kt
└─ common/                     # 공통 화면
   └─ ui/screen/
      └─ WelcomeScreen.kt
```

## 🔧 주요 변경사항

### 1. MainActivity 간소화
**이전:** 423줄 - 모든 로직 포함  
**이후:** 38줄 - 배선만

```kotlin
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        setContent {
            PhishingTheme {
                AppNavHost()  // NavHost만 호출
            }
        }
    }
}
```

### 2. Platform 레이어 생성
- **KakaoInitializer**: 앱 시작 시 카카오 SDK 초기화
- **NotificationsInitializer**: 알림 채널 생성
- **CallStateObserver**: 전화 상태 감시 (API 31+/31- 호환)
- **AppNotificationManager**: Ongoing notification 관리

### 3. Core:Session 레이어
- **SessionManager**: 로그인 세션 상태 관리
- **TokenManager**: Hilt로 주입
- **rememberSessionState()**: Compose에서 세션 관찰

### 4. Feature 분리
- **LoginRoute**: 카카오 로그인 처리
- **HomeScreen**: 로그인 후 화면
- **WelcomeScreen**: 시작 화면

### 5. Navigation 설정
**AppNavHost**에서 모든 화면 경로 관리:
- `welcome` → 시작 화면
- `login` → 로그인
- `home` → 로그인 후 홈
- `recording-intro` → 녹음 설정
- `phishing-test` → 피싱 탐지 테스트

## 🔄 Hilt DI 구조

### NetworkModule.kt
- OkHttpClient, Retrofit, AuthApiService, AuthRepository 제공

### SessionManagerModule.kt
- SessionManager 인터페이스 바인딩

### PhishingModule.kt (기존)
- Room Database, ML 모델, Repository들 제공

## 📝 AndroidManifest 업데이트
```xml
<!-- App Startup: 초기화 로직 -->
<provider android:name="androidx.startup.InitializationProvider">
    <meta-data android:name="...KakaoInitializer" />
    <meta-data android:name="...NotificationsInitializer" />
</provider>
```

## 🚀 빌드 설정 변경
- **Kapt → KSP**: Kotlin 2.0+ 호환
- **androidx.startup 추가**: App Startup 라이브러리

## ✅ 체크리스트
- [x] MainActivity에서 권한/알림/전화/카카오 로직 제거
- [x] Platform 모듈 생성 (notification, call, startup)
- [x] Core:session 레이어 추가
- [x] Feature:auth 생성 (LoginViewModel, LoginScreen)
- [x] Feature:home 생성
- [x] Feature:common 생성 (WelcomeScreen)
- [x] AppNavHost 생성 (Navigation)
- [x] AndroidManifest 업데이트 (InitializationProvider)
- [x] Kapt → KSP 전환
- [x] Hilt 모듈 설정

## 💡 다음 단계
1. **권한 요청**: 각 feature에서 `rememberLauncherForActivityResult` 사용
2. **테스트**: 각 화면 독립적으로 테스트 가능
3. **확장**: 새로운 feature 추가 시 main 수정 불필요

## 🎉 결과
이제 각 feature는 독립적으로 개발 가능하며, main은 Navigation 배선만 담당합니다.  
팀 전원이 main을 건드리지 않고도 협업할 수 있는 구조가 완성되었습니다!

