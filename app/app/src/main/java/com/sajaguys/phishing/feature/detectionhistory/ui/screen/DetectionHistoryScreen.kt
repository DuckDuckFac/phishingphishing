package com.sajaguys.phishing.feature.detectionhistory.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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
                viewModel.handleEvent(DetectionHistoryUiEvent.SelectTab(tab))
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
                        items(uiState.callDetections) { item ->
                            DetectionListItem(
                                item = item,
                                onClick = {
                                    onItemClick(item.id)
                                }
                            )
                        }
                    }
                }
            }
            DetectionTab.MESSAGE -> {
                if (uiState.messageDetections.isEmpty()) {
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
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(uiState.messageDetections) { item ->
                            DetectionListItem(
                                item = item,
                                onClick = {
                                    onItemClick(item.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

