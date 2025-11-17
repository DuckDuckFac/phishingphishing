package com.sajaguys.phishing.core.domain.model

/**
 * 오늘 통화 내역 응답
 */
data class TodayCallResponse(
    val date: String, // YYYY-MM-DD 형식
    val calls: List<TodayCall>
)

