package com.sajaguys.phishing.feature.phishing.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.core.domain.usecase.DetectPhishingUseCase
import com.sajaguys.phishing.core.domain.usecase.SaveTranscriptionUseCase
import com.sajaguys.phishing.feature.phishing.state.PhishingDetectionUiEffect
import com.sajaguys.phishing.feature.phishing.state.PhishingDetectionUiEvent
import com.sajaguys.phishing.feature.phishing.state.PhishingDetectionUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PhishingDetectionViewModel @Inject constructor(
    private val detectPhishingUseCase: DetectPhishingUseCase,
    private val saveTranscriptionUseCase: SaveTranscriptionUseCase
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(PhishingDetectionUiState())
    val uiState: StateFlow<PhishingDetectionUiState> = _uiState.asStateFlow()
    
    private val _uiEffect = MutableSharedFlow<PhishingDetectionUiEffect>()
    val uiEffect: SharedFlow<PhishingDetectionUiEffect> = _uiEffect.asSharedFlow()
    
    fun onEvent(event: PhishingDetectionUiEvent) {
        when (event) {
            is PhishingDetectionUiEvent.UpdateTestText -> {
                _uiState.value = _uiState.value.copy(testText = event.text)
            }
            PhishingDetectionUiEvent.AnalyzeText -> {
                analyzeText()
            }
            PhishingDetectionUiEvent.ClearError -> {
                _uiState.value = _uiState.value.copy(error = null)
            }
        }
    }
    
    private fun analyzeText() {
        val currentState = _uiState.value
        if (currentState.testText.isBlank()) {
            _uiState.value = currentState.copy(error = "분석할 텍스트를 입력해주세요.")
            return
        }
        
        viewModelScope.launch {
            try {
                _uiState.value = currentState.copy(isAnalyzing = true, error = null)
                
                // 2단계 피싱 감지 수행
                val phishingResult = detectPhishingUseCase(currentState.testText)
                
                // 최종 확률 추출
                val riskScore = phishingResult.final.probability
                
                // 결과 저장
                saveTranscriptionUseCase(currentState.callId, currentState.testText, riskScore)
                
                _uiState.value = currentState.copy(
                    isAnalyzing = false,
                    riskScore = riskScore,
                    phishingResult = phishingResult
                )
                
                _uiEffect.emit(PhishingDetectionUiEffect.ShowSuccess("분석이 완료되었습니다."))
                
            } catch (e: Exception) {
                _uiState.value = currentState.copy(
                    isAnalyzing = false,
                    error = "분석 중 오류가 발생했습니다: ${e.message}"
                )
                _uiEffect.emit(PhishingDetectionUiEffect.ShowError("분석 실패: ${e.message}"))
            }
        }
    }
}
