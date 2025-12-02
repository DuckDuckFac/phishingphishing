package com.sajaguys.phishing.core.domain.phishing

data class PhishingResult(
    val label: Label,
    val reason: String,
    val confidence: Float? = null
) {
    enum class Label {
        NORMAL, PHISHING
    }
}




