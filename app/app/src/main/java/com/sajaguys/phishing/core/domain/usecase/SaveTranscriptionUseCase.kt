package com.sajaguys.phishing.core.domain.usecase

import com.sajaguys.phishing.core.domain.repository.TranscriptionRepository
import javax.inject.Inject

class SaveTranscriptionUseCase @Inject constructor(
    private val repository: TranscriptionRepository
) {
    suspend operator fun invoke(callId: String, text: String, riskScore: Float? = null): Long {
        return repository.save(callId, text, riskScore)
    }
}
