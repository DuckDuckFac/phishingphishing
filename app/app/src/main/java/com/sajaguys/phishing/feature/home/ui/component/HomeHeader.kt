package com.sajaguys.phishing.feature.home.ui.component

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeHeader(
    isLoggedIn: Boolean,
    onSettingsClick: () -> Unit,
    onWelcomeClick: () -> Unit,
    onLoginClick: () -> Unit,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "피싱피싱",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black
        )
        
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onWelcomeClick
            ) {
                Text(
                    text = "모델 테스트",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            
            // 로그인/로그아웃 버튼
            IconButton(
                onClick = if (isLoggedIn) onLogoutClick else onLoginClick
            ) {
                Icon(
                    imageVector = if (isLoggedIn) Icons.Default.ExitToApp else Icons.Default.Person,
                    contentDescription = if (isLoggedIn) "로그아웃" else "로그인",
                    tint = Color.Gray,
                    modifier = Modifier.size(24.dp)
                )
            }
            
            // 설정 버튼
            IconButton(onClick = onSettingsClick) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "설정",
                    tint = Color.Gray,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

