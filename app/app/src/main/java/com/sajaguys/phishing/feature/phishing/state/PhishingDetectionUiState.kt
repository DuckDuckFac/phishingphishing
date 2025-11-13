package com.sajaguys.phishing.feature.phishing.state

import androidx.compose.runtime.Immutable
import com.sajaguys.phishing.core.domain.model.PhishingResult

@Immutable
data class PhishingDetectionUiState(
    val isLoading: Boolean = false,
    val testText: String = "",
    val riskScore: Float? = null,
    val phishingResult: PhishingResult? = null,
    val isAnalyzing: Boolean = false,
    val error: String? = null,
    val callId: String = "test_call_${System.currentTimeMillis()}"
)
