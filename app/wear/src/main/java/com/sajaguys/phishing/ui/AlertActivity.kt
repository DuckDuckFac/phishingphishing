package com.sajaguys.phishing.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        // 새로운 경고가 오면 payload를 업데이트하여 UI가 자동으로 갱신되도록 함
        currentPayload = intent.getStringExtra("payload") ?: "{}"
    }
}

@Composable
fun AlertScreen(
    payload: String,
    onDismiss: () -> Unit
) {
    // JSON 파싱
    val alertData = runCatching { JSONObject(payload) }.getOrNull()
    val level = alertData?.optString("level") ?: "HIGH"
    val reason = alertData?.optString("reason") ?: "수상한 대화 패턴 감지"
    
    // 위험 등급 한글 변환
    val levelText = when (level) {
        "HIGH" -> "높음"
        "MEDIUM" -> "중간"
        "LOW" -> "낮음"
        else -> "높음"
    }
    
    // 위험 등급에 따른 색상
    val backgroundColor = when (level) {
        "HIGH" -> Color(0xFFD32F2F) // 빨강
        "MEDIUM" -> Color(0xFFF57C00) // 주황
        "LOW" -> Color(0xFFFBC02D) // 노랑
        else -> Color(0xFFD32F2F)
    }
    
    MaterialTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                // 경고 제목
                Text(
                    text = "보이스피싱 의심!",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                // 위험 등급
                Text(
                    text = "위험도: $levelText",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                )
                
                Spacer(modifier = Modifier.height(12.dp))
                
                // 의심 사유
                Text(
                    text = reason,
                    fontSize = 14.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // 안내 메시지
                Text(
                    text = "통화를 즉시 종료하고\n가족이나 경찰에 연락하세요",
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp
                )
            }
        }
    }
}


