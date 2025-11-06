package com.sajaguys.phishing.core.data.repository

import com.sajaguys.phishing.core.data.ml.PhishingDetectionManager
import com.sajaguys.phishing.core.domain.model.PhishingResult
import com.sajaguys.phishing.core.domain.repository.PhishingDetectionRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PhishingDetectionRepositoryImpl @Inject constructor(
    private val detectionManager: PhishingDetectionManager
) : PhishingDetectionRepository {
    
    override suspend fun detect(text: String): PhishingResult {
        return detectionManager.detectPhishing(text)
    }
    
    override suspend fun detectQuick(text: String): Float {
        return detectionManager.detectPhishingQuick(text)
    }
}
