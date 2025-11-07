package com.sajaguys.phishing.feature.detectionhistory.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.feature.detectionhistory.state.DetectionItem
import com.sajaguys.phishing.feature.detectionhistory.state.RiskLevel

@Composable
fun DetectionListItem(
    item: DetectionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 위험 레벨에 따른 아이콘 색상
                val iconColor = when (item.riskLevel) {
                    RiskLevel.DANGER -> Color(0xFFE53935) // 빨간색
                    RiskLevel.CAUTION -> Color(0xFFFF9800) // 주황색
                }
                
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(iconColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Phone,
                        contentDescription = "전화",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = item.phoneNumber,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.Black
                    )
                    
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    Text(
                        text = item.time,
                        fontSize = 14.sp,
                        color = Color.Gray
                    )
                }
            }
            
            // 위험 레벨 태그
            RiskLevelTag(riskLevel = item.riskLevel)
        }
    }
}

@Composable
private fun RiskLevelTag(
    riskLevel: RiskLevel,
    modifier: Modifier = Modifier
) {
    val (text, color) = when (riskLevel) {
        RiskLevel.DANGER -> "위험" to Color(0xFFE53935)
        RiskLevel.CAUTION -> "주의" to Color(0xFFFF9800)
    }
    
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

