# 🧭 Jetpack Compose 프로젝트 컨벤션

## 1️⃣ Core 계층 규칙

### 1-1. core:data & core:domain 규칙

#### 📦 DTO 정의 위치

**경로** → `core/data/remote/dto`

- DTO는 data 내부 구현으로 간주
- domain/UI에서 직접 참조 금지
- `internal` 키워드로 가시성 제한

**예시:**

```kotlin
// file: core/data/remote/dto/UserDto.kt
internal data class UserDto(val id: Long, val name: String)
```

#### 🔁 Mapper 규칙

**기본 원칙**
- 단방향 매핑(DTO → Domain)
- Domain → DTO 변환은 data 내부에서만 수행 (RequestDto)
- UI는 Domain 객체를 직접 수정하지 않음

```kotlin
fun UserDto.toDomain() = User(id, name)
fun UpdateUserCommand.toRequestDto() = UpdateUserRequestDto(name)
```

#### ⚙ 의존성 방향

```
ui → domain ← data
```

> data → domain 단방향, 역참조 금지

---

## 2️⃣ 네비게이션 규칙 (Compose Navigation)

### a) 인자 전달

- **단순 값(id, slug)** → 경로 파라미터
- **복잡 객체** → JSON 직렬화 + SavedStateHandle

**권장 라이브러리** → `kotlinx.serialization`

```kotlin
@Serializable
data class PostFilter(val category: String)

val json = Json.encodeToString(PostFilter("news"))
navController.currentBackStackEntry?.savedStateHandle?.set("filter", json)
```

### b) 모듈 경계

- feature 간 직접 참조 금지
- `core:navigation` 모듈에 Routes/Args 상수 중앙화
- 또는 app 모듈에서만 연결 관리

```kotlin
object Routes {
    const val HOME = "home"
    const val DETAIL = "detail/{id}"
    fun detail(id: Long) = "detail/$id"
}
```

---

## 3️⃣ Feature 폴더 구조 및 규칙

```
feature/[Name]/
├── ui/
│   ├── screen/          # Route, Screen, Content
│   ├── component/        # 도메인 전용 UI (재사용 금지)
│   └── preview/
├── state/
│   ├── UiState.kt
│   ├── UiEvent.kt
│   └── UiEffect.kt
├── di/                   # ViewModel 전용 DI (선택)
└── nav/                  # (선택)
```

### 규칙

- **ui/component** → 도메인 전용 컴포넌트, 다른 feature에서 재사용 금지
- 내부적으로는 `core:designsystem` 컴포넌트만 사용 가능

```kotlin
@Composable
fun LoginFormCard() {
    DsCard { /* 로그인 전용 필드 */ }
}
```

---

## 4️⃣ Hilt DI 배치 기준

| 대상 | 선언 위치 | 이유 |
|------|-----------|------|
| Network, Json | `core:network` | 전역 싱글턴 관리 |
| Repository 구현체 | `core:data` | 구현 응집 |
| UseCase | `core:domain` | 도메인 계층 관리 |
| ViewModel 바인딩 | `feature/di` | 화면 전용 주입 |

**예시:**

```kotlin
@Module
@InstallIn(ViewModelComponent::class)
object AuthModule {
    @Provides
    fun provideAuthId(savedStateHandle: SavedStateHandle): Long =
        savedStateHandle.get<Long>("authId") ?: -1L
}
```

> 💡 **feature/di는 Optional**  
> ViewModel 스코프 주입(특정 ID, SavedStateHandle 기반)일 때만 생성

---

## 5️⃣ UI 상태 관리 (UDF 패턴)

- **ViewModel** = SSOT(StateFlow)
- **단발 효과**는 UiEffect(Channel/SharedFlow)
- **화면 진입 시** 'LaunchedEffect(Unit)'으로 초기 로드

```kotlin
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repo: PostRepository
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state = _state.asStateFlow()
}
```

---

## 6️⃣ 디자인 시스템 규칙

### 관리 위치

- **경로** → `core:designsystem/theme`
- **관리 항목** → ColorScheme / Typography / Shapes / Spacing
- **공용 컴포넌트** → `core:designsystem/component`

```kotlin
object Spacing {
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
}
```

> 🎨 **Feature 컴포넌트는 DesignSystem 조합만 가능**  
> 직접 색상·폰트·패딩 하드코딩 금지

---

## 7️⃣ 품질 및 성능 관리

### 정적 분석
- ktlint + detekt + Spotless

### 테스트
- JUnit5 + MockK + Turbine + Compose UI Test

### 접근성
- `contentDescription` / `semantics` 필수

### 성능 최적화

- `@Stable`, `@Immutable`
- `remember`, `derivedStateOf`
- Lazy list key 지정
- Recomposition 최소화

---

## 8️⃣ 리뷰 체크리스트 (PR)

- [ ] Route / Screen / Content 3단 분리
- [ ] ViewModel = StateFlow 기반 (UDF)
- [ ] DTO → Domain 단방향 매핑
- [ ] 네비게이션 인자 일원화
- [ ] 디자인 토큰 하드코딩 없음
- [ ] 다른 feature 컴포넌트 직접 참조 ❌
- [ ] ktlint / detekt 통과
- [ ] Preview 최소 1개 이상 (Light / Dark)
