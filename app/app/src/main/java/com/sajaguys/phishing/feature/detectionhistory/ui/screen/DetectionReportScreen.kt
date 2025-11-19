package com.sajaguys.phishing.feature.detectionhistory.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.detectionhistory.ui.viewmodel.DetectionReportViewModel
import com.sajaguys.phishing.feature.detectionhistory.ui.viewmodel.DetectionReportUiState

/**
 * 통화 분석 상세 리포트 화면
 * RoomDB의 통화 기록 데이터를 활용하여 표시
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectionReportScreen(
    detectionId: String,
    onBackClick: () -> Unit,
    viewModel: DetectionReportViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    
    LaunchedEffect(detectionId) {
        viewModel.loadCallRecord(detectionId)
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        TopAppBar(
            title = { Text("통화 분석 리포트") },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "뒤로가기"
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.White
            )
        )
        
        when (val state = uiState) {
            is DetectionReportUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            is DetectionReportUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.message,
                        color = Color.Gray,
                        fontSize = 16.sp
                    )
                }
            }
            is DetectionReportUiState.Success -> {
                DetectionReportContent(record = state.record)
            }
        }
    }
}

@Composable
fun DetectionReportContent(record: com.sajaguys.phishing.core.data.local.entity.CallRecordEntity) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 위험도 카드
        RiskLevelCard(record = record)
        
        // 통화 정보 카드
        CallInfoCard(record = record)
        
        // 분석 결과 카드
        AnalysisResultCard(record = record)
    }
}

@Composable
fun RiskLevelCard(record: com.sajaguys.phishing.core.data.local.entity.CallRecordEntity) {
    val (bgColor, textColor, riskText) = when (record.riskLevel.uppercase()) {
        "CRITICAL" -> Triple(Color(0xFFDC143C), Color.White, "매우 위험")
        "HIGH" -> Triple(Color(0xFFFF6B6B), Color.White, "위험")
        "MEDIUM" -> Triple(Color(0xFFFFA500), Color.White, "주의")
        "LOW" -> Triple(Color(0xFFFFD700), Color.Black, "낮음")
        else -> Triple(Color(0xFF90EE90), Color.Black, "안전")
    }
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "위험도",
                    fontSize = 16.sp,
                    color = textColor.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = riskText,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
            }
            
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "위험도",
                tint = textColor,
                modifier = Modifier.size(48.dp)
            )
        }
    }
}

@Composable
fun CallInfoCard(record: com.sajaguys.phishing.core.data.local.entity.CallRecordEntity) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8F9FA)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "통화 정보",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
            
            Divider()
            
            InfoRow(label = "전화번호", value = record.phoneNumber, icon = Icons.Default.Phone)
            InfoRow(
                label = "날짜", 
                value = try {
                    // yyyy-MM-dd → yyyy.MM.dd 형식으로 변환
                    if (record.callDate.contains("-")) {
                        record.callDate.replace("-", ".")
                    } else {
                        record.callDate
                    }
                } catch (e: Exception) {
                    record.callDate
                }
            )
            InfoRow(label = "시간", value = record.callTime)
            InfoRow(
                label = "피싱 판정",
                value = if (record.isPhishing) "⛔ 피싱 의심" else "✅ 정상",
                valueColor = if (record.isPhishing) Color.Red else Color(0xFF4CAF50)
            )
            InfoRow(
                label = "신뢰도",
                value = "${String.format("%.1f", record.confidence * 100)}%"
            )
        }
    }
}

@Composable
fun AnalysisResultCard(record: com.sajaguys.phishing.core.data.local.entity.CallRecordEntity) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF9E6)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "분석 사유",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
            
            Divider()
            
            Text(
                text = record.analysisReason.ifBlank { "분석 사유 없음" },
                fontSize = 15.sp,
                color = Color.Black.copy(alpha = 0.8f),
                lineHeight = 22.sp
            )
        }
    }
}

@Composable
fun InfoRow(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    valueColor: Color = Color.Black
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.Gray,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                fontSize = 15.sp,
                color = Color.Gray
            )
        }
        
        Text(
            text = value,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = valueColor
        )
    }
}

