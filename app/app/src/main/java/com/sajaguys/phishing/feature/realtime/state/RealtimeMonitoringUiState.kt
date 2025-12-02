package com.sajaguys.phishing.feature.realtime.state

/**
 * 실시간 모니터링 UI 상태
 */
data class RealtimeMonitoringUiState(
    val isMonitoring: Boolean = false,
    val callId: String = "",
    val recordingFilePath: String = "",
    val accumulatedText: String = "",
    val latestSegmentText: String = "",
    val currentRiskScore: Float = 0f,
    val isPhishingSuspected: Boolean = false,
    val segmentCount: Int = 0,
    val error: String? = null,
    val isLoading: Boolean = false
) {
    companion object {
        fun initial() = RealtimeMonitoringUiState()
    }
}












