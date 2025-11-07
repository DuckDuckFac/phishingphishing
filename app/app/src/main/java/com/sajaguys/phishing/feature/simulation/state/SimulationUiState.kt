package com.sajaguys.phishing.feature.simulation.state

import com.sajaguys.phishing.core.domain.model.ChatMessage

/**
 * 시뮬레이션 UI 상태
 */
data class SimulationUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isLoading: Boolean = false,
    val isTyping: Boolean = false,
    val typingText: String = "",
    val inputText: String = "",
    val isConsentGiven: Boolean = false,
    val error: String? = null
)

