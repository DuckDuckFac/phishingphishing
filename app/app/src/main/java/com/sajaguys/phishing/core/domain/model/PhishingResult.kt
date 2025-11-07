package com.sajaguys.phishing.core.domain.model

import androidx.compose.runtime.Immutable

/**
 * 피싱 탐지 최종 결과
 */
@Immutable
data class PhishingResult(
    val isFinal: Boolean = false,
    val stage1: Stage1Result = Stage1Result(),
    val stage2: Stage2Result = Stage2Result(),
    val final: FinalResult = FinalResult(),
    val metrics: PerformanceMetrics = PerformanceMetrics()
)

/**
 * 1단계 결과 (TF-IDF + Naive Bayes)
 */
@Immutable
data class Stage1Result(
    val phishingProbability: Float = 0f,
    val attentionWords: List<String> = emptyList(),
    val processingTimeMs: Long = 0
)

/**
 * 2단계 결과 (LLM 분석)
 */
@Immutable
data class Stage2Result(
    val result: String = "",  // "피싱" 또는 "정상"
    val confidence: Int = 0,   // 0-100
    val reason: String = "",
    val processingTimeMs: Long = 0
)

/**
 * 최종 판정 결과
 */
@Immutable
data class FinalResult(
    val result: String = "",    // 최종 결과
    val probability: Float = 0f, // 최종 확률
    val method: String = ""      // 판정 방식
)

/**
 * 성능 지표
 */
@Immutable
data class PerformanceMetrics(
    val totalTimeMs: Long = 0,
    val ramUsedMb: Float = 0f,
    val gpuUsedMb: Float = 0f,
    val deviceType: String = "CPU"
)





