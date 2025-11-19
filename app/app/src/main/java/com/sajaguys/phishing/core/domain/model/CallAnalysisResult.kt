package com.sajaguys.phishing.core.domain.model

/**
 * 통화 분석 결과 도메인 모델
 * 서버에서 받은 분석 결과를 앱 내에서 사용하는 형태로 변환
 */
data class CallAnalysisResult(
    val callId: String,
    val phoneNumber: String = "",
    val callDate: String = "",
    val callTime: String = "",
    val timestamp: Long,
    val transcriptionText: String,
    val isPhishing: Boolean,
    val confidence: Float,
    val riskLevel: String,
    val reason: String,
    val detectedPatterns: List<String>,
    val repaired: Boolean,
    val snapshotCount: Int = 0 // 몇 번째 스냅샷인지
) {
    companion object {
        fun initial(callId: String) = CallAnalysisResult(
            callId = callId,
            phoneNumber = "",
            callDate = "",
            callTime = "",
            timestamp = System.currentTimeMillis(),
            transcriptionText = "",
            isPhishing = false,
            confidence = 0f,
            riskLevel = "NORMAL",
            reason = "",
            detectedPatterns = emptyList(),
            repaired = false,
            snapshotCount = 0
        )
    }
}





