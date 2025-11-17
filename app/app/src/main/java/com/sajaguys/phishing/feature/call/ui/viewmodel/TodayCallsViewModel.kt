package com.sajaguys.phishing.feature.call.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.core.domain.repository.TodayCallRepository
import com.sajaguys.phishing.feature.call.state.TodayCallsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 오늘 통화 내역 ViewModel
 */
@HiltViewModel
class TodayCallsViewModel @Inject constructor(
    private val repository: TodayCallRepository
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(TodayCallsUiState())
    val uiState: StateFlow<TodayCallsUiState> = _uiState.asStateFlow()
    
    init {
        loadTodayCalls()
    }
    
    /**
     * 오늘 통화 내역 로드
     */
    fun loadTodayCalls() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            
            try {
                android.util.Log.d("TodayCallsViewModel", "통화 내역 로드 시작")
                val response = repository.getTodayCalls()
                android.util.Log.d("TodayCallsViewModel", "통화 내역 로드 완료: ${response.calls.size}건")
                
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    calls = response.calls,
                    date = response.date,
                    hasPermission = true,
                    error = null
                )
            } catch (e: SecurityException) {
                android.util.Log.e("TodayCallsViewModel", "권한 없음", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    hasPermission = false,
                    error = "통화 내역 읽기 권한이 필요합니다."
                )
            } catch (e: Exception) {
                android.util.Log.e("TodayCallsViewModel", "통화 내역 로드 실패", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "통화 내역을 불러오는 중 오류가 발생했습니다: ${e.message}"
                )
            }
        }
    }
    
    /**
     * 새로고침
     */
    fun refresh() {
        loadTodayCalls()
    }
}

