package com.sajaguys.phishing.feature.simulation.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.ui.theme.BlueNormal

/**
 * 시뮬레이션 카테고리 선택 화면
 * Route 함수
 */
@Composable
fun SimulationConsentRoute(
    onStartSimulation: () -> Unit,
    onBackClick: () -> Unit
) {
    SimulationConsentScreen(
        onStartSimulation = onStartSimulation,
        onBackClick = onBackClick
    )
}

/**
 * 시뮬레이션 카테고리 선택 화면
 * Screen 함수
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimulationConsentScreen(
    onStartSimulation: () -> Unit,
    onBackClick: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        "시뮬레이션 유형 선택",
                        fontWeight = FontWeight.Bold
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "뒤로 가기"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White
                )
            )
        }
    ) { paddingValues ->
        SimulationConsentContent(
            onStartSimulation = onStartSimulation,
            modifier = Modifier.padding(paddingValues)
        )
    }
}

/**
 * 시뮬레이션 카테고리 선택 화면
 * Content 함수
 */
@Composable
fun SimulationConsentContent(
    onStartSimulation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 기관 사칭형 카드 (활성화)
        SimulationCategoryCard(
            title = "기관 사칭형",
            icon = Icons.Default.AccountBalance,
            isEnabled = true,
            onClick = onStartSimulation,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        )
        
        // 가족 사칭형 카드 (비활성화)
        SimulationCategoryCard(
            title = "가족 사칭형",
            icon = Icons.Default.People,
            isEnabled = false,
            onClick = { },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SimulationCategoryCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardColor = if (isEnabled) Color.White else Color(0xFFF5F5F5)
    val iconColor = if (isEnabled) Color.Black else Color(0xFF9E9E9E)
    val textColor = if (isEnabled) Color.Black else Color(0xFF9E9E9E)
    val buttonColor = if (isEnabled) BlueNormal else Color(0xFF9E9E9E)
    
    Card(
        modifier = modifier
            .clickable(enabled = isEnabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = cardColor
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isEnabled) 4.dp else 2.dp
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 아이콘
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconColor,
                modifier = Modifier.size(64.dp)
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // 제목
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // 체험 시작하기 버튼
            Button(
                onClick = onClick,
                enabled = isEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = buttonColor,
                    disabledContainerColor = Color(0xFF9E9E9E)
                )
            ) {
                Text(
                    text = "체험 시작하기",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

