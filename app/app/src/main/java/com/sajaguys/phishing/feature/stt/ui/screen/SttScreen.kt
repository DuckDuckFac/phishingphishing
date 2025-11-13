package com.sajaguys.phishing.feature.stt.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sajaguys.phishing.feature.stt.state.SttUiEvent
import com.sajaguys.phishing.feature.stt.state.SttUiState
import com.sajaguys.phishing.ui.theme.PhishingTheme

/**
 * STT 테스트 화면
 */
@Composable
fun SttScreen(
    viewModel: SttViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    
    SttScreenContent(
        state = state,
        onEvent = viewModel::onEvent
    )
}

@Composable
private fun SttScreenContent(
    state: SttUiState,
    onEvent: (SttUiEvent) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 타이틀
        Text(
            text = "STT 테스트",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(vertical = 16.dp)
        )
        
        // 모델 상태 표시
        ModelStatusCard(isLoaded = state.isModelLoaded)
        
        // 테스트 버튼
        Button(
            onClick = { onEvent(SttUiEvent.LoadTestAudio) },
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = if (state.isLoading) "처리 중..." else "테스트 음성 변환")
        }
        
        // 로딩 인디케이터 + 메모리 모니터링
        if (state.isLoading) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                CircularProgressIndicator()
                
                Text(
                    text = "처리 중...",
                    style = MaterialTheme.typography.bodyMedium
                )
                
                if (state.memoryUsedMB > 0) {
                    Text(
                        text = "메모리: ${String.format("%.1f", state.memoryUsedMB)}MB (피크: ${String.format("%.1f", state.memoryPeakMB)}MB)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        
        // 결과 카드
        if (state.transcribedText.isNotEmpty()) {
            ResultCard(
                text = state.transcribedText,
                processingTimeMs = state.processingTimeMs,
                memoryUsedMB = state.memoryUsedMB,
                memoryPeakMB = state.memoryPeakMB
            )
        }
        
        // 에러 메시지
        if (state.errorMessage != null) {
            ErrorCard(message = state.errorMessage)
        }
        
        // 결과 초기화 버튼
        if (state.transcribedText.isNotEmpty() || state.errorMessage != null) {
            OutlinedButton(
                onClick = { onEvent(SttUiEvent.ClearResult) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = "결과 초기화")
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // 안내 문구
        Text(
            text = """
                Whisper Small 모델(ggml-small-q5_1) 사용
                
                • normalized2.wav 파일로 테스트
                • 실기기: 약 30초-1분 소요
                • 에뮬레이터: 1-5분 소요
                • 메모리 사용량 실시간 모니터링
            """.trimIndent(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun ModelStatusCard(isLoaded: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isLoaded) 
                MaterialTheme.colorScheme.primaryContainer 
            else 
                MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "모델 상태:",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = if (isLoaded) "로드됨 ✓" else "미로드",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isLoaded) 
                    MaterialTheme.colorScheme.primary 
                else 
                    MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ResultCard(
    text: String, 
    processingTimeMs: Long,
    memoryUsedMB: Float,
    memoryPeakMB: Float
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "변환 결과",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge
            )
            
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            // 처리 시간
            Text(
                text = "처리 시간: ${processingTimeMs}ms (${String.format("%.1f", processingTimeMs / 1000f)}초)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            
            // 메모리 사용량
            Text(
                text = "메모리 사용: ${String.format("%.1f", memoryUsedMB)}MB (피크: ${String.format("%.1f", memoryPeakMB)}MB)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ErrorCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "오류",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SttScreenPreview() {
    PhishingTheme {
        SttScreenContent(
            state = SttUiState(
                isModelLoaded = true,
                transcribedText = "안녕하세요, 이것은 테스트 음성 변환 결과입니다.",
                processingTimeMs = 1234
            ),
            onEvent = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SttScreenLoadingPreview() {
    PhishingTheme {
        SttScreenContent(
            state = SttUiState(
                isLoading = true,
                isModelLoaded = true
            ),
            onEvent = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SttScreenErrorPreview() {
    PhishingTheme {
        SttScreenContent(
            state = SttUiState(
                isModelLoaded = false,
                errorMessage = "모델을 로드할 수 없습니다"
            ),
            onEvent = {}
        )
    }
}

