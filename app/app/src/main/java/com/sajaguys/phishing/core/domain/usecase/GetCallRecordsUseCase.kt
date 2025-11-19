package com.sajaguys.phishing.core.domain.usecase

import com.sajaguys.phishing.core.data.local.entity.CallRecordEntity
import com.sajaguys.phishing.core.domain.repository.CallRecordRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * 통화 기록 조회 UseCase
 * 로컬 데이터베이스에서 통화 기록을 조회
 */
class GetCallRecordsUseCase @Inject constructor(
    private val callRecordRepository: CallRecordRepository
) {
    
    /**
     * 모든 통화 기록 조회 (최신순)
     */
    fun getAllCallRecords(): Flow<List<CallRecordEntity>> {
        return callRecordRepository.getAllCallRecords()
    }
    
    /**
     * 피싱 의심 통화 기록만 조회
     */
    fun getPhishingCallRecords(): Flow<List<CallRecordEntity>> {
        return callRecordRepository.getPhishingCallRecords()
    }
    
    /**
     * 특정 전화번호의 통화 기록 조회
     */
    fun getCallRecordsByPhoneNumber(phoneNumber: String): Flow<List<CallRecordEntity>> {
        return callRecordRepository.getCallRecordsByPhoneNumber(phoneNumber)
    }
    
    /**
     * 특정 날짜의 통화 기록 조회
     */
    fun getCallRecordsByDate(date: String): Flow<List<CallRecordEntity>> {
        return callRecordRepository.getCallRecordsByDate(date)
    }
}

