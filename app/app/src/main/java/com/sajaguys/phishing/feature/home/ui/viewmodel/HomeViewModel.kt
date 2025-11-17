package com.sajaguys.phishing.feature.home.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.auth.TokenManager
import com.sajaguys.phishing.core.domain.repository.TranscriptionRepository
import com.sajaguys.phishing.feature.home.state.HomeUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val tokenManager: TokenManager,
    private val transcriptionRepository: TranscriptionRepository
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    
    init {
        loadTodayCounts()
    }
    
    /**
     * 오늘의 통화 및 메시지 개수를 로드합니다.
     */
    private fun loadTodayCounts() {
        viewModelScope.launch {
            try {
                val callCount = transcriptionRepository.getTodayCallCount()
                // 메시지 개수는 현재 미구현이므로 0으로 설정
                val messageCount = 0
                
                // 디버깅 로그
                android.util.Log.d("HomeViewModel", "오늘 통화 개수: $callCount")
                
                _uiState.value = _uiState.value.copy(
                    suspiciousCallCount = callCount,
                    suspiciousMessageCount = messageCount
                )
            } catch (e: Exception) {
                // 에러 발생 시 기본값 유지
                android.util.Log.e("HomeViewModel", "오늘 통화 개수 로드 실패", e)
            }
        }
    }
    
    /**
     * 통계 데이터를 새로고침합니다.
     */
    fun refreshCounts() {
        loadTodayCounts()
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

