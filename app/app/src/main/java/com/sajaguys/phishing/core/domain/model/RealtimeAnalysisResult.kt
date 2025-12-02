package com.sajaguys.phishing.core.domain.model

/**
 * 실시간 분석 결과
 * 통화 중 STT + 피싱 감지 결과를 담는 도메인 모델
 */
data class RealtimeAnalysisResult(
    val callId: String,
    val accumulatedText: String,
    val latestSegmentText: String,
    val currentRiskScore: Float,
    val isPhishingSuspected: Boolean,
    val analysisTimestamp: Long,
    val segmentCount: Int
) {
    companion object {
        fun initial(callId: String) = RealtimeAnalysisResult(
            callId = callId,
            accumulatedText = "",
            latestSegmentText = "",
            currentRiskScore = 0f,
            isPhishingSuspected = false,
            analysisTimestamp = System.currentTimeMillis(),
            segmentCount = 0
        )
        
        // 피싱 의심 임계값
        const val RISK_THRESHOLD = 0.7f
    }
}

/**
 * 녹음 세그먼트 정보
 */
data class RecordingSegment(
    val startByte: Long,
    val endByte: Long,
    val data: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as RecordingSegment

        if (startByte != other.startByte) return false
        if (endByte != other.endByte) return false
        if (!data.contentEquals(other.data)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = startByte.hashCode()
        result = 31 * result + endByte.hashCode()
        result = 31 * result + data.contentHashCode()
        return result
    }
}












