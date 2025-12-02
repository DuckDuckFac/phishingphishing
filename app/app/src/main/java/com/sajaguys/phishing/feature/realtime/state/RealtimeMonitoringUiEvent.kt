package com.sajaguys.phishing.feature.realtime.state

import java.io.File

/**
 * 실시간 모니터링 UI 이벤트
 */
sealed interface RealtimeMonitoringUiEvent {
    data class StartMonitoring(val recordingFile: File, val callId: String) : RealtimeMonitoringUiEvent
    data object StopMonitoring : RealtimeMonitoringUiEvent
    data class SelectRecordingFile(val filePath: String) : RealtimeMonitoringUiEvent
}












