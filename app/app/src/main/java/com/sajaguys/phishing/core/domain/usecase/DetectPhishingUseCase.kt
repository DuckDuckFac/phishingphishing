package com.sajaguys.phishing.core.domain.usecase

import com.sajaguys.phishing.core.domain.repository.PhishingDetectionRepository
import javax.inject.Inject

class DetectPhishingUseCase @Inject constructor(
    private val repository: PhishingDetectionRepository
) {
    suspend operator fun invoke(text: String): Float {
        return repository.detect(text)
    }
}
