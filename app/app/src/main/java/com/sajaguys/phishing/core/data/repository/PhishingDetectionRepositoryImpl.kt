package com.sajaguys.phishing.core.data.repository

import com.sajaguys.phishing.core.data.ml.PhishingOrtRunner
import com.sajaguys.phishing.core.domain.repository.PhishingDetectionRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PhishingDetectionRepositoryImpl @Inject constructor(
    private val ortRunner: PhishingOrtRunner
) : PhishingDetectionRepository {
    
    override suspend fun detect(text: String): Float {
        val result = ortRunner.infer(text)
        // result[0] = 라벨, result[1] = 피싱 확률
        return result.getOrNull(1) ?: 0.0f
    }
}
