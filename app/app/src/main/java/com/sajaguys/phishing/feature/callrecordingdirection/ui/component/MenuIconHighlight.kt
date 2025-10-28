package com.sajaguys.phishing.feature.callrecordingdirection.ui.component

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sajaguys.phishing.ui.theme.RedNormal

/**
 * 메뉴 아이콘을 빨간 테두리로 강조 표시하는 컴포넌트
 */
@Composable
fun MenuIconHighlight(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(24.dp)
            .border(
                width = 2.dp,
                color = RedNormal,
                shape = RoundedCornerShape(4.dp)
            )
            .padding(4.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.MoreVert,
            contentDescription = "메뉴",
            modifier = Modifier.fillMaxSize(),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}
