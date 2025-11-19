package com.sajaguys.phishing.feature.home.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.auth.TokenManager
import com.sajaguys.phishing.core.domain.repository.CallRecordRepository
import com.sajaguys.phishing.feature.home.state.HomeUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val tokenManager: TokenManager,
    private val callRecordRepository: CallRecordRepository
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    
    init {
        loadTodayCallCount()
    }
    
    /**
     * 오늘 날짜의 전화 기록 개수 조회
     */
    private fun loadTodayCallCount() {
        viewModelScope.launch {
            try {
                val today = LocalDate.now()
                val todayString = today.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
                
                // 오늘 날짜의 전화 기록 개수를 가져오기 위해 Flow를 collect
                callRecordRepository.getCallRecordsByDate(todayString)
                    .collect { records ->
                        _uiState.value = _uiState.value.copy(
                            suspiciousCallCount = records.size
                        )
                    }
            } catch (e: Exception) {
                android.util.Log.e("HomeViewModel", "오늘 전화 기록 조회 실패", e)
                _uiState.value = _uiState.value.copy(suspiciousCallCount = 0)
            }
        }
    }
    
    /**
     * 화면 재진입 시 데이터 새로고침
     */
    fun refreshData() {
        android.util.Log.d("HomeViewModel", "🔄 데이터 새로고침 요청")
        // Flow는 자동으로 최신 데이터를 emit하므로 별도 작업 불필요
        // 하지만 명시적으로 다시 collect를 시작하려면:
        loadTodayCallCount()
    }
    
    /**
     * 로그아웃 처리
     */
    fun logout() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            tokenManager.clearTokens()
            _uiState.value = _uiState.value.copy(isLoading = false)
        }
    }
}

