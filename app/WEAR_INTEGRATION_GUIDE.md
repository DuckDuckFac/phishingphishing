# Wear OS 통합 가이드

이 가이드는 보이스피싱 감지 앱과 Wear OS 워치 앱을 연동하는 방법을 설명합니다.

---

## 📋 구현 완료 항목

✅ **폰 모듈 (`:app`)**
- `Paths.kt` - 공통 경로 상수
- `WatchMessenger.kt` - 워치로 메시지 전송
- `WatchCommands.kt` - 경고/심박 명령 전송
- `HrReceiverService.kt` - 워치로부터 심박 데이터 수신

✅ **워치 모듈 (`:wear`)**
- `Paths.kt` - 공통 경로 상수
- `AlertListenerService.kt` - 폰 메시지 수신/진동/화면 오픈
- `AlertActivity.kt` - 보이스피싱 경고 화면 UI
- `HrController.kt` - 심박 연속 측정 및 폰 전송

---

## 🔧 추가 설정 필요 사항

### 1. 폰 모듈 AndroidManifest.xml

`app/app/src/main/AndroidManifest.xml`에 다음 서비스를 추가하세요:

```xml
<application>
    <!-- 기존 내용... -->
    
    <!-- 워치로부터 심박 데이터 수신 서비스 -->
    <service
        android:name=".wear.HrReceiverService"
        android:exported="true">
        <intent-filter>
            <action android:name="com.google.android.gms.wearable.MESSAGE_RECEIVED" />
            <data
                android:scheme="wear"
                android:host="*"
                android:pathPrefix="/hr" />
        </intent-filter>
    </service>
</application>
```

---

## 📱 통화 리스너와의 연동

### 통화 시작 시 - 워치 심박 측정 시작

통화 감지 리스너에서 다음과 같이 호출하세요:

```kotlin
import com.sajaguys.phishing.wear.WatchMessenger
import com.sajaguys.phishing.wear.startHrOnWear
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CallStateListener(private val context: Context) {
    
    private val watchMessenger = WatchMessenger(context)
    
    fun onCallStarted(phoneNumber: String) {
        val callStartTs = System.currentTimeMillis()
        
        // 워치에 심박 측정 시작 명령 전송
        CoroutineScope(Dispatchers.IO).launch {
            startHrOnWear(watchMessenger, callStartTs)
        }
    }
}
```

### 통화 종료 시 - 워치 심박 측정 중지

```kotlin
import com.sajaguys.phishing.wear.stopHrOnWear

fun onCallEnded() {
    // 워치에 심박 측정 중지 명령 전송
    CoroutineScope(Dispatchers.IO).launch {
        stopHrOnWear(watchMessenger)
    }
}
```

### 보이스피싱 의심 시 - 워치 경고 전송

```kotlin
import com.sajaguys.phishing.wear.notifyWearAlert

fun onPhishingDetected(riskLevel: String, reason: String) {
    // 워치에 경고 알림 전송
    CoroutineScope(Dispatchers.IO).launch {
        notifyWearAlert(
            watchMessenger,
            level = riskLevel,  // "HIGH", "MEDIUM", "LOW"
            reason = reason     // "금융기관 사칭 키워드 감지"
        )
    }
}
```

---

## 💓 실시간 심박 데이터 수신

### ViewModel에서 심박 데이터 구독

```kotlin
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.wear.HrReceiverService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class CallViewModel : ViewModel() {
    
    private val _heartRate = MutableStateFlow<Int?>(null)
    val heartRate: StateFlow<Int?> = _heartRate
    
    init {
        // 심박 데이터 수신 콜백 등록
        HrReceiverService.onHeartRateReceived = { bpm ->
            viewModelScope.launch {
                _heartRate.value = bpm
            }
        }
    }
    
    override fun onCleared() {
        super.onCleared()
        // 콜백 해제
        HrReceiverService.onHeartRateReceived = null
    }
}
```

### Composable에서 심박 데이터 표시

```kotlin
@Composable
fun CallScreen(viewModel: CallViewModel = viewModel()) {
    val heartRate by viewModel.heartRate.collectAsState()
    
    Column {
        Text("통화 중...")
        
        heartRate?.let { bpm ->
            Text(
                text = "심박수: $bpm BPM",
                style = MaterialTheme.typography.bodyLarge,
                color = when {
                    bpm > 100 -> Color.Red
                    bpm > 80 -> Color(0xFFF57C00)
                    else -> Color.Green
                }
            )
        }
    }
}
```

---

## 🧪 테스트 방법

### 1. 워치와 폰 페어링 확인

```bash
# ADB로 연결된 디바이스 확인
adb devices

# 워치 앱 설치
./gradlew :wear:installDebug

# 폰 앱 설치
./gradlew :app:installDeviceDebug
```

### 2. 연결 테스트

폰 앱에서 다음 코드로 연결 상태 확인:

```kotlin
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await

suspend fun checkWearConnection(context: Context): Boolean {
    val nodeClient = Wearable.getNodeClient(context)
    val nodes = nodeClient.connectedNodes.await()
    
    return nodes.isNotEmpty().also { connected ->
        Log.d("WearConnection", "Connected nodes: ${nodes.size}")
        nodes.forEach { node ->
            Log.d("WearConnection", "Node: ${node.displayName} (${node.id})")
        }
    }
}
```

### 3. 경고 전송 테스트

테스트용 버튼을 만들어서 수동으로 경고 전송:

```kotlin
Button(onClick = {
    CoroutineScope(Dispatchers.IO).launch {
        notifyWearAlert(
            watchMessenger,
            level = "HIGH",
            reason = "테스트 경고"
        )
    }
}) {
    Text("워치 경고 테스트")
}
```

---

## 🔐 권한 요청

### 워치 앱 권한 (런타임 요청 필요)

워치 앱 최초 실행 시 다음 권한을 요청하세요:

```kotlin
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect

@Composable
fun PermissionScreen() {
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val bodySensors = permissions[Manifest.permission.BODY_SENSORS] ?: false
        val activity = permissions[Manifest.permission.ACTIVITY_RECOGNITION] ?: false
        
        if (bodySensors && activity) {
            // 권한 승인됨
        } else {
            // 권한 거부됨
        }
    }
    
    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.BODY_SENSORS,
                Manifest.permission.ACTIVITY_RECOGNITION
            )
        )
    }
}
```

---

## 🔋 배터리 최적화

심박 측정은 배터리를 많이 소모하므로, **통화 중에만** 측정을 시작하고 **통화 종료 시 즉시 중지**하세요.

```kotlin
// ✅ 권장: 통화 시작 시에만 측정
onCallStarted() -> startHrOnWear()
onCallEnded() -> stopHrOnWear()

// ❌ 비권장: 앱 실행 내내 측정
// 배터리 소모가 심하고 워치 발열 발생
```

---

## 🐛 문제 해결

### 워치가 연결되지 않는 경우

1. **Wear OS 앱**에서 폰과 워치가 페어링되어 있는지 확인
2. 폰과 워치의 블루투스가 켜져 있는지 확인
3. 워치와 폰의 **Google Play Services** 버전이 최신인지 확인

### 메시지가 전송되지 않는 경우

1. `play-services-wearable` 의존성 버전 확인 (18.2.0 이상)
2. AndroidManifest.xml에 서비스가 올바르게 등록되었는지 확인
3. 워치 앱에서 `WearableListenerService`가 실행 중인지 확인

### 심박 측정이 시작되지 않는 경우

1. `BODY_SENSORS` 권한이 승인되었는지 확인
2. 워치가 심박 센서를 지원하는지 확인 (Galaxy Watch 4 이상 권장)
3. Health Services 버전 확인 (1.1.0-alpha05 이상 권장)

---

## 📚 참고 자료

- [Wearable Data Layer API](https://developer.android.com/training/wearables/data-layer)
- [Health Services API](https://developer.android.com/training/wearables/health-services)
- [Wear OS 개발 가이드](https://developer.android.com/wear)

---

## ✅ 다음 단계

1. **통화 리스너 연동**: 기존 통화 감지 로직에 `WatchMessenger` 연동
2. **UI 개선**: 폰 앱에 실시간 심박 그래프 추가
3. **알림 개선**: 워치 경고 화면에 애니메이션 추가
4. **로깅**: 심박 데이터를 DB에 저장하여 통화 기록과 함께 관리

---

작성일: 2025-11-07  
버전: 1.0

