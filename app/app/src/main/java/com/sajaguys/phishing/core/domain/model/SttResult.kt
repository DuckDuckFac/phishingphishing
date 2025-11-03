package com.sajaguys.phishing.core.domain.model

/**
 * STT 변환 결과를 나타내는 도메인 모델
 */
data class SttResult(
    val text: String,
    val language: String = "ko",
    val confidence: Float = 0f,
    val durationMs: Long = 0L
)



