package com.sajaguys.phishing.feature.stt.state

import java.io.File

/**
 * STT 화면 UI 이벤트
 */
sealed interface SttUiEvent {
    data class TranscribeAudio(val audioFile: File) : SttUiEvent
    data object LoadTestAudio : SttUiEvent
    data object ClearResult : SttUiEvent
}



