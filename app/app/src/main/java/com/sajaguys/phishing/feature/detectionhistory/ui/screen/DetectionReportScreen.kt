package com.sajaguys.phishing.feature.detectionhistory.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Security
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
import com.sajaguys.phishing.feature.detectionhistory.ui.viewmodel.DetectionReportUiState
import com.sajaguys.phishing.feature.detectionhistory.ui.viewmodel.DetectionReportViewModel
import com.sajaguys.phishing.ui.theme.GreenLight
import com.sajaguys.phishing.ui.theme.GreenNormal
import com.sajaguys.phishing.ui.theme.OrangeLight
import com.sajaguys.phishing.ui.theme.OrangeNormal
import com.sajaguys.phishing.ui.theme.RedLight
import com.sajaguys.phishing.ui.theme.RedNormal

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
    val style = when (record.riskLevel.uppercase()) {
        "CRITICAL" -> RiskReportStyle(
            background = RedNormal,
            text = Color.White,
            label = "매우 위험",
            icon = Icons.Filled.Security
        )
        "HIGH" -> RiskReportStyle(
            background = RedLight,
            text = RedNormal,
            label = "위험",
            icon = Icons.Filled.Security,
            iconTint = RedNormal
        )
        "MEDIUM" -> RiskReportStyle(
            background = OrangeLight,
            text = OrangeNormal,
            label = "주의",
            icon = Icons.Filled.Warning,
            iconTint = OrangeNormal
        )
        "LOW" -> RiskReportStyle(
            background = Color(0xFFFFF2C6),
            text = OrangeNormal,
            label = "낮음",
            icon = Icons.Filled.Warning,
            iconTint = OrangeNormal
        )
        else -> RiskReportStyle(
            background = GreenLight,
            text = GreenNormal,
            label = "안전",
            icon = Icons.Filled.Check,
            iconTint = GreenNormal
        )
    }
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = style.background)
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
                    color = style.text.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = style.label,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = style.text
                )
            }
            
            Icon(
                imageVector = style.icon,
                contentDescription = "위험도",
                tint = style.iconTint,
                modifier = Modifier.size(48.dp)
            )
        }
    }
}

private data class RiskReportStyle(
    val background: Color,
    val text: Color,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val iconTint: Color = text
)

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

