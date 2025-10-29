package com.sajaguys.phishing.core.domain.repository

interface PhishingDetectionRepository {
    suspend fun detect(text: String): Float
}
