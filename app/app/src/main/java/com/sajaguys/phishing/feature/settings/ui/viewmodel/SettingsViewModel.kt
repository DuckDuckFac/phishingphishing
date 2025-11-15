package com.sajaguys.phishing.feature.settings.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.auth.TokenManager
import com.sajaguys.phishing.core.settings.SettingsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val tokenManager: TokenManager,
    private val settingsManager: SettingsManager
) : ViewModel() {
    
    private val _isVoicePhishingEnabled = MutableStateFlow(true)
    val isVoicePhishingEnabled: StateFlow<Boolean> = _isVoicePhishingEnabled.asStateFlow()
    
    init {
        // 설정 값 로드
        viewModelScope.launch {
            settingsManager.isVoicePhishingDetectionEnabled.collect { enabled ->
                _isVoicePhishingEnabled.value = enabled
            }
        }
    }
    
    /**
     * 보이스 피싱 탐지 활성화/비활성화
     */
    fun setVoicePhishingDetectionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsManager.setVoicePhishingDetectionEnabled(enabled)
        }
    }
    
    /**
     * 로그아웃 처리
     */
    fun logout() {
        viewModelScope.launch {
            tokenManager.clearTokens()
        }
    }
}

