package com.sajaguys.phishing.feature.realtime.ui.screen

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sajaguys.phishing.feature.realtime.state.RealtimeMonitoringUiEffect
import com.sajaguys.phishing.feature.realtime.state.RealtimeMonitoringUiEvent
import com.sajaguys.phishing.feature.realtime.viewmodel.RealtimeMonitoringViewModel
import java.io.File

/**
 * 실시간 모니터링 화면 Route
 */
@Composable
fun RealtimeMonitoringRoute(
    viewModel: RealtimeMonitoringViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    
    // UI Effect 처리
    LaunchedEffect(Unit) {
        viewModel.uiEffect.collect { effect ->
            when (effect) {
                is RealtimeMonitoringUiEffect.ShowError -> {
                    Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
                }
                is RealtimeMonitoringUiEffect.ShowSuccess -> {
                    Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
                }
                is RealtimeMonitoringUiEffect.ShowPhishingAlert -> {
                    Toast.makeText(
                        context,
                        "⚠️ 피싱 위험 감지! 위험도: ${(effect.riskScore * 100).toInt()}%",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
    
    RealtimeMonitoringScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent
    )
}

/**
 * 실시간 모니터링 화면
 */
@Composable
fun RealtimeMonitoringScreen(
    uiState: com.sajaguys.phishing.feature.realtime.state.RealtimeMonitoringUiState,
    onEvent: (RealtimeMonitoringUiEvent) -> Unit
) {
    val context = LocalContext.current
    
    // 파일 선택 런처
    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            // URI에서 실제 파일 경로 가져오기 (간단 구현)
            val filePath = uri.path ?: return@let
            onEvent(RealtimeMonitoringUiEvent.SelectRecordingFile(filePath))
        }
    }
    
    Scaffold(
        modifier = Modifier.fillMaxSize()
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 제목
            Text(
                text = "실시간 통화 분석",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            
            // 상태 카드
            StatusCard(uiState = uiState)
            
            // 파일 선택 & 컨트롤
            ControlSection(
                uiState = uiState,
                onSelectFile = { fileLauncher.launch("audio/*") },
                onStartMonitoring = {
                    if (uiState.recordingFilePath.isNotEmpty()) {
                        val file = File(uiState.recordingFilePath)
                        val callId = "call_${System.currentTimeMillis()}"
                        onEvent(RealtimeMonitoringUiEvent.StartMonitoring(file, callId))
                    } else {
                        Toast.makeText(context, "녹음 파일을 선택해주세요", Toast.LENGTH_SHORT).show()
                    }
                },
                onStopMonitoring = {
                    onEvent(RealtimeMonitoringUiEvent.StopMonitoring)
                }
            )
            
            // 분석 결과
            if (uiState.isMonitoring || uiState.accumulatedText.isNotEmpty()) {
                AnalysisResultSection(uiState = uiState)
            }
            
            // 에러 표시
            uiState.error?.let { error ->
                ErrorCard(error = error)
            }
        }
    }
}

@Composable
private fun StatusCard(
    uiState: com.sajaguys.phishing.feature.realtime.state.RealtimeMonitoringUiState
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (uiState.isPhishingSuspected) {
                Color(0xFFFFEBEE)
            } else if (uiState.isMonitoring) {
                Color(0xFFE8F5E9)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (uiState.isMonitoring) "모니터링 중" else "대기 중",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                
                if (uiState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
            
            if (uiState.isMonitoring) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "세그먼트: ${uiState.segmentCount}개",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun ControlSection(
    uiState: com.sajaguys.phishing.feature.realtime.state.RealtimeMonitoringUiState,
    onSelectFile: () -> Unit,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "녹음 파일",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            
            if (uiState.recordingFilePath.isNotEmpty()) {
                Text(
                    text = uiState.recordingFilePath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSelectFile,
                    modifier = Modifier.weight(1f),
                    enabled = !uiState.isMonitoring
                ) {
                    Text("파일 선택")
                }
                
                if (!uiState.isMonitoring) {
                    Button(
                        onClick = onStartMonitoring,
                        modifier = Modifier.weight(1f),
                        enabled = uiState.recordingFilePath.isNotEmpty() && !uiState.isLoading
                    ) {
                        Text("시작")
                    }
                } else {
                    Button(
                        onClick = onStopMonitoring,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("중지")
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisResultSection(
    uiState: com.sajaguys.phishing.feature.realtime.state.RealtimeMonitoringUiState
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "분석 결과",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            
            // 위험도
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "위험도",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "${(uiState.currentRiskScore * 100).toInt()}%",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        uiState.currentRiskScore >= 0.7f -> Color(0xFFD32F2F)
                        uiState.currentRiskScore >= 0.4f -> Color(0xFFF57C00)
                        else -> Color(0xFF388E3C)
                    }
                )
            }
            
            LinearProgressIndicator(
                progress = { uiState.currentRiskScore },
                modifier = Modifier.fillMaxWidth(),
                color = when {
                    uiState.currentRiskScore >= 0.7f -> Color(0xFFD32F2F)
                    uiState.currentRiskScore >= 0.4f -> Color(0xFFF57C00)
                    else -> Color(0xFF388E3C)
                }
            )
            
            // 피싱 의심 경고
            if (uiState.isPhishingSuspected) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = Color(0xFFFFEBEE),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "경고",
                            tint = Color(0xFFD32F2F)
                        )
                        Text(
                            text = "피싱 의심 통화입니다!",
                            color = Color(0xFFD32F2F),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            
            // 최근 세그먼트
            if (uiState.latestSegmentText.isNotEmpty()) {
                Column {
                    Text(
                        text = "최근 인식 텍스트",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = uiState.latestSegmentText,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            
            // 누적 텍스트
            if (uiState.accumulatedText.isNotEmpty()) {
                Column {
                    Text(
                        text = "전체 대화 내용",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = uiState.accumulatedText,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 10
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(error: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFFEBEE)
        )
    ) {
        Text(
            text = error,
            modifier = Modifier.padding(16.dp),
            color = Color(0xFFD32F2F),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}












