package com.sajaguys.phishing.core.domain.repository

import com.sajaguys.phishing.core.data.local.entity.CallRecordEntity
import kotlinx.coroutines.flow.Flow

/**
 * 통화 기록 Repository 인터페이스
 * 로컬 데이터베이스에서 통화 기록을 관리
 */
interface CallRecordRepository {
    
    /**
     * 모든 통화 기록 조회 (최신순)
     */
    fun getAllCallRecords(): Flow<List<CallRecordEntity>>
    
    /**
     * 특정 ID의 통화 기록 조회
     */
    suspend fun getCallRecordById(id: Long): CallRecordEntity?
    
    /**
     * 특정 전화번호의 통화 기록 조회
     */
    fun getCallRecordsByPhoneNumber(phoneNumber: String): Flow<List<CallRecordEntity>>
    
    /**
     * 피싱 의심 통화 기록만 조회
     */
    fun getPhishingCallRecords(): Flow<List<CallRecordEntity>>
    
    /**
     * 특정 날짜의 통화 기록 조회
     */
    fun getCallRecordsByDate(date: String): Flow<List<CallRecordEntity>>
    
    /**
     * 통화 기록 삽입
     * @return 삽입된 레코드의 ID
     */
    suspend fun insertCallRecord(record: CallRecordEntity): Long
    
    /**
     * 여러 통화 기록 일괄 삽입
     */
    suspend fun insertCallRecords(records: List<CallRecordEntity>)
    
    /**
     * 통화 기록 수정
     */
    suspend fun updateCallRecord(record: CallRecordEntity)
    
    /**
     * 통화 기록 삭제
     */
    suspend fun deleteCallRecord(record: CallRecordEntity)
    
    /**
     * 특정 ID의 통화 기록 삭제
     */
    suspend fun deleteCallRecordById(id: Long)
    
    /**
     * 모든 통화 기록 삭제
     */
    suspend fun deleteAllCallRecords()
    
    /**
     * 전체 통화 기록 개수 조회
     */
    suspend fun getCallRecordCount(): Int
    
    /**
     * 피싱 의심 통화 기록 개수 조회
     */
    suspend fun getPhishingCallRecordCount(): Int
}

