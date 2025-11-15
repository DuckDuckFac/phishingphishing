package com.sajaguys.phishing.feature.simulation.state

import com.sajaguys.phishing.core.domain.model.ChatMessage
import com.sajaguys.phishing.data.model.Checkpoint

/**
 * 시뮬레이션 UI 상태
 */
data class SimulationUiState(
    val sessionId: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val isLoading: Boolean = false,
    val isTyping: Boolean = false,
    val typingText: String = "",
    val inputText: String = "",
    val isConsentGiven: Boolean = false,
    val error: String? = null,
    val checkpoint: Checkpoint? = null,
    val inputLocked: Boolean = false
)

