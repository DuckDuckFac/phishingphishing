package com.sajaguys.phishing.feature.realtime.state

/**
 * 실시간 모니터링 UI 효과
 */
sealed interface RealtimeMonitoringUiEffect {
    data class ShowError(val message: String) : RealtimeMonitoringUiEffect
    data class ShowSuccess(val message: String) : RealtimeMonitoringUiEffect
    data class ShowPhishingAlert(val riskScore: Float) : RealtimeMonitoringUiEffect
}












