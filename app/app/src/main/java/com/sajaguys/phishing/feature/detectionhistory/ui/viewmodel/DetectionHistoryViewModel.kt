package com.sajaguys.phishing.feature.detectionhistory.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.sajaguys.phishing.feature.detectionhistory.state.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class DetectionHistoryViewModel @Inject constructor() : ViewModel() {
    
    private val _uiState = MutableStateFlow(DetectionHistoryUiState())
    val uiState: StateFlow<DetectionHistoryUiState> = _uiState.asStateFlow()
    
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd")
    private val dayFormatter = DateTimeFormatter.ofPattern("E", java.util.Locale("ko", "KR"))
    
    init {
        loadDetectionsForDate(LocalDate.now())
    }
    
    fun handleEvent(event: DetectionHistoryUiEvent) {
        when (event) {
            is DetectionHistoryUiEvent.SelectDate -> {
                _uiState.update { it.copy(selectedDate = event.date) }
                loadDetectionsForDate(event.date)
            }
            is DetectionHistoryUiEvent.NavigateToPreviousDay -> {
                val previousDate = event.currentDate.minusDays(1)
                _uiState.update { it.copy(selectedDate = previousDate) }
                loadDetectionsForDate(previousDate)
            }
            is DetectionHistoryUiEvent.NavigateToNextDay -> {
                val nextDate = event.currentDate.plusDays(1)
                val today = LocalDate.now()
                // 오늘 이후로는 이동 불가
                if (nextDate.isBefore(today) || nextDate == today) {
                    _uiState.update { it.copy(selectedDate = nextDate) }
                    loadDetectionsForDate(nextDate)
                }
            }
            is DetectionHistoryUiEvent.SelectTab -> {
                _uiState.update { it.copy(selectedTab = event.tab) }
            }
            is DetectionHistoryUiEvent.SelectDetectionItem -> {
                // 나중에 상세 리포트 화면으로 이동
                // TODO: 네비게이션 처리
            }
        }
    }
    
    private fun loadDetectionsForDate(date: LocalDate) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            // TODO: 실제 API 호출로 교체
            // 임시 더미 데이터
            val callDetections = if (date == LocalDate.now()) {
                listOf(
                    DetectionItem(
                        id = "1",
                        phoneNumber = "010-1234-5678",
                        time = "오후 2:45",
                        riskLevel = RiskLevel.DANGER,
                        date = date
                    ),
                    DetectionItem(
                        id = "2",
                        phoneNumber = "010-7777-8888",
                        time = "오후 3:40",
                        riskLevel = RiskLevel.CAUTION,
                        date = date
                    )
                )
            } else {
                emptyList()
            }
            
            val messageDetections = emptyList<DetectionItem>()
            
            _uiState.update {
                it.copy(
                    callDetections = callDetections,
                    messageDetections = messageDetections,
                    isLoading = false
                )
            }
        }
    }
    
    fun getFormattedDate(date: LocalDate): String {
        val formatted = date.format(dateFormatter)
        val dayOfWeek = date.format(dayFormatter)
        return "$formatted ($dayOfWeek)"
    }
}

