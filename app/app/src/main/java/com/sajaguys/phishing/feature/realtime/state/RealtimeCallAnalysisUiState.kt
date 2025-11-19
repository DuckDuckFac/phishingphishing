package com.sajaguys.phishing.feature.realtime.state

import com.sajaguys.phishing.core.domain.model.CallAnalysisResult

/**
 * 실시간 통화 분석 UI 상태
 */
data class RealtimeCallAnalysisUiState(
    val isAnalyzing: Boolean = false,
    val callId: String = "",
    val currentResult: CallAnalysisResult? = null,
    val error: String? = null,
    val snapshotCount: Int = 0
) {
    companion object {
        fun initial() = RealtimeCallAnalysisUiState()
    }
}





