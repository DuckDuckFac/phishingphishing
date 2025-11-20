package com.sajaguys.phishing.feature.detectionhistory.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sajaguys.phishing.feature.detectionhistory.state.DetectionHistoryUiEvent
import com.sajaguys.phishing.feature.detectionhistory.state.DetectionTab
import com.sajaguys.phishing.feature.detectionhistory.ui.component.*
import com.sajaguys.phishing.feature.detectionhistory.ui.viewmodel.DetectionHistoryViewModel
import java.time.LocalDate

@Composable
fun DetectionHistoryScreen(
    onBackClick: () -> Unit,
    onItemClick: (String) -> Unit,
    viewModel: DetectionHistoryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val selectedDate = uiState.selectedDate
    val canNavigateNext = selectedDate.isBefore(LocalDate.now())
    val context = androidx.compose.ui.platform.LocalContext.current
    
    // 커스텀 토스트 상태
    var showServicePreparing by remember { mutableStateOf(false) }
    
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(top = 50.dp) // 상단 간격 추가
        ) {
            // 날짜 네비게이션 바
            DateNavigationBar(
                dateText = viewModel.getFormattedDate(selectedDate),
                canNavigatePrevious = true,
                canNavigateNext = canNavigateNext,
                onPreviousClick = {
                    viewModel.handleEvent(DetectionHistoryUiEvent.NavigateToPreviousDay(selectedDate))
                },
                onNextClick = {
                    if (canNavigateNext) {
                        viewModel.handleEvent(DetectionHistoryUiEvent.NavigateToNextDay(selectedDate))
                    }
                }
            )
            
            // 탭 바
            DetectionTabBar(
                selectedTab = uiState.selectedTab,
                onTabSelected = { tab ->
                    if (tab == DetectionTab.MESSAGE) {
                        // 문자 탭 클릭 시 토스트만 표시하고 탭은 전환하지 않음
                        android.util.Log.d("DetectionHistory", "🔔 문자 탭 클릭 → 토스트 표시 (전화 탭 유지)")
                        showServicePreparing = true
                    } else {
                        // 전화 탭은 정상적으로 전환
                        viewModel.handleEvent(DetectionHistoryUiEvent.SelectTab(tab))
                    }
                },
                modifier = Modifier.padding(bottom = 16.dp)
            )
            
            // 목록
            when (uiState.selectedTab) {
                DetectionTab.CALL -> {
                    if (uiState.callDetections.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = androidx.compose.ui.Alignment.Center
                        ) {
                            Text(
                                text = "감지된 전화가 없습니다",
                                color = Color.Gray
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(
                                items = uiState.callDetections,
                                key = { it.id }
                            ) { item ->
                                DetectionListItem(
                                    item = item,
                                    onClick = {
                                        onItemClick(item.id)
                                    },
                                    onDelete = {
                                        viewModel.handleEvent(DetectionHistoryUiEvent.DeleteCallRecord(item.id))
                                    }
                                )
                            }
                        }
                    }
                }
                DetectionTab.MESSAGE -> {
                    // 문자 탭: 빈 상태 표시 (서비스 준비 중)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        Text(
                            text = "감지된 문자가 없습니다",
                            color = Color.Gray
                        )
                    }
                }
            }
        }
        
        // 서비스 준비 중 토스트 (최상위에 표시)
        if (showServicePreparing) {
            ServicePreparingToast(
                onDismiss = { 
                    android.util.Log.d("DetectionHistory", "❌ 토스트 닫기")
                    showServicePreparing = false 
                }
            )
        }
    }
}

/**
 * 서비스 준비 중 토스트 (화면 최상위에 표시)
 */
@Composable
fun ServicePreparingToast(
    onDismiss: () -> Unit
) {
    // 2초 후 자동으로 닫기
    androidx.compose.runtime.LaunchedEffect(Unit) {
        android.util.Log.d("DetectionHistory", "✅ 토스트 표시 시작 (2초 타이머)")
        kotlinx.coroutines.delay(2000)
        android.util.Log.d("DetectionHistory", "⏰ 2초 경과 → onDismiss 호출")
        onDismiss()
    }
    
    // 반투명 회색 배경으로 전체 화면 덮기
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.3f)),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        // 토스트 박스
        Surface(
            modifier = Modifier
                .wrapContentSize()
                .padding(32.dp),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            color = Color.Gray.copy(alpha = 0.95f),
            shadowElevation = 8.dp
        ) {
            Text(
                text = "서비스 준비 중입니다",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 20.dp)
            )
        }
    }
}

