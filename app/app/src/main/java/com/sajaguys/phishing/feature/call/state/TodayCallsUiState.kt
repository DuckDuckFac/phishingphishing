package com.sajaguys.phishing.feature.call.state

import com.sajaguys.phishing.core.domain.model.TodayCall

/**
 * 오늘 통화 내역 화면의 UI State
 */
data class TodayCallsUiState(
    val isLoading: Boolean = false,
    val calls: List<TodayCall> = emptyList(),
    val date: String = "",
    val error: String? = null,
    val hasPermission: Boolean = false
)

