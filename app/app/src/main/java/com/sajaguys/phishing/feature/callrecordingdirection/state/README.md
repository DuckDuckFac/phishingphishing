# 📦 Call Recording Direction State

## State 구조

### 📄 UiState.kt
화면의 **현재 상태**를 담는 데이터 클래스

```kotlin
data class CallRecordingDirectionUiState(
    val currentStep: Int = 1,        // 현재 단계 (1~4)
    val showIntroScreen: Boolean = true,
    val canProceed: Boolean = true   // 다음 단계 진행 가능 여부
)
```

### 🎯 UiEvent.kt
**사용자의 액션** (버튼 클릭, 입력 등)

```kotlin
sealed class CallRecordingDirectionUiEvent {
    object NextClicked : CallRecordingDirectionUiEvent()  // "다음" 버튼 클릭
    object BackClicked : CallRecordingDirectionUiEvent() // 뒤로 가기
    object ProceedToNextStep : CallRecordingDirectionUiEvent()
    object CompleteSetup : CallRecordingDirectionUiEvent()
}
```

### ✨ UiEffect.kt
**일회성 효과** (토스트, 다이얼로그, 네비게이션)

```kotlin
sealed class CallRecordingDirectionUiEffect {
    data class ShowError(val message: String) : CallRecordingDirectionUiEffect()
    data class ShowSuccess(val message: String) : CallRecordingDirectionUiEffect()
    object NavigateToHome : CallRecordingDirectionUiEffect()
    object NavigateToNextStep : CallRecordingDirectionUiEffect()
}
```

---

## 🎯 State에 들어가는 내용 정리

### ✅ 넣어야 할 것들:

1. **화면 상태**
   - 현재 단계 (currentStep)
   - 표시 여부 (showIntroScreen)

2. **사용자 입력 데이터**
   - 선택한 옵션들
   - 입력한 값들

3. **로딩/에러 상태**
   - 로딩 중 여부
   - 에러 메시지

### ❌ 넣지 말아야 할 것들:

1. **네비게이션 정보** → UiEffect에 넣기
2. **함수 로직** → ViewModel에 넣기
3. **UI 컴포넌트** → Screen에 넣기

---

## 📝 사용 예시

### ViewModel에서 사용
```kotlin
@HiltViewModel
class CallRecordingDirectionViewModel @Inject constructor() : ViewModel() {
    private val _state = MutableStateFlow(CallRecordingDirectionUiState.initial())
    val state = _state.asStateFlow()
    
    private val _effect = Channel<CallRecordingDirectionUiEffect>()
    val effect = _effect.receiveAsFlow()
    
    fun onEvent(event: CallRecordingDirectionUiEvent) {
        when (event) {
            is CallRecordingDirectionUiEvent.NextClicked -> {
                _state.update { it.copy(currentStep = it.currentStep + 1) }
            }
            // ...
        }
    }
}
```

### Screen에서 사용
```kotlin
@Composable
fun MyScreen(viewModel: CallRecordingDirectionViewModel) {
    val state by viewModel.state.collectAsState()
    val effect by viewModel.effect.collectAsState()
    
    LaunchedEffect(effect) {
        when (effect) {
            is CallRecordingDirectionUiEffect.NavigateToNextStep -> {
                // 다음 화면으로 이동
            }
            // ...
        }
    }
}
```

