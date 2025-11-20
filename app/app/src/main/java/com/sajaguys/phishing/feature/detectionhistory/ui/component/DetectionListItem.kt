package com.sajaguys.phishing.feature.detectionhistory.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.feature.detectionhistory.state.DetectionItem
import com.sajaguys.phishing.feature.detectionhistory.state.RiskLevel
import com.sajaguys.phishing.ui.theme.GreenLight
import com.sajaguys.phishing.ui.theme.GreenNormal
import com.sajaguys.phishing.ui.theme.OrangeLight
import com.sajaguys.phishing.ui.theme.OrangeNormal
import com.sajaguys.phishing.ui.theme.RedLight
import com.sajaguys.phishing.ui.theme.RedNormal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectionListItem(
    item: DetectionItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { dismissValue ->
            when (dismissValue) {
                SwipeToDismissBoxValue.EndToStart -> {
                    showDeleteConfirmation = true
                    false // false를 반환하여 자동으로 dismiss되지 않도록 함
                }
                else -> false
            }
        }
    )
    
    // 삭제 확인 다이얼로그 (모달 스타일)
    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { 
                showDeleteConfirmation = false
            },
            title = { 
                Text(
                    text = "통화 기록 삭제",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = { 
                Text(
                    text = "이 통화 기록을 삭제하시겠습니까?\n삭제된 기록은 복구할 수 없습니다.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmation = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Red
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("삭제", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { 
                        showDeleteConfirmation = false
                    }
                ) {
                    Text("취소", color = Color.Gray)
                }
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp)
        )
    }
    
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            Box(
                modifier = Modifier.fillMaxSize()
            )
        },
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        modifier = modifier
    ) {
    Card(
        modifier = Modifier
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
                val (iconBackground, iconTint) = when (item.riskLevel) {
                    RiskLevel.DANGER -> RedLight to RedNormal
                    RiskLevel.CAUTION -> OrangeLight to OrangeNormal
                    RiskLevel.SAFE -> GreenLight to GreenNormal
                }
                
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(iconBackground, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Phone,
                        contentDescription = "전화",
                        tint = iconTint,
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
}

@Composable
private fun RiskLevelTag(
    riskLevel: RiskLevel,
    modifier: Modifier = Modifier
) {
    val (text, backgroundColor, textColor) = when (riskLevel) {
        RiskLevel.DANGER -> Triple("위험", RedLight, RedNormal)
        RiskLevel.CAUTION -> Triple("주의", OrangeLight, OrangeNormal)
        RiskLevel.SAFE -> Triple("안전", GreenLight, GreenNormal)
    }
    
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = backgroundColor
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

