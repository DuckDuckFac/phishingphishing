package com.sajaguys.phishing.core.domain.model

data class Transcription(
    val id: Long = 0,
    val callId: String,
    val createdAt: Long,
    val text: String,
    val riskScore: Float? = null
)
