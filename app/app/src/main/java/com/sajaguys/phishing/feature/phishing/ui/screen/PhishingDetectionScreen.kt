package com.sajaguys.phishing.feature.phishing.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sajaguys.phishing.feature.phishing.state.PhishingDetectionUiEvent
import com.sajaguys.phishing.feature.phishing.state.PhishingDetectionUiEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhishingDetectionScreen(
    viewModel: PhishingDetectionViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val uiEffect by viewModel.uiEffect.collectAsStateWithLifecycle(initialValue = null)
    
    // UI Effect 처리
    LaunchedEffect(uiEffect) {
        uiEffect?.let { effect ->
            when (effect) {
                is PhishingDetectionUiEffect.ShowError -> {
                    // 에러 처리 (스낵바 등)
                }
                is PhishingDetectionUiEffect.ShowSuccess -> {
                    // 성공 처리 (스낵바 등)
                }
            }
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "피싱 텍스트 분석",
            style = MaterialTheme.typography.headlineMedium
        )
        
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "테스트 텍스트 입력",
                    style = MaterialTheme.typography.titleMedium
                )
                
                // 테스트 샘플 버튼들 (실제 피싱 케이스)
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { 
                                viewModel.onEvent(PhishingDetectionUiEvent.UpdateTestText(
                                    "고객님, 신한은행입니다. 고객님의 계좌에서 이상 해외 거래가 감지되어 본인 확인이 필요합니다. 즉시 비밀번호를 확인해 주세요."
                                ))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("은행 사칭", style = MaterialTheme.typography.bodySmall)
                        }
                        
                        OutlinedButton(
                            onClick = { 
                                viewModel.onEvent(PhishingDetectionUiEvent.UpdateTestText(
                                    "엄마, 나 폰 액정 깨져서 수리 맡겼어. 보험 처리 때문에 그런데 100만원만 이쪽으로 먼저 보내줄 수 있어? 확인하고 바로 줄게."
                                ))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("가족 사칭", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { 
                                viewModel.onEvent(PhishingDetectionUiEvent.UpdateTestText(
                                    "오늘 저녁 7시에 스터디룸 예약했습니다. 잊지 말고 시간 맞춰서 오세요!"
                                ))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("정상 문자", style = MaterialTheme.typography.bodySmall)
                        }
                        
                        OutlinedButton(
                            onClick = { 
                                viewModel.onEvent(PhishingDetectionUiEvent.UpdateTestText(
                                    "경찰청 사이버 수사팀입니다. 귀하의 명의 대포통장이 금융사기 범죄에 사용된 정황이 포착되었습니다. 조속한 대응을 위해 앱을 설치해 주세요."
                                ))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("경찰 사칭", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                
                OutlinedTextField(
                    value = uiState.testText,
                    onValueChange = { viewModel.onEvent(PhishingDetectionUiEvent.UpdateTestText(it)) },
                    label = { Text("분석할 텍스트를 입력하세요") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
                )
                
                Button(
                    onClick = { viewModel.onEvent(PhishingDetectionUiEvent.AnalyzeText) },
                    enabled = !uiState.isAnalyzing && uiState.testText.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uiState.isAnalyzing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("분석 중...")
                    } else {
                        Text("분석 시작")
                    }
                }
            }
        }
        
        // 결과 표시
        if (uiState.phishingResult != null) {
            val result = uiState.phishingResult!!
            
            // 최종 결과 카드
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "📊 최종 판정",
                        style = MaterialTheme.typography.titleLarge
                    )
                    
                    val finalProb = result.final.probability
                    val riskColor = when {
                        finalProb >= 70f -> MaterialTheme.colorScheme.error
                        finalProb >= 50f -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("결과:", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = result.final.result,
                            style = MaterialTheme.typography.titleLarge,
                            color = riskColor
                        )
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("확률:")
                        Text(
                            text = "${finalProb.toInt()}%",
                            style = MaterialTheme.typography.titleLarge,
                            color = riskColor
                        )
                    }
                    
                    LinearProgressIndicator(
                        progress = { finalProb / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = riskColor
                    )
                    
                    HorizontalDivider()
                    
                    Text(
                        text = result.final.method,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            
            // 1단계 결과
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "🔍 1단계: TF-IDF + Naive Bayes",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("피싱 확률:")
                        Text("${result.stage1.phishingProbability.toInt()}%")
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("처리 시간:")
                        Text("${result.stage1.processingTimeMs}ms")
                    }
                    
                    if (result.stage1.attentionWords.isNotEmpty()) {
                        Text("의심 단어:", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = result.stage1.attentionWords.joinToString(", "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            
            // 2단계 결과 (강조 표시)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🤖 2단계: LLM 상세 분석",
                            style = MaterialTheme.typography.titleLarge
                        )
                        
                        // LLM 실행 여부 표시
                        val isLlmUsed = result.stage2.processingTimeMs > 1000
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isLlmUsed) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = if (isLlmUsed) "ONNX" else "규칙기반",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLlmUsed) {
                                    MaterialTheme.colorScheme.onTertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    
                    HorizontalDivider()
                    
                    // 결과 강조
                    val stage2Color = when (result.stage2.result) {
                        "피싱" -> MaterialTheme.colorScheme.error
                        "정상" -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "판정:",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = result.stage2.result,
                            style = MaterialTheme.typography.headlineSmall,
                            color = stage2Color
                        )
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "신뢰도:",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${result.stage2.confidence}%",
                            style = MaterialTheme.typography.headlineSmall,
                            color = stage2Color
                        )
                    }
                    
                    LinearProgressIndicator(
                        progress = { result.stage2.confidence / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = stage2Color
                    )
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("처리 시간:")
                        Text(
                            text = "${result.stage2.processingTimeMs}ms",
                            color = if (result.stage2.processingTimeMs > 3000) {
                                MaterialTheme.colorScheme.error
                            } else if (result.stage2.processingTimeMs > 1000) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    
                    if (result.stage2.reason.isNotEmpty()) {
                        HorizontalDivider()
                        
                        Text(
                            text = "📝 분석 상세:",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Text(
                                text = result.stage2.reason,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
            
            // 성능 지표
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "⚡ 성능 지표",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("총 소요시간:")
                        Text(
                            text = "${result.metrics.totalTimeMs}ms",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (result.metrics.totalTimeMs > 5000) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("메모리 사용:")
                        Text(
                            text = "${String.format("%.2f", result.metrics.ramUsedMb)}MB",
                            style = MaterialTheme.typography.bodyMedium,
                            color = when {
                                result.metrics.ramUsedMb > 1000 -> MaterialTheme.colorScheme.error
                                result.metrics.ramUsedMb > 500 -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("디바이스:")
                        Text(result.metrics.deviceType)
                    }
                    
                    // 현재 시스템 메모리 상태
                    val runtime = Runtime.getRuntime()
                    val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / 1048576L
                    val maxMb = runtime.maxMemory() / 1048576L
                    
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("현재 메모리:")
                        Text(
                            text = "${usedMb}MB / ${maxMb}MB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    LinearProgressIndicator(
                        progress = { usedMb.toFloat() / maxMb.toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                        color = when {
                            usedMb.toFloat() / maxMb > 0.9f -> MaterialTheme.colorScheme.error
                            usedMb.toFloat() / maxMb > 0.7f -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }
        }
        
        // 에러 메시지
        uiState.error?.let { error ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { viewModel.onEvent(PhishingDetectionUiEvent.ClearError) }
                    ) {
                        Text("닫기")
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.weight(1f))
    }
}
