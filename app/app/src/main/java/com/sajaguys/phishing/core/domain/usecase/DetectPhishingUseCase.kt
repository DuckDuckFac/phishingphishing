package com.sajaguys.phishing.core.domain.usecase

import com.sajaguys.phishing.core.domain.model.PhishingResult
import com.sajaguys.phishing.core.domain.repository.PhishingDetectionRepository
import javax.inject.Inject

/**
 * 피싱 탐지 UseCase
 * 
 * 2단계 분석을 수행하여 상세한 결과 반환
 */
class DetectPhishingUseCase @Inject constructor(
    private val repository: PhishingDetectionRepository
) {
    suspend operator fun invoke(text: String): PhishingResult {
        return repository.detect(text)
    }
}

/**
 * 빠른 피싱 탐지 UseCase
 * 
 * 1단계만 수행하여 빠르게 확률 반환
 */
class DetectPhishingQuickUseCase @Inject constructor(
    private val repository: PhishingDetectionRepository
) {
    suspend operator fun invoke(text: String): Float {
        return repository.detectQuick(text)
    }
}
