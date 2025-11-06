package com.sajaguys.phishing.feature.stt.state

/**
 * STT 화면 UI 상태
 */
data class SttUiState(
    val isLoading: Boolean = false,
    val transcribedText: String = "",
    val errorMessage: String? = null,
    val processingTimeMs: Long = 0,
    val isModelLoaded: Boolean = false,
    val memoryUsedMB: Float = 0f,  // 사용 중인 메모리 (MB)
    val memoryPeakMB: Float = 0f   // 피크 메모리 (MB)
)



