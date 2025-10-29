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
                
                // 테스트 샘플 버튼들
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
                                    "안녕하세요. 은행 보안팀입니다. 계좌에 이상한 거래가 감지되어 확인이 필요합니다. 지금 당장 비밀번호를 알려주시고 계좌를 보호해주세요. 급한 상황이니 빠르게 처리해주세요."
                                ))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("피싱 텍스트", style = MaterialTheme.typography.bodySmall)
                        }
                        
                        OutlinedButton(
                            onClick = { 
                                viewModel.onEvent(PhishingDetectionUiEvent.UpdateTestText(
                                    "안녕하세요. 정상적인 고객 상담입니다. 문의사항이 있으시면 언제든지 연락주세요. 감사합니다."
                                ))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("정상 텍스트", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { 
                                viewModel.onEvent(PhishingDetectionUiEvent.UpdateTestText(
                                    "급합니다! 계좌가 해킹당했습니다. 지금 바로 송금해주세요. 010-1234-5678로 연락주시고 계좌번호와 비밀번호를 알려주세요."
                                ))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("긴급 피싱", style = MaterialTheme.typography.bodySmall)
                        }
                        
                        OutlinedButton(
                            onClick = { 
                                viewModel.onEvent(PhishingDetectionUiEvent.UpdateTestText(
                                    "고객님의 카드 사용 내역을 확인해드리겠습니다. 혹시 이상한 거래가 있으시면 고객센터로 연락주세요."
                                ))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("의심 텍스트", style = MaterialTheme.typography.bodySmall)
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
        if (uiState.riskScore != null) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "분석 결과",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    val riskScore = uiState.riskScore!!
                    val riskLevel = when {
                        riskScore >= 0.7f -> "높음"
                        riskScore >= 0.4f -> "보통"
                        else -> "낮음"
                    }
                    
                    val riskColor = when {
                        riskScore >= 0.7f -> MaterialTheme.colorScheme.error
                        riskScore >= 0.4f -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("위험도 점수:")
                        Text(
                            text = String.format("%.2f", riskScore),
                            style = MaterialTheme.typography.titleLarge,
                            color = riskColor
                        )
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("위험 수준:")
                        Text(
                            text = riskLevel,
                            style = MaterialTheme.typography.titleMedium,
                            color = riskColor
                        )
                    }
                    
                    // 진행률 바
                    LinearProgressIndicator(
                        progress = riskScore,
                        modifier = Modifier.fillMaxWidth(),
                        color = riskColor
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
