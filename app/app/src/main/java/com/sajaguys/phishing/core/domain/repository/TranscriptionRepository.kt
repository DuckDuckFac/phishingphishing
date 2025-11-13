package com.sajaguys.phishing.core.domain.repository

import kotlinx.coroutines.flow.Flow

interface TranscriptionRepository {
    suspend fun save(callId: String, text: String, riskScore: Float? = null): Long
    fun observeByCall(callId: String): Flow<List<com.sajaguys.phishing.core.domain.model.Transcription>>
}
