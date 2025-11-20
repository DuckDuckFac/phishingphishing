package com.sajaguys.phishing.feature.home.state

data class HomeUiState(
    val isLoading: Boolean = false,
    val suspiciousCallCount: Int = 0,
    val suspiciousMessageCount: Int = -1  // -1이면 "-건"으로 표시
)

