package com.sajaguys.phishing.core.domain.repository

import com.sajaguys.phishing.core.domain.model.RealtimeAnalysisResult
import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * 실시간 통화 분석 Repository 인터페이스
 * 통화 녹음 파일을 모니터링하며 실시간 STT + 피싱 감지를 수행
 */
interface RealtimeAnalysisRepository {
    
    /**
     * 실시간 분석 시작
     * @param recordingFile 녹음 파일 경로
     * @param callId 통화 ID
     * @return 실시간 분석 결과 Flow
     */
    fun startRealtimeAnalysis(
        recordingFile: File,
        callId: String
    ): Flow<Result<RealtimeAnalysisResult>>
    
    /**
     * 실시간 분석 중지
     */
    suspend fun stopRealtimeAnalysis()
    
    /**
     * 현재 분석 중인지 확인
     */
    fun isAnalyzing(): Boolean
}












