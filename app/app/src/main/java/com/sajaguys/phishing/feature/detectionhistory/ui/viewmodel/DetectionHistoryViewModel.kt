package com.sajaguys.phishing.feature.detectionhistory.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.sajaguys.phishing.core.domain.repository.CallRecordRepository
import com.sajaguys.phishing.feature.detectionhistory.state.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class DetectionHistoryViewModel @Inject constructor(
    private val callRecordRepository: CallRecordRepository
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(DetectionHistoryUiState())
    val uiState: StateFlow<DetectionHistoryUiState> = _uiState.asStateFlow()
    
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd")
    private val dayFormatter = DateTimeFormatter.ofPattern("E", java.util.Locale("ko", "KR"))
    private val dbDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timeFormatter = DateTimeFormatter.ofPattern("a h:mm", java.util.Locale("ko", "KR"))
    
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
            is DetectionHistoryUiEvent.DeleteCallRecord -> {
                deleteCallRecord(event.recordId)
            }
        }
    }
    
    /**
     * 통화 기록 삭제
     */
    private fun deleteCallRecord(recordId: String) {
        viewModelScope.launch {
            try {
                val id = recordId.toLongOrNull()
                if (id != null) {
                    android.util.Log.d("DetectionHistoryViewModel", "🗑️ 통화 기록 삭제 시작: ID=$id")
                    callRecordRepository.deleteCallRecordById(id)
                    android.util.Log.d("DetectionHistoryViewModel", "✅ 통화 기록 삭제 완료: ID=$id")
                    
                    // 현재 날짜의 데이터를 다시 로드하여 UI 업데이트
                    // Flow를 사용하므로 자동으로 업데이트되지만 명시적으로 호출
                    loadDetectionsForDate(_uiState.value.selectedDate)
                } else {
                    android.util.Log.e("DetectionHistoryViewModel", "❌ 잘못된 레코드 ID: $recordId")
                }
            } catch (e: Exception) {
                android.util.Log.e("DetectionHistoryViewModel", "❌ 통화 기록 삭제 실패", e)
                e.printStackTrace()
            }
        }
    }
    
    private fun loadDetectionsForDate(date: LocalDate) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            try {
                // RoomDB에서 해당 날짜의 통화 기록 조회
                val dateString = date.format(dbDateFormatter)
                
                callRecordRepository.getCallRecordsByDate(dateString)
                    .collect { records ->
                        val callDetections = records.map { record ->
                            // 시간 파싱 (HH:mm:ss 형식을 오후/오전 형식으로 변환)
                            val formattedTime = try {
                                val time = LocalTime.parse(record.callTime, DateTimeFormatter.ofPattern("HH:mm:ss"))
                                time.format(timeFormatter)
                            } catch (e: Exception) {
                                record.callTime  // 파싱 실패 시 원본 사용
                            }
                            
                            // 위험도 레벨 매핑
                            val level = record.riskLevel.uppercase()
                            val riskLevel = when {
                                level == "HIGH" || level == "CRITICAL" -> RiskLevel.DANGER
                                level == "MEDIUM" || level == "LOW" -> RiskLevel.CAUTION
                                else -> RiskLevel.SAFE
                            }
                            
                            DetectionItem(
                                id = record.id.toString(),
                                phoneNumber = record.phoneNumber,
                                time = formattedTime,
                                riskLevel = riskLevel,
                                date = date
                            )
                        }
                        
                        // 문자는 아직 구현되지 않음
                        val messageDetections = emptyList<DetectionItem>()
                        
                        _uiState.update {
                            it.copy(
                                callDetections = callDetections,
                                messageDetections = messageDetections,
                                isLoading = false
                            )
                        }
                    }
            } catch (e: Exception) {
                android.util.Log.e("DetectionHistoryViewModel", "통화 기록 조회 실패", e)
                _uiState.update {
                    it.copy(
                        callDetections = emptyList(),
                        messageDetections = emptyList(),
                        isLoading = false
                    )
                }
            }
        }
    }
    
    fun getFormattedDate(date: LocalDate): String {
        val formatted = date.format(dateFormatter)
        val dayOfWeek = date.format(dayFormatter)
        return "$formatted ($dayOfWeek)"
    }
}

