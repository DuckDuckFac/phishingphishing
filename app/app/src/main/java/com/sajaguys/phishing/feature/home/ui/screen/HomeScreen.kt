package com.sajaguys.phishing.feature.home.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.home.ui.component.*
import com.sajaguys.phishing.feature.home.ui.viewmodel.HomeViewModel
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    onNavigateToDetectionHistory: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    
    // 이미지 캐러셀용 페이저 상태 (나중에 실제 이미지 리스트로 교체)
    val pagerState = rememberPagerState(pageCount = { 3 }) // TODO: 실제 이미지 개수로 변경
    
    // 3초마다 자동으로 페이지 넘기기
    LaunchedEffect(Unit) {
        while (true) {
            delay(3000)
            if (pagerState.currentPage < pagerState.pageCount - 1) {
                pagerState.animateScrollToPage(pagerState.currentPage + 1)
            } else {
                pagerState.animateScrollToPage(0)
            }
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(horizontal = 20.dp, vertical = 50.dp) // 상단 패딩 증가: 30 -> 50
    ) {
        // 헤더
        HomeHeader(
            onSettingsClick = onNavigateToSettings,
            modifier = Modifier.padding(top = 24.dp, bottom = 32.dp) // 상단 패딩 증가: 16 -> 24, 하단 간격 증가: 24 -> 32
        )
        
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // 통계 카드
            SuspiciousDetectionCard(
                callCount = uiState.suspiciousCallCount,
                messageCount = uiState.suspiciousMessageCount,
                onClick = onNavigateToDetectionHistory,
                modifier = Modifier.padding(bottom = 32.dp) // 간격 증가: 20 -> 32
            )
            
            // 캐러셀 카드
            PreventionCarouselCard(
                pagerState = pagerState,
                modifier = Modifier.padding(bottom = 40.dp) // 간격 증가: 32 -> 40
            )
            
            // 하단 버튼들
            ActionButtons(
                onResponsePlanClick = { /* 대처 방안 화면으로 이동 */ },
                onSimulationClick = { /* 시뮬레이션 화면으로 이동 */ },
                onCaseHistoryClick = { /* 피해 사례 화면으로 이동 */ },
                modifier = Modifier.padding(bottom = 32.dp)
            )
        }
    }
}

