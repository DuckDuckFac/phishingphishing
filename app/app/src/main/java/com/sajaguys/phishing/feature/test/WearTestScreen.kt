package com.sajaguys.phishing.feature.test

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sajaguys.phishing.wear.HrReceiverService
import com.sajaguys.phishing.wear.WatchMessenger
import com.sajaguys.phishing.wear.notifyWearAlert
import com.sajaguys.phishing.wear.startHrOnWear
import com.sajaguys.phishing.wear.stopHrOnWear
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 워치 기능 테스트 화면
 * 
 * 이 화면에서 워치로 경고를 전송하고, 심박 측정을 제어할 수 있습니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WearTestScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messenger = remember { WatchMessenger(context) }
    
    var statusMessage by remember { mutableStateOf("준비") }
    var currentHeartRate by remember { mutableStateOf<Int?>(null) }
    var lastHeartRateTime by remember { mutableStateOf<Long?>(null) }
    var elapsedSeconds by remember { mutableStateOf(0L) }
    
    // 심박 데이터 수신 리스너 등록
    DisposableEffect(Unit) {
        val callback: (Int) -> Unit = { bpm ->
            currentHeartRate = bpm
            lastHeartRateTime = System.currentTimeMillis()
        }
        
        HrReceiverService.onHeartRateReceived = callback
        
        onDispose {
            HrReceiverService.onHeartRateReceived = null
        }
    }
    
    // 시간 경과 업데이트 (1초마다)
    LaunchedEffect(lastHeartRateTime) {
        while (lastHeartRateTime != null) {
            elapsedSeconds = (System.currentTimeMillis() - lastHeartRateTime!!) / 1000
            delay(1000)
        }
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("워치 테스트") }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "상태: $statusMessage",
                style = MaterialTheme.typography.bodyLarge
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // 실시간 심박수 표시
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "💓 실시간 심박수",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    if (currentHeartRate != null) {
                        Text(
                            text = "$currentHeartRate",
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "BPM",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        
                        Text(
                            text = if (elapsedSeconds < 5) "방금 전" else "${elapsedSeconds}초 전",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (elapsedSeconds < 10) 
                                MaterialTheme.colorScheme.primary 
                            else 
                                MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "데이터 없음",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "워치에서 심박 측정을 시작하세요",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // HIGH 경고 전송
            Button(
                onClick = {
                    scope.launch {
                        try {
                            statusMessage = "HIGH 경고 전송 중..."
                            notifyWearAlert(
                                messenger,
                                level = "HIGH",
                                reason = "금융기관 사칭 키워드 감지"
                            )
                            statusMessage = "HIGH 경고 전송 완료!"
                        } catch (e: Exception) {
                            statusMessage = "실패: ${e.message}"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("🔴 HIGH 경고 전송")
            }
            
            // MEDIUM 경고 전송
            Button(
                onClick = {
                    scope.launch {
                        try {
                            statusMessage = "MEDIUM 경고 전송 중..."
                            notifyWearAlert(
                                messenger,
                                level = "MEDIUM",
                                reason = "수상한 대화 패턴 감지"
                            )
                            statusMessage = "MEDIUM 경고 전송 완료!"
                        } catch (e: Exception) {
                            statusMessage = "실패: ${e.message}"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary
                )
            ) {
                Text("🟠 MEDIUM 경고 전송")
            }
            
            // LOW 경고 전송
            Button(
                onClick = {
                    scope.launch {
                        try {
                            statusMessage = "LOW 경고 전송 중..."
                            notifyWearAlert(
                                messenger,
                                level = "LOW",
                                reason = "개인정보 요구 의심"
                            )
                            statusMessage = "LOW 경고 전송 완료!"
                        } catch (e: Exception) {
                            statusMessage = "실패: ${e.message}"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary
                )
            ) {
                Text("🟡 LOW 경고 전송")
            }
            
            Divider(modifier = Modifier.padding(vertical = 16.dp))
            
            // 심박 측정 시작
            Button(
                onClick = {
                    scope.launch {
                        try {
                            statusMessage = "심박 측정 시작 중..."
                            startHrOnWear(messenger, System.currentTimeMillis())
                            statusMessage = "심박 측정 시작 완료! (워치에서 데이터 전송 대기 중)"
                            // 심박수 초기화는 하지 않음 (이전 데이터 유지)
                        } catch (e: Exception) {
                            statusMessage = "실패: ${e.message}"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("💓 심박 측정 시작")
            }
            
            // 심박 측정 중지
            Button(
                onClick = {
                    scope.launch {
                        try {
                            statusMessage = "심박 측정 중지 중..."
                            stopHrOnWear(messenger)
                            currentHeartRate = null
                            lastHeartRateTime = null
                            statusMessage = "심박 측정 중지 완료!"
                        } catch (e: Exception) {
                            statusMessage = "실패: ${e.message}"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("🛑 심박 측정 중지")
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Text(
                text = "💡 TIP: 버튼을 누르면 연결된 워치에 즉시 전송됩니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

