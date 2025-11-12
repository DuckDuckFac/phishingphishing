package com.sajaguys.phishing.feature.test

import android.content.Context
import android.os.Environment
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.core.domain.usecase.StartRealtimeAnalysisUseCase
import com.sajaguys.phishing.core.domain.usecase.StopRealtimeAnalysisUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import dagger.hilt.android.qualifiers.ApplicationContext

/**
 * 테스트용 화면
 * 실시간 모니터링 동작 확인용
 */
@Composable
fun TestRealtimeRoute(
    viewModel: TestRealtimeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    
    TestRealtimeScreen(
        state = state,
        onTestWithFile = { filePath ->
            viewModel.testWithFile(filePath)
        },
        onTestLatestSnapshot = {
            viewModel.testWithLatestSnapshot()
        },
        onStop = { viewModel.stop() }
    )
}

@Composable
fun TestRealtimeScreen(
    state: TestState,
    onTestWithFile: (String) -> Unit,
    onTestLatestSnapshot: () -> Unit,
    onStop: () -> Unit
) {
    val context = LocalContext.current
    var inputPath by remember { mutableStateOf("/sdcard/Recordings/call.wav") }
    
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "🧪 실시간 모니터링 테스트",
                style = MaterialTheme.typography.headlineSmall
            )
            
            // 파일 경로 입력
            OutlinedTextField(
                value = inputPath,
                onValueChange = { inputPath = it },
                label = { Text("녹음 파일 경로") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            
            // 일반적인 녹음 경로들
            Text("일반적인 경로:", style = MaterialTheme.typography.labelSmall)
            listOf(
                "/sdcard/Recordings",
                "/sdcard/CallRecordings",
                "/sdcard/MIUI/sound_recorder/call_rec",
                "${context.getExternalFilesDir(null)}/test.wav"
            ).forEach { path ->
                TextButton(onClick = { inputPath = path }) {
                    Text(path, style = MaterialTheme.typography.bodySmall)
                }
            }
            
            Divider()
            
            Button(
                onClick = onTestLatestSnapshot,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isRunning
            ) {
                Text("마지막 통화 스냅샷으로 테스트")
            }

            Divider()
            
            // 컨트롤
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onTestWithFile(inputPath) },
                    modifier = Modifier.weight(1f),
                    enabled = !state.isRunning
                ) {
                    Text("시작")
                }
                
                Button(
                    onClick = onStop,
                    modifier = Modifier.weight(1f),
                    enabled = state.isRunning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("중지")
                }
            }
            
            Divider()
            
            // 상태 표시
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (state.isRunning) 
                        MaterialTheme.colorScheme.primaryContainer 
                    else 
                        MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "상태: ${if (state.isRunning) "✅ 실행 중" else "⏸️ 대기"}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    if (state.isRunning) {
                        Text("세그먼트: ${state.segmentCount}")
                        Text("누적 텍스트 길이: ${state.accumulatedTextLength}")
                        Text("위험도: ${(state.riskScore * 100).toInt()}%")
                    }
                }
            }
            
            // 로그
            if (state.logs.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "📋 로그 (최근 20개)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        
                        state.logs.takeLast(20).forEach { log ->
                            Text(
                                log,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            
            // 텍스트 결과
            if (state.accumulatedText.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "💬 인식된 텍스트",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            state.accumulatedText,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            
            // 에러
            state.error?.let { error ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        "❌ $error",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

data class TestState(
    val isRunning: Boolean = false,
    val segmentCount: Int = 0,
    val accumulatedTextLength: Int = 0,
    val accumulatedText: String = "",
    val riskScore: Float = 0f,
    val logs: List<String> = emptyList(),
    val error: String? = null
)

@HiltViewModel
class TestRealtimeViewModel @Inject constructor(
    private val startRealtimeAnalysis: StartRealtimeAnalysisUseCase,
    private val stopRealtimeAnalysis: StopRealtimeAnalysisUseCase,
    @ApplicationContext private val context: Context
) : ViewModel() {
    
    private val _state = MutableStateFlow(TestState())
    val state = _state.asStateFlow()
    
    fun testWithFile(filePath: String) {
        viewModelScope.launch {
            try {
                addLog("파일 확인: $filePath")
                
                val file = File(filePath)
                if (!file.exists()) {
                    _state.value = _state.value.copy(
                        error = "파일이 존재하지 않습니다: $filePath"
                    )
                    addLog("❌ 파일 없음")
                    return@launch
                }
                
                addLog("✅ 파일 존재 (${file.length()} bytes)")
                startAnalysis(file)
                    
            } catch (e: Exception) {
                addLog("❌ 예외 발생: ${e.message}")
                _state.value = _state.value.copy(
                    isRunning = false,
                    error = e.message
                )
            }
        }
    }

    fun testWithLatestSnapshot() {
        viewModelScope.launch {
            try {
                val liveDir = File(context.getExternalFilesDir(null), "call_recordings/live")
                if (!liveDir.exists()) {
                    val message = "스냅샷 폴더가 없습니다: ${liveDir.absolutePath}"
                    addLog("❌ $message")
                    _state.value = _state.value.copy(error = message)
                    return@launch
                }

                val latest = liveDir.listFiles { file ->
                    file.isFile && (file.extension.equals("m4a", ignoreCase = true) || file.extension.equals("wav", ignoreCase = true))
                }?.maxByOrNull { it.lastModified() }

                if (latest == null) {
                    val message = "스냅샷 파일을 찾지 못했습니다."
                    addLog("❌ $message")
                    _state.value = _state.value.copy(error = message)
                    return@launch
                }

                addLog("마지막 스냅샷 선택: ${latest.name} (${latest.length()} bytes)")
                startAnalysis(latest)
            } catch (e: Exception) {
                addLog("❌ 예외 발생: ${e.message}")
                _state.value = _state.value.copy(
                    isRunning = false,
                    error = e.message
                )
            }
        }
    }
    
    fun stop() {
        viewModelScope.launch {
            try {
                addLog("중지 요청...")
                stopRealtimeAnalysis()
                _state.value = _state.value.copy(isRunning = false)
                addLog("✅ 중지 완료")
            } catch (e: Exception) {
                addLog("❌ 중지 실패: ${e.message}")
            }
        }
    }
    
    private fun addLog(message: String) {
        val timestamp = System.currentTimeMillis()
        val log = "[${timestamp % 100000}] $message"
        _state.value = _state.value.copy(
            logs = _state.value.logs + log
        )
    }

    private suspend fun startAnalysis(file: File) {
        addLog("분석 시작...")

        _state.value = _state.value.copy(
            isRunning = true,
            error = null
        )

        val callId = "test_${System.currentTimeMillis()}"

        startRealtimeAnalysis(file, callId)
            .collect { result ->
                result.onSuccess { analysisResult ->
                    addLog("✅ 세그먼트 #${analysisResult.segmentCount} 처리 완료")
                    addLog("  └ 텍스트: ${analysisResult.latestSegmentText.take(30)}...")
                    addLog("  └ 위험도: ${(analysisResult.currentRiskScore * 100).toInt()}%")
                    
                    _state.value = _state.value.copy(
                        segmentCount = analysisResult.segmentCount,
                        accumulatedTextLength = analysisResult.accumulatedText.length,
                        accumulatedText = analysisResult.accumulatedText,
                        riskScore = analysisResult.currentRiskScore
                    )
                }
                
                result.onFailure { error ->
                    addLog("❌ 오류: ${error.message}")
                    _state.value = _state.value.copy(
                        error = error.message
                    )
                }
            }
    }
}

