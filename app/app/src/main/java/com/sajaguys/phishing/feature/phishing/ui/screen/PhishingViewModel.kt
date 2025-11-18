package com.sajaguys.phishing.feature.phishing.ui.screen

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.core.domain.phishing.EvaluatePhishingUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PhishingViewModel @Inject constructor(
    private val evaluatePhishing: EvaluatePhishingUseCase
) : ViewModel() {

    private val _state: MutableStateFlow<PhishingUiState> = MutableStateFlow(PhishingUiState())
    val state: StateFlow<PhishingUiState> = _state.asStateFlow()

    fun onTranscriptChange(newValue: String) {
        Log.d("PhishingViewModel", "텍스트 변경: '$newValue'")
        _state.value = _state.value.copy(transcript = newValue, errorMessage = null)
    }

    fun onEvaluateClicked() {
        Log.d("PhishingViewModel", "=== 분석 버튼 클릭 ===")
        val input = _state.value.transcript
        Log.d("PhishingViewModel", "입력 텍스트: '$input'")
        
        if (input.isBlank()) {
            Log.w("PhishingViewModel", "입력 텍스트가 비어있음")
            _state.value = _state.value.copy(errorMessage = "분석할 텍스트가 필요합니다.")
            return
        }
        
        viewModelScope.launch {
            Log.d("PhishingViewModel", "분석 시작...")
            _state.value = _state.value.copy(isLoading = true, errorMessage = null)
            
            runCatching { 
                evaluatePhishing(input) 
            }.onSuccess { result -> 
                Log.d("PhishingViewModel", "분석 성공: label=${result.label}, reason='${result.reason}'")
                _state.value = _state.value.copy(isLoading = false, result = result) 
            }.onFailure { e -> 
                Log.e("PhishingViewModel", "분석 실패", e)
                Log.e("PhishingViewModel", "오류 타입: ${e.javaClass.simpleName}")
                Log.e("PhishingViewModel", "오류 메시지: ${e.message}")
                e.cause?.let { cause ->
                    Log.e("PhishingViewModel", "원인: ${cause.javaClass.simpleName} - ${cause.message}")
                }
                _state.value = _state.value.copy(
                    isLoading = false, 
                    errorMessage = e.message ?: "알 수 없는 오류"
                ) 
            }
        }
    }
}


