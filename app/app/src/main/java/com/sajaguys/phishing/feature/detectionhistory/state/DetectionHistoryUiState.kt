package com.sajaguys.phishing.feature.detectionhistory.state

import java.time.LocalDate

data class DetectionHistoryUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val selectedTab: DetectionTab = DetectionTab.CALL,
    val callDetections: List<DetectionItem> = emptyList(),
    val messageDetections: List<DetectionItem> = emptyList(),
    val isLoading: Boolean = false
)

enum class DetectionTab {
    CALL,    // 전화
    MESSAGE  // 문자
}

data class DetectionItem(
    val id: String,
    val phoneNumber: String,
    val time: String, // "오후 2:45" 형식
    val riskLevel: RiskLevel,
    val date: LocalDate
)

enum class RiskLevel {
    DANGER,  // 위험
    CAUTION, // 주의
    SAFE     // 안전
}

