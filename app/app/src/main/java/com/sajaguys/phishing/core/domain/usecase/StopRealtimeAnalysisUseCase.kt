package com.sajaguys.phishing.core.domain.usecase

import com.sajaguys.phishing.core.domain.repository.RealtimeAnalysisRepository
import javax.inject.Inject

/**
 * 실시간 통화 분석 종료 UseCase
 */
class StopRealtimeAnalysisUseCase @Inject constructor(
    private val realtimeAnalysisRepository: RealtimeAnalysisRepository
) {
    /**
     * 실시간 분석 종료
     */
    suspend operator fun invoke() {
        realtimeAnalysisRepository.stopRealtimeAnalysis()
    }
}












