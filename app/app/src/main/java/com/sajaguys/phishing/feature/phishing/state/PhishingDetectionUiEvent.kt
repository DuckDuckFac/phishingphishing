package com.sajaguys.phishing.feature.phishing.state

sealed class PhishingDetectionUiEvent {
    data class UpdateTestText(val text: String) : PhishingDetectionUiEvent()
    object AnalyzeText : PhishingDetectionUiEvent()
    object ClearError : PhishingDetectionUiEvent()
}
