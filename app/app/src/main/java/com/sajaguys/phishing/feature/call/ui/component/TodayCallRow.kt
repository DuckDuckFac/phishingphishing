package com.sajaguys.phishing.feature.call.ui.component

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.core.domain.model.CallDirection
import com.sajaguys.phishing.core.domain.model.TodayCall

/**
 * 오늘 통화 내역 리스트 아이템
 */
@Composable
fun TodayCallRow(
    call: TodayCall,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 아이콘 및 방향
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = getDirectionIcon(call.direction),
                    contentDescription = call.direction.displayName,
                    tint = getDirectionColor(call.direction),
                    modifier = Modifier.size(24.dp)
                )
                
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = call.displayNumber,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = call.direction.displayName,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        
                        Text(
                            text = "•",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        
                        Text(
                            text = "${call.durationSec}초",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            
            // 시간 및 위험도
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = call.time,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = getRiskColor(call.risk).copy(alpha = 0.1f)
                ) {
                    Text(
                        text = call.risk,
                        fontSize = 11.sp,
                        color = getRiskColor(call.risk),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * 통화 방향에 따른 아이콘 반환
 */
@Composable
private fun getDirectionIcon(direction: CallDirection): ImageVector {
    return when (direction) {
        CallDirection.INCOMING -> Icons.Default.Call
        CallDirection.OUTGOING -> Icons.Default.CallMade
        CallDirection.MISSED -> Icons.Default.CallMissed
    }
}

/**
 * 통화 방향에 따른 색상 반환
 */
@Composable
private fun getDirectionColor(direction: CallDirection): Color {
    return when (direction) {
        CallDirection.INCOMING -> MaterialTheme.colorScheme.primary
        CallDirection.OUTGOING -> MaterialTheme.colorScheme.tertiary
        CallDirection.MISSED -> MaterialTheme.colorScheme.error
    }
}

/**
 * 위험도에 따른 색상 반환
 */
@Composable
private fun getRiskColor(risk: String): Color {
    return when (risk) {
        "분석 안 됨" -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.error // 나중에 위험도 값에 따라 변경 가능
    }
}

