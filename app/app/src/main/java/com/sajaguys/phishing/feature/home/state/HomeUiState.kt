package com.sajaguys.phishing.feature.home.state

data class HomeUiState(
    val isLoading: Boolean = false,
    val suspiciousCallCount: Int = 0,
    val suspiciousMessageCount: Int = 0
)

