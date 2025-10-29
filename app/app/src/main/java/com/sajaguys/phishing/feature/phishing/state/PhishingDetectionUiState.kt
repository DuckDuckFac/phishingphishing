package com.sajaguys.phishing.feature.phishing.state

data class PhishingDetectionUiState(
    val isLoading: Boolean = false,
    val testText: String = "",
    val riskScore: Float? = null,
    val isAnalyzing: Boolean = false,
    val error: String? = null,
    val callId: String = "test_call_${System.currentTimeMillis()}"
)
