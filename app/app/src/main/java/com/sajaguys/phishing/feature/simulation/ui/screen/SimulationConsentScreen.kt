package com.sajaguys.phishing.feature.simulation.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.ui.theme.BlueNormal
import com.sajaguys.phishing.ui.theme.OrangeNormal
import com.sajaguys.phishing.ui.theme.OrangeLight

/**
 * 시뮬레이션 동의 화면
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
 * 시뮬레이션 동의 화면
 * Screen 함수
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimulationConsentScreen(
    onStartSimulation: () -> Unit,
    onBackClick: () -> Unit
) {
    var isChecked by remember { mutableStateOf(false) }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        "보이스피싱 시뮬레이션",
                        fontWeight = FontWeight.Bold
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.Default.Warning,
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
            isChecked = isChecked,
            onCheckedChange = { isChecked = it },
            onStartSimulation = onStartSimulation,
            modifier = Modifier.padding(paddingValues)
        )
    }
}

/**
 * 시뮬레이션 동의 화면
 * Content 함수
 */
@Composable
fun SimulationConsentContent(
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onStartSimulation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f)
        ) {
            Spacer(modifier = Modifier.height(40.dp))
            
            // 경고 아이콘
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "경고",
                tint = OrangeNormal,
                modifier = Modifier.size(80.dp)
            )
            
            Spacer(modifier = Modifier.height(32.dp))
            
            // 제목
            Text(
                text = "보이스피싱 시뮬레이션을\n시작하시겠습니까?",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                lineHeight = 32.sp
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // 안내 카드
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = OrangeLight
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp)
                ) {
                    Text(
                        text = "⚠️ 주의사항",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = OrangeNormal
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    InfoItem(
                        text = "이 체험은 실제 상황을 모의로 재현한 훈련입니다."
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    InfoItem(
                        text = "실제 개인정보나 금융정보를 입력하지 마세요."
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    InfoItem(
                        text = "체험 중 의심스러운 요구가 있다면 즉시 거절하는 연습을 하세요."
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    InfoItem(
                        text = "학습 목적으로만 사용되며, 실제 피해는 발생하지 않습니다."
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
            
            // 동의 체크박스
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = isChecked,
                    onCheckedChange = onCheckedChange,
                    colors = CheckboxDefaults.colors(
                        checkedColor = BlueNormal
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "위 내용을 모두 확인했으며, 시뮬레이션을 시작합니다.",
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        
        // 시작 버튼
        Button(
            onClick = onStartSimulation,
            enabled = isChecked,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = BlueNormal,
                disabledContainerColor = Color.LightGray
            )
        ) {
            Text(
                text = "시뮬레이션 시작하기",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun InfoItem(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "• ",
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
        Text(
            text = text,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

