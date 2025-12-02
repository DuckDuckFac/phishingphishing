package com.sajaguys.phishing.core.domain.usecase

import com.sajaguys.phishing.core.domain.model.RealtimeAnalysisResult
import com.sajaguys.phishing.core.domain.repository.RealtimeAnalysisRepository
import kotlinx.coroutines.flow.Flow
import java.io.File
import javax.inject.Inject

/**
 * 실시간 통화 분석 시작 UseCase
 * 녹음 파일을 모니터링하며 실시간 STT + 피싱 감지를 수행
 */
class StartRealtimeAnalysisUseCase @Inject constructor(
    private val realtimeAnalysisRepository: RealtimeAnalysisRepository
) {
    /**
     * 실시간 분석 시작
     * @param recordingFile 녹음 파일 경로
     * @param callId 통화 고유 ID
     * @return 실시간 분석 결과 Flow
     */
    operator fun invoke(
        recordingFile: File,
        callId: String
    ): Flow<Result<RealtimeAnalysisResult>> {
        return realtimeAnalysisRepository.startRealtimeAnalysis(recordingFile, callId)
    }
}












