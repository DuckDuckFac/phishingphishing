package com.sajaguys.phishing.feature.callrecordingdirection.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.DialPadImage
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.MenuIconHighlight
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.NextButton
import com.sajaguys.phishing.feature.callrecordingdirection.ui.component.StepIndicator

/**
 * 자동 통화 녹음 설정 - 첫 번째 화면
 * 사용자에게 통화 앱에서 메뉴를 선택하도록 안내하는 화면
 */
@Composable
fun CallRecordingDirectionIntroScreen(
    onNext: () -> Unit,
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
        
        // 6. 하단 "다음" 버튼 - NextButton 컴포넌트 사용
        NextButton(
            onClick = onNext,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp)
        )
        
        Spacer(modifier = Modifier.height(8.dp))
    }
}
