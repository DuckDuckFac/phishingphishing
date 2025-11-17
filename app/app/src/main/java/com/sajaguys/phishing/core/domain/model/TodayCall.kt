package com.sajaguys.phishing.core.domain.model

/**
 * 오늘의 통화 정보
 */
data class TodayCall(
    val number: String,
    val displayNumber: String,
    val direction: CallDirection,
    val time: String, // HH:mm 형식
    val timestamp: Long,
    val durationSec: Int,
    val risk: String // "분석 안 됨" 또는 나중에 위험도 값
)

