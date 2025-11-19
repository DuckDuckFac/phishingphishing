package com.sajaguys.phishing.core.domain.usecase

import com.sajaguys.phishing.core.data.mapper.toEntity
import com.sajaguys.phishing.core.domain.model.CallAnalysisResult
import com.sajaguys.phishing.core.domain.repository.CallRecordRepository
import javax.inject.Inject

/**
 * 통화 기록 저장 UseCase
 * 통화 분석 결과를 로컬 데이터베이스에 저장
 */
class SaveCallRecordUseCase @Inject constructor(
    private val callRecordRepository: CallRecordRepository
) {
    
    /**
     * 통화 분석 결과를 데이터베이스에 저장
     * @param result 통화 분석 결과
     * @return 저장된 레코드의 ID
     */
    suspend operator fun invoke(result: CallAnalysisResult): Result<Long> {
        return try {
            val entity = result.toEntity()
            val id = callRecordRepository.insertCallRecord(entity)
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

