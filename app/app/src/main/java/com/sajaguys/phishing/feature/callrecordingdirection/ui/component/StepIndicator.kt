package com.sajaguys.phishing.feature.callrecordingdirection.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.ui.theme.BlueLight
import com.sajaguys.phishing.ui.theme.BlueNormal

/**
 * STEP 1. 통화 페이지 - 단계 표시 컴포넌트
 */
@Composable
fun StepIndicator(
    stepNumber: String,
    stepTitle: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(color = BlueLight) // 연한 파란색 배경
            .padding(vertical = 10.dp, horizontal = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "STEP $stepNumber. ",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = BlueNormal, // Color.kt의 BlueNormal 사용
                letterSpacing = (-0.5).sp
            )
            Text(
                text = stepTitle,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                letterSpacing = (-0.5).sp
            )
        }
    }
}
