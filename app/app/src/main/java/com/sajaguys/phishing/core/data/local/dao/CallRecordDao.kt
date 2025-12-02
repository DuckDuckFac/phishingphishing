package com.sajaguys.phishing.core.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sajaguys.phishing.core.data.local.entity.CallRecordEntity
import kotlinx.coroutines.flow.Flow

/**
 * 통화 기록 DAO (Data Access Object)
 * RoomDB에서 통화 기록을 조회, 삽입, 수정, 삭제하는 메서드 정의
 */
@Dao
interface CallRecordDao {
    
    /**
     * 모든 통화 기록 조회 (최신순)
     * Flow로 반환하여 실시간 업데이트 지원
     */
    @Query("SELECT * FROM call_records ORDER BY createdAt DESC")
    fun getAllCallRecords(): Flow<List<CallRecordEntity>>
    
    /**
     * 특정 ID의 통화 기록 조회
     */
    @Query("SELECT * FROM call_records WHERE id = :id")
    suspend fun getCallRecordById(id: Long): CallRecordEntity?
    
    /**
     * 특정 전화번호의 통화 기록 조회
     */
    @Query("SELECT * FROM call_records WHERE phoneNumber = :phoneNumber ORDER BY createdAt DESC")
    fun getCallRecordsByPhoneNumber(phoneNumber: String): Flow<List<CallRecordEntity>>
    
    /**
     * 피싱 의심 통화 기록만 조회
     */
    @Query("SELECT * FROM call_records WHERE isPhishing = 1 ORDER BY createdAt DESC")
    fun getPhishingCallRecords(): Flow<List<CallRecordEntity>>
    
    /**
     * 특정 날짜의 통화 기록 조회
     */
    @Query("SELECT * FROM call_records WHERE callDate = :date ORDER BY callTime DESC")
    fun getCallRecordsByDate(date: String): Flow<List<CallRecordEntity>>
    
    /**
     * 통화 기록 삽입
     * 충돌 시 기존 데이터 대체
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCallRecord(record: CallRecordEntity): Long
    
    /**
     * 여러 통화 기록 일괄 삽입
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCallRecords(records: List<CallRecordEntity>)
    
    /**
     * 통화 기록 수정
     */
    @Update
    suspend fun updateCallRecord(record: CallRecordEntity)
    
    /**
     * 통화 기록 삭제
     */
    @Delete
    suspend fun deleteCallRecord(record: CallRecordEntity)
    
    /**
     * 특정 ID의 통화 기록 삭제
     */
    @Query("DELETE FROM call_records WHERE id = :id")
    suspend fun deleteCallRecordById(id: Long)
    
    /**
     * 모든 통화 기록 삭제
     */
    @Query("DELETE FROM call_records")
    suspend fun deleteAllCallRecords()
    
    /**
     * 전체 통화 기록 개수 조회
     */
    @Query("SELECT COUNT(*) FROM call_records")
    suspend fun getCallRecordCount(): Int
    
    /**
     * 피싱 의심 통화 기록 개수 조회
     */
    @Query("SELECT COUNT(*) FROM call_records WHERE isPhishing = 1")
    suspend fun getPhishingCallRecordCount(): Int
}

