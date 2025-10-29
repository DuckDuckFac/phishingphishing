package com.sajaguys.phishing.feature.callrecordingdirection.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.feature.callrecordingdirection.state.CallRecordingDirectionUiState
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.DialPadImage
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.MenuIconHighlight
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.NavigationButtons
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.StepIndicator

/**
 * 자동 통화 녹음 설정 - Screen 내부에서 State로 단계 관리
 */
@Composable
fun CallRecordingDirectionIntroScreen(
    onCompleted: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Screen 안에서 State로 단계 관리
    var state by remember { 
        mutableStateOf(CallRecordingDirectionUiState.initial().copy(currentStep = 1)) 
    }
    
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        when (state.currentStep) {
            1 -> IntroContent(
                onNext = { state = state.copy(currentStep = 2) },
                onPrevious = onCompleted,
                modifier = Modifier.padding(innerPadding)
            )
            2 -> SettingsContent(
                onNext = onCompleted,
                onPrevious = { state = state.copy(currentStep = 1) },
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}

@Composable
private fun IntroContent(
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(color = MaterialTheme.colorScheme.surface),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 상단 여백
        Spacer(modifier = Modifier.height(32.dp))
        
        // 메인 콘텐츠
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.Start
        ) {
            // 1. 가장 위의 제목
            Text(
                text = "자동 통화 녹음 설정",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            
            // 2. 설명 텍스트
            Column {
                Text(
                    text = "실시간 통화 탐지 기능을 위해",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp
                )
                Text(
                    text = "통화 녹음 기능 설정이 꼭 필요해요.",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp
                )
            }
            
            Spacer(modifier = Modifier.height(20.dp))
            
            // 3. STEP 표시 - StepIndicator 컴포넌트 사용
            StepIndicator(
                stepNumber = "1",
                stepTitle = "통화 페이지",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            )
            
            // 4. 안내 문구 + 메뉴 아이콘 강조
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "우측 상단, ",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = 4.dp)
                )
                Text(
                    text = "메뉴를 선택해주세요.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = 8.dp)
                )
                MenuIconHighlight()
            }
        }
        
        // 5. 임베디드 다이얼 패드 이미지
        Spacer(modifier = Modifier.height(16.dp))
        DialPadImage(modifier = Modifier.fillMaxWidth())
        
        Spacer(modifier = Modifier.weight(1f))
        
        // 6. 하단 "이전/다음" 버튼 - NavigationButtons 컴포넌트 사용
        NavigationButtons(
            onPrevious = onPrevious,
            onNext = onNext,
            showPrevious = true, // 이전 버튼 표시
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp)
        )
        
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsContent(
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(color = MaterialTheme.colorScheme.surface),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 상단 여백
        Spacer(modifier = Modifier.height(32.dp))
        
        // 메인 콘텐츠
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.Start
        ) {
            // 1. 가장 위의 제목
            Text(
                text = "자동 통화 녹음 설정",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            
            // 2. 설명 텍스트
            Column {
                Text(
                    text = "실시간 통화 탐지 기능을 위해",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp
                )
                Text(
                    text = "통화 녹음 기능 설정이 꼭 필요해요.",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp
                )
            }
            
            Spacer(modifier = Modifier.height(20.dp))
            
            // 3. STEP 2 표시
            StepIndicator(
                stepNumber = "2",
                stepTitle = "설정 선택",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            )
            
            // 4. 안내 문구
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "설정을 선택해주세요.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        
        // 5. 임베디드 다이얼 패드 이미지 (두 번째 이미지)
        Spacer(modifier = Modifier.height(16.dp))
        DialPadImage(
            imageResource = com.sajaguys.phishing.R.drawable.dial_pad_settings,
            modifier = Modifier.fillMaxWidth()
        )
        
        Spacer(modifier = Modifier.weight(1f))
        
        // 6. 하단 "이전/다음" 버튼
        NavigationButtons(
            onPrevious = onPrevious,
            onNext = onNext,
            showPrevious = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp)
        )
        
        Spacer(modifier = Modifier.height(8.dp))
    }
}
