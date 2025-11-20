package com.sajaguys.phishing.feature.detectionhistory.state

import java.time.LocalDate

sealed class DetectionHistoryUiEvent {
    data class SelectDate(val date: LocalDate) : DetectionHistoryUiEvent()
    data class NavigateToPreviousDay(val currentDate: LocalDate) : DetectionHistoryUiEvent()
    data class NavigateToNextDay(val currentDate: LocalDate) : DetectionHistoryUiEvent()
    data class SelectTab(val tab: DetectionTab) : DetectionHistoryUiEvent()
    data class SelectDetectionItem(val itemId: String) : DetectionHistoryUiEvent()
    data class DeleteCallRecord(val recordId: String) : DetectionHistoryUiEvent()
}

