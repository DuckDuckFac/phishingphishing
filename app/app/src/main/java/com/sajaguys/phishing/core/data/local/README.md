# RoomDB 통화 기록 저장 가이드

## 📋 개요

RoomDB를 사용하여 통화 분석 결과를 로컬 데이터베이스에 저장하고 조회할 수 있습니다.

## 🗂️ 데이터베이스 구조

### CallRecordEntity (통화 기록 테이블)

| 필드명 | 타입 | 설명 |
|--------|------|------|
| id | Long | 기본 키 (자동 생성) |
| phoneNumber | String | 전화번호 |
| callDate | String | 통화 날짜 (yyyy-MM-dd) |
| callTime | String | 통화 시간 (HH:mm:ss) |
| analysisReason | String | 분석 사유 (피싱 탐지 이유) |
| sttText | String | STT 텍스트 |
| createdAt | Long | 생성 시간 (타임스탬프) |
| isPhishing | Boolean | 피싱 여부 |
| confidence | Float | 신뢰도 (0.0 ~ 1.0) |
| riskLevel | String | 위험도 (SAFE, LOW, MEDIUM, HIGH, CRITICAL) |

## 🚀 사용 방법

### 1. 자동 저장 (권장)

통화 분석 결과는 `CallAnalyzer`에서 통화 종료 시 자동으로 데이터베이스에 저장됩니다.

```kotlin
// CallAnalyzer는 자동으로 주입되며, 
// stopAnalysis() 호출 시 마지막 분석 결과를 데이터베이스에 자동 저장
callAnalyzer.stopAnalysis()
```

### 2. 수동 저장

UseCase를 사용하여 직접 저장할 수도 있습니다.

```kotlin
@HiltViewModel
class MyViewModel @Inject constructor(
    private val saveCallRecordUseCase: SaveCallRecordUseCase
) : ViewModel() {

    fun saveCallRecord(result: CallAnalysisResult) {
        viewModelScope.launch {
            saveCallRecordUseCase(result)
                .onSuccess { recordId ->
                    Log.d("MyViewModel", "저장 완료: ID=$recordId")
                }
                .onFailure { error ->
                    Log.e("MyViewModel", "저장 실패", error)
                }
        }
    }
}
```

### 3. 통화 기록 조회

```kotlin
@HiltViewModel
class CallHistoryViewModel @Inject constructor(
    private val getCallRecordsUseCase: GetCallRecordsUseCase
) : ViewModel() {

    // 모든 통화 기록 조회 (Flow로 실시간 업데이트)
    val allCallRecords: StateFlow<List<CallRecordEntity>> = 
        getCallRecordsUseCase.getAllCallRecords()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    // 피싱 의심 통화만 조회
    val phishingCallRecords: StateFlow<List<CallRecordEntity>> = 
        getCallRecordsUseCase.getPhishingCallRecords()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    // 특정 전화번호의 통화 기록 조회
    fun getCallsByPhoneNumber(phoneNumber: String): Flow<List<CallRecordEntity>> {
        return getCallRecordsUseCase.getCallRecordsByPhoneNumber(phoneNumber)
    }

    // 특정 날짜의 통화 기록 조회
    fun getCallsByDate(date: String): Flow<List<CallRecordEntity>> {
        return getCallRecordsUseCase.getCallRecordsByDate(date)
    }
}
```

### 4. Compose UI에서 사용

```kotlin
@Composable
fun CallHistoryScreen(viewModel: CallHistoryViewModel = hiltViewModel()) {
    val callRecords by viewModel.allCallRecords.collectAsState()
    
    LazyColumn {
        items(callRecords) { record ->
            CallRecordItem(record)
        }
    }
}

@Composable
fun CallRecordItem(record: CallRecordEntity) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "📞 ${record.phoneNumber}",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "📅 ${record.callDate} ${record.callTime}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = if (record.isPhishing) "⛔ 피싱 의심" else "✅ 안전",
                style = MaterialTheme.typography.bodyMedium,
                color = if (record.isPhishing) Color.Red else Color.Green
            )
            Text(
                text = "💬 ${record.sttText.take(50)}...",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "📝 ${record.analysisReason}",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
```

### 5. Repository 직접 사용

고급 사용자를 위한 Repository 직접 사용 방법:

```kotlin
@HiltViewModel
class AdvancedViewModel @Inject constructor(
    private val callRecordRepository: CallRecordRepository
) : ViewModel() {

    // 통화 기록 수 조회
    suspend fun getRecordCount(): Int {
        return callRecordRepository.getCallRecordCount()
    }

    // 피싱 의심 통화 수 조회
    suspend fun getPhishingCount(): Int {
        return callRecordRepository.getPhishingCallRecordCount()
    }

    // 특정 레코드 삭제
    suspend fun deleteRecord(id: Long) {
        callRecordRepository.deleteCallRecordById(id)
    }

    // 모든 기록 삭제
    suspend fun clearAllRecords() {
        callRecordRepository.deleteAllCallRecords()
    }
}
```

## 🔄 데이터베이스 마이그레이션

현재 데이터베이스는 버전 2이며, `fallbackToDestructiveMigration()`을 사용하여 
버전 업그레이드 시 기존 데이터를 삭제하고 새로 생성합니다.

프로덕션에서 데이터 유지가 필요한 경우, 마이그레이션 전략을 추가해야 합니다:

```kotlin
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS call_records (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                phoneNumber TEXT NOT NULL,
                callDate TEXT NOT NULL,
                callTime TEXT NOT NULL,
                analysisReason TEXT NOT NULL,
                sttText TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                isPhishing INTEGER NOT NULL,
                confidence REAL NOT NULL,
                riskLevel TEXT NOT NULL
            )
        """.trimIndent())
    }
}

// AppDatabase.kt에서 사용
Room.databaseBuilder(context, AppDatabase::class.java, "phishing_database")
    .addMigrations(MIGRATION_1_2)
    .build()
```

## 📊 통계 및 분석 예제

```kotlin
@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val callRecordRepository: CallRecordRepository
) : ViewModel() {

    val statistics = flow {
        val totalCalls = callRecordRepository.getCallRecordCount()
        val phishingCalls = callRecordRepository.getPhishingCallRecordCount()
        val phishingRate = if (totalCalls > 0) {
            (phishingCalls.toFloat() / totalCalls.toFloat()) * 100
        } else 0f
        
        emit(CallStatistics(
            totalCalls = totalCalls,
            phishingCalls = phishingCalls,
            normalCalls = totalCalls - phishingCalls,
            phishingRate = phishingRate
        ))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CallStatistics()
    )
}

data class CallStatistics(
    val totalCalls: Int = 0,
    val phishingCalls: Int = 0,
    val normalCalls: Int = 0,
    val phishingRate: Float = 0f
)
```

## 🔍 검색 및 필터링

```kotlin
// DAO에 커스텀 쿼리 추가 예제
@Query("""
    SELECT * FROM call_records 
    WHERE sttText LIKE '%' || :keyword || '%' 
    ORDER BY createdAt DESC
""")
fun searchCallRecords(keyword: String): Flow<List<CallRecordEntity>>

@Query("""
    SELECT * FROM call_records 
    WHERE confidence >= :minConfidence 
    AND isPhishing = 1 
    ORDER BY confidence DESC
""")
fun getHighConfidencePhishingCalls(minConfidence: Float): Flow<List<CallRecordEntity>>
```

## 🎯 Best Practices

1. **Flow 사용**: UI에서 실시간 데이터 업데이트를 위해 Flow를 사용하세요.
2. **ViewModel에서 수집**: StateFlow로 변환하여 Compose에서 안전하게 사용하세요.
3. **백그라운드 스레드**: Repository 메서드는 suspend 함수이므로 코루틴에서 호출하세요.
4. **에러 처리**: 데이터베이스 작업은 try-catch로 예외를 처리하세요.
5. **자동 저장 활용**: CallAnalyzer의 자동 저장 기능을 우선 사용하세요.

## 📝 주의사항

- 데이터베이스는 앱 내부 저장소에 저장되며, 앱 삭제 시 함께 삭제됩니다.
- 대용량 STT 텍스트는 성능에 영향을 줄 수 있으므로 필요시 페이징을 고려하세요.
- 백업/복원 기능이 필요한 경우 별도로 구현해야 합니다.

