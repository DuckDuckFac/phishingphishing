package com.sajaguys.phishing.core.domain.repository

import com.sajaguys.phishing.core.domain.model.CallAnalysisResult
import java.io.File

/**
 * 통화 분석 Repository 인터페이스
 * 서버 API 호출만 담당 (저장 X)
 */
interface CallAnalysisRepository {
    /**
     * 스냅샷 파일을 서버에 업로드하여 분석
     * @param snapshotFile 스냅샷 파일 (M4A 형식)
     * @param callId 통화 고유 ID
     * @return 분석 결과
     */
    suspend fun analyzeSnapshot(
        snapshotFile: File,
        callId: String
    ): Result<CallAnalysisResult>
}





