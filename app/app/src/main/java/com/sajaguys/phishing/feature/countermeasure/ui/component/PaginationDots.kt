package com.sajaguys.phishing.feature.countermeasure.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sajaguys.phishing.ui.theme.BlueNormal

@Composable
fun PaginationDots(
    currentPage: Int,
    totalPages: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(totalPages) { index ->
            val pageNumber = index + 1
            Box(
                modifier = Modifier
                    .size(if (currentPage == pageNumber) 8.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        color = if (currentPage == pageNumber) 
                            BlueNormal // UI theme의 BlueNormal 색상 사용
                        else 
                            Color.Gray.copy(alpha = 0.3f)
                    )
            )
        }
    }
}

