package com.sajaguys.phishing.feature.phishing.state

sealed class PhishingDetectionUiEffect {
    data class ShowError(val message: String) : PhishingDetectionUiEffect()
    data class ShowSuccess(val message: String) : PhishingDetectionUiEffect()
}
