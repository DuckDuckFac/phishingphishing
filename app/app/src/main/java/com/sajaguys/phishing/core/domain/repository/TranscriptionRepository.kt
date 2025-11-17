package com.sajaguys.phishing.core.domain.repository

import kotlinx.coroutines.flow.Flow

interface TranscriptionRepository {
    suspend fun save(callId: String, text: String, riskScore: Float? = null): Long
    fun observeByCall(callId: String): Flow<List<com.sajaguys.phishing.core.domain.model.Transcription>>
    
    /**
     * 오늘 날짜의 고유한 통화 개수를 반환합니다.
     */
    suspend fun getTodayCallCount(): Int
}
