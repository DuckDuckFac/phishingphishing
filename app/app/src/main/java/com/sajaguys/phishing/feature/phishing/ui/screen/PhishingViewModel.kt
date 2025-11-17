package com.sajaguys.phishing.feature.phishing.ui.screen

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
        _state.value = _state.value.copy(transcript = newValue, errorMessage = null)
    }

    fun onEvaluateClicked() {
        val input = _state.value.transcript
        if (input.isBlank()) {
            _state.value = _state.value.copy(errorMessage = "분석할 텍스트가 필요합니다.")
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, errorMessage = null)
            runCatching { evaluatePhishing(input) }
                .onSuccess { result -> _state.value = _state.value.copy(isLoading = false, result = result) }
                .onFailure { e -> _state.value = _state.value.copy(isLoading = false, errorMessage = e.message ?: "알 수 없는 오류") }
        }
    }
}


