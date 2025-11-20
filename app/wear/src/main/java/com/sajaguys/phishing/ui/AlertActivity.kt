package com.sajaguys.phishing.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.ui.theme.GreenNormal
import com.sajaguys.phishing.ui.theme.OrangeNormal
import com.sajaguys.phishing.ui.theme.RedNormal
import org.json.JSONObject

/**
 * 보이스피싱 경고 화면
 * 
 * 폰에서 전송한 경고 메시지를 화면에 표시하고,
 * 사용자가 확인 버튼을 누르면 액티비티를 종료합니다.
 * 
 * 새로운 경고가 올 때마다 화면을 업데이트합니다.
 */
class AlertActivity : ComponentActivity() {
    
    private var currentPayload by mutableStateOf("{}")
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        if (intent.shouldDismissAlert()) {
            finish()
            return
        }
        
        currentPayload = intent.getStringExtra("payload") ?: "{}"
        
        setContent {
            AlertScreen(
                payload = currentPayload,
                onDismiss = { finish() }
            )
        }
    }
    
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent) // 현재 Intent를 업데이트
        
        if (intent.shouldDismissAlert()) {
            finish()
            return
        }
        
        // 새로운 경고가 오면 payload를 업데이트하여 UI가 자동으로 갱신되도록 함
        currentPayload = intent.getStringExtra("payload") ?: "{}"
    }
}

private fun Intent.shouldDismissAlert(): Boolean = getBooleanExtra("dismiss", false)

/**
 * 통화 분석 상태
 */
enum class CallStatus {
    SAFE,      // 안전
    CAUTION,   // 주의
    DANGER     // 위험
}

/**
 * 통화 상태에 대한 UI 데이터
 */
data class CallStatusUiData(
    val status: CallStatus,
    val icon: ImageVector,
    val backgroundColor: Color,
    val iconBackgroundColor: Color,
    val title: String,
    val message: String
)

@Composable
fun AlertScreen(
    payload: String,
    onDismiss: () -> Unit
) {
    // JSON 파싱
    val alertData = runCatching { JSONObject(payload) }.getOrNull()
    val level = alertData?.optString("level") ?: "HIGH"
    val reason = alertData?.optString("reason") ?: ""
    
    // 위험 등급에 따른 UI 데이터 결정
    // safe -> 안전, low/medium -> 주의, high/critical -> 위험
    val uiData = when (level.uppercase()) {
        "SAFE" -> CallStatusUiData(
            status = CallStatus.SAFE,
            icon = Icons.Default.Check,
            backgroundColor = GreenNormal,
            iconBackgroundColor = Color.White.copy(alpha = 0.3f),
            title = "안전",
            message = "안전한 통화입니다."
        )
        "CAUTION", "LOW", "MEDIUM" -> CallStatusUiData(
            status = CallStatus.CAUTION,
            icon = Icons.Default.Warning,
            backgroundColor = OrangeNormal,
            iconBackgroundColor = Color.White.copy(alpha = 0.3f),
            title = "주의",
            message = "주의가 필요합니다."
        )
        "DANGER", "HIGH", "CRITICAL" -> CallStatusUiData(
            status = CallStatus.DANGER,
            icon = Icons.Default.Close,
            backgroundColor = RedNormal,
            iconBackgroundColor = Color.White.copy(alpha = 0.3f),
            title = "위험",
            message = "즉시 통화를 종료하세요."
        )
        else -> CallStatusUiData(
            status = CallStatus.SAFE,
            icon = Icons.Default.Check,
            backgroundColor = GreenNormal,
            iconBackgroundColor = Color.White.copy(alpha = 0.3f),
            title = "안전",
            message = "안전한 통화입니다."
        )
    }
    
    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(uiData.backgroundColor),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
            ) {
                // 아이콘을 원형 배경에 표시
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(uiData.iconBackgroundColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = uiData.icon,
                        contentDescription = uiData.title,
                        tint = Color.White,
                        modifier = Modifier.size(48.dp)
                    )
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // 상태 텍스트
                Text(
                    text = uiData.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                // 메시지
                Text(
                    text = uiData.message,
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.95f),
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        }
    }
}


