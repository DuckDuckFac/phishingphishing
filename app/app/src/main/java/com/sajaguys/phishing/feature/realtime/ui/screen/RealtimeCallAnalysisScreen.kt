package com.sajaguys.phishing.feature.realtime.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sajaguys.phishing.R
import com.sajaguys.phishing.core.domain.model.CallAnalysisResult
import com.sajaguys.phishing.feature.realtime.viewmodel.RealtimeCallAnalysisViewModel
import com.sajaguys.phishing.ui.theme.GreenLight
import com.sajaguys.phishing.ui.theme.GreenNormal
import com.sajaguys.phishing.ui.theme.OrangeLight
import com.sajaguys.phishing.ui.theme.OrangeNormal
import com.sajaguys.phishing.ui.theme.RedLight
import com.sajaguys.phishing.ui.theme.RedNormal
import com.sajaguys.phishing.platform.call.CallAnalyzerEntryPoint
import dagger.hilt.android.EntryPointAccessors

/**
 * 실시간 통화 분석 화면
 * 서버에서 받은 분석 결과를 실시간으로 표시
 */
@Composable
fun RealtimeCallAnalysisScreen(
    viewModel: RealtimeCallAnalysisViewModel = hiltViewModel(),
    onFinished: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var hasActiveCall by remember { mutableStateOf(false) }
    var hasNavigatedHome by remember { mutableStateOf(false) }
    val appContext = LocalContext.current.applicationContext
    val callAnalyzer = remember {
        EntryPointAccessors.fromApplication(
            appContext,
            CallAnalyzerEntryPoint::class.java
        ).callAnalyzer()
    }
    
    // 통화 종료 감지 및 Home 이동
    LaunchedEffect(uiState.callId, uiState.isAnalyzing) {
        val isAnalyzingNow = callAnalyzer.isAnalyzing()
        android.util.Log.d(
            "RealtimeCallScreen",
            "Effect: callId=${uiState.callId}, isAnalyzing=${uiState.isAnalyzing}, analyzer=$isAnalyzingNow, hasActive=$hasActiveCall, navigated=$hasNavigatedHome"
        )
        
        if (uiState.callId.isNotEmpty() || isAnalyzingNow) {
            hasActiveCall = true
            hasNavigatedHome = false
        } else if (!hasNavigatedHome) {
            android.util.Log.d("RealtimeCallScreen", "통화 없음 → Home 이동")
            hasActiveCall = false
            hasNavigatedHome = true
            onFinished()
        }
    }
    
    // 오류 발생 시에도 홈으로 복귀
    LaunchedEffect(uiState.error) {
        if (uiState.error != null && !hasNavigatedHome) {
            android.util.Log.d("RealtimeCallScreen", "오류 발생 → Home 이동: ${uiState.error}")
            hasNavigatedHome = true
            onFinished()
        }
    }
    
    val shouldExitImmediately = !callAnalyzer.isAnalyzing() &&
        uiState.callId.isBlank() &&
        uiState.currentResult == null &&
        uiState.error == null
    
    if (shouldExitImmediately) {
        LaunchedEffect("exit-immediate") {
            if (!hasNavigatedHome) {
                android.util.Log.d("RealtimeCallScreen", "즉시 종료 조건 충족 → Home 이동")
                hasNavigatedHome = true
                onFinished()
            }
        }
        return
    }
    
    val isWaitingResult = uiState.currentResult == null && uiState.error == null
    Scaffold { paddingValues ->
        if (isWaitingResult) {
            val waitingPhoneNumber = callAnalyzer.currentPhoneNumber()
                ?: uiState.currentResult?.phoneNumber
                ?: uiState.callId
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 24.dp, vertical = 32.dp)
            ) {
                AnalyzingStateCard(
                    modifier = Modifier.align(Alignment.Center),
                    phoneNumber = waitingPhoneNumber,
                    isAnalyzing = uiState.isAnalyzing
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(start = 16.dp, end = 16.dp, top = 48.dp, bottom = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 분석 결과 표시
                uiState.currentResult?.let { result ->
                    CallRiskDisplay(
                        result = result,
                        callId = uiState.callId.ifBlank { result.callId }
                    )
                    // TranscriptionCard(result = result) // STT 결과 화면 숨김
                    // SnapshotInfoCard(
                    //     snapshotCount = result.snapshotCount,
                    //     repaired = result.repaired
                    // ) // 스냅샷 번호 화면 숨김
                }
                
                // 에러 표시 (항상 하단) - 화면에서 숨김
                // uiState.error?.let { error ->
                //     Card(
                //         modifier = Modifier.fillMaxWidth(),
                //         colors = CardDefaults.cardColors(
                //             containerColor = MaterialTheme.colorScheme.errorContainer
                //         )
                //     ) {
                //         Column(
                //             modifier = Modifier
                //                 .fillMaxWidth()
                //                 .padding(16.dp)
                //         ) {
                //             Text(
                //                 text = "오류 발생",
                //                 style = MaterialTheme.typography.titleMedium,
                //                 fontWeight = FontWeight.Bold,
                //                 color = MaterialTheme.colorScheme.onErrorContainer
                //             )
                //             Spacer(modifier = Modifier.height(8.dp))
                //             Text(
                //                 text = error,
                //                 color = MaterialTheme.colorScheme.onErrorContainer
                //             )
                //         }
                //     }
                // }
            }
        }
    }
}

@Composable
private fun AnalyzingStateCard(
    phoneNumber: String,
    isAnalyzing: Boolean,
    modifier: Modifier = Modifier
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val displayNumber = phoneNumber.ifBlank { "번호 정보 없음" }
    val statusText = if (isAnalyzing) {
        "분석 결과 기다리는 중..."
    } else {
        "분석 준비 중입니다."
    }
    
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(0.dp, Color.Transparent)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    width = 3.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(horizontal = 24.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Text(
                text = displayNumber,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
            
            Image(
                painter = painterResource(id = R.drawable.analyzing),
                contentDescription = "분석 대기 중",
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .aspectRatio(1f)
            )
            
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isAnalyzing) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = "통화 내용을 분석하고 있어요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun CallRiskDisplay(
    result: CallAnalysisResult,
    callId: String
) {
    val style = riskStyleFor(result.riskLevel)
    val displayNumber = result.phoneNumber.ifBlank { callId.ifEmpty { "번호 정보 없음" } }
    val dateTimeLabel = listOfNotNull(
        result.callDate.takeIf { it.isNotBlank() },
        result.callTime.takeIf { it.isNotBlank() }
    ).joinToString(" ")
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(0.dp, Color.Transparent)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(style.backgroundColor)
                .border(
                    width = 3.dp,
                    color = style.borderColor,
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "통화 중 앱 ...",
                style = MaterialTheme.typography.bodySmall,
                color = style.subTextColor
            )
            Text(
                text = displayNumber,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = style.primaryTextColor
            )
            if (dateTimeLabel.isNotBlank()) {
                Text(
                    text = dateTimeLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = style.subTextColor
                )
            }
            
            Box(
                modifier = Modifier
                    .size(128.dp)
                    .background(style.iconBackgroundColor, shape = RoundedCornerShape(64.dp))
                    .border(
                        width = 6.dp,
                        color = style.borderColor,
                        shape = RoundedCornerShape(64.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = style.title,
                        tint = style.primaryTextColor,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = style.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = style.primaryTextColor
                    )
                }
            }
            
            Text(
                text = style.message,
                style = MaterialTheme.typography.bodyLarge,
                color = style.primaryTextColor,
                textAlign = TextAlign.Center
            )
            
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = style.reasonBackgroundColor,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "분석 사유",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = style.borderColor
                )
                if (result.reason.isNotBlank()) {
                    Text(
                        text = result.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    Text(
                        text = "분석 사유가 아직 도착하지 않았습니다.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                if (result.detectedPatterns.isNotEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "탐지된 패턴",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = style.borderColor
                        )
                        result.detectedPatterns.forEach { pattern ->
                            Text(
                                text = "• $pattern",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "위험도: ${result.riskLevel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = style.primaryTextColor
                )
                LinearProgressIndicator(
                    progress = { result.confidence.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = style.borderColor
                )
                Text(
                    text = "신뢰도 ${(result.confidence * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = style.primaryTextColor
                )
            }
        }
    }
}

private enum class RiskCategory {
    SAFE, WARNING, DANGER
}

private data class RiskVisualStyle(
    val category: RiskCategory,
    val title: String,
    val message: String,
    val icon: ImageVector,
    val backgroundColor: Color,
    val borderColor: Color,
    val iconBackgroundColor: Color,
    val primaryTextColor: Color,
    val subTextColor: Color,
    val reasonBackgroundColor: Color
)

private fun riskStyleFor(riskLevel: String): RiskVisualStyle {
    val level = riskLevel.uppercase()
    return when {
        level == "SAFE" || level == "NORMAL" -> RiskVisualStyle(
            category = RiskCategory.SAFE,
            title = "안전",
            message = "특별한 이상 징후가 확인되지 않았습니다.",
            icon = Icons.Filled.Check,
            backgroundColor = GreenLight,
            borderColor = GreenNormal,
            iconBackgroundColor = Color.White,
            primaryTextColor = GreenNormal,
            subTextColor = GreenNormal.copy(alpha = 0.7f),
            reasonBackgroundColor = Color.White
        )
        level == "LOW" || level == "MEDIUM" -> RiskVisualStyle(
            category = RiskCategory.WARNING,
            title = "주의",
            message = "의심스러운 단어가 탐지되었습니다. 주의가 필요합니다.",
            icon = Icons.Filled.Warning,
            backgroundColor = OrangeLight,
            borderColor = OrangeNormal,
            iconBackgroundColor = Color.White,
            primaryTextColor = OrangeNormal,
            subTextColor = OrangeNormal.copy(alpha = 0.7f),
            reasonBackgroundColor = Color.White
        )
        level == "HIGH" || level == "CRITICAL" -> RiskVisualStyle(
            category = RiskCategory.DANGER,
            title = "위험",
            message = "보이스피싱 위험이 매우 높습니다. 즉시 통화를 종료하세요.",
            icon = Icons.Filled.Security,
            backgroundColor = RedLight,
            borderColor = RedNormal,
            iconBackgroundColor = Color.White,
            primaryTextColor = RedNormal,
            subTextColor = RedNormal.copy(alpha = 0.7f),
            reasonBackgroundColor = Color.White
        )
        else -> RiskVisualStyle(
            category = RiskCategory.WARNING,
            title = "주의",
            message = "분석이 진행 중입니다. 주의를 유지하세요.",
            icon = Icons.Filled.Warning,
            backgroundColor = OrangeLight,
            borderColor = OrangeNormal,
            iconBackgroundColor = Color.White,
            primaryTextColor = OrangeNormal,
            subTextColor = OrangeNormal.copy(alpha = 0.7f),
            reasonBackgroundColor = Color.White
        )
    }
}

@Composable
private fun TranscriptionCard(result: com.sajaguys.phishing.core.domain.model.CallAnalysisResult) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "STT 결과",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (result.transcriptionText.isNotEmpty()) {
                Text(
                    text = result.transcriptionText,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text(
                    text = "텍스트가 인식되지 않았습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SnapshotInfoCard(snapshotCount: Int, repaired: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "스냅샷 번호: #$snapshotCount",
                style = MaterialTheme.typography.bodyMedium
            )
            if (repaired) {
                Text(
                    text = "복원됨",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

