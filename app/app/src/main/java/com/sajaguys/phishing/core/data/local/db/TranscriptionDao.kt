package com.sajaguys.phishing.core.data.local.db

import androidx.room.*
import com.sajaguys.phishing.core.data.local.entity.TranscriptionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TranscriptionDao {
    @Insert
    suspend fun insert(entity: TranscriptionEntity): Long
    
    @Query("SELECT * FROM transcriptions WHERE callId = :callId ORDER BY createdAt")
    fun observeByCall(callId: String): Flow<List<TranscriptionEntity>>
    
    @Query("SELECT * FROM transcriptions WHERE callId = :callId ORDER BY createdAt")
    suspend fun getByCall(callId: String): List<TranscriptionEntity>
    
    /**
     * 오늘 날짜의 고유한 통화 개수를 반환합니다.
     * @param startOfDay 오늘 00:00:00의 타임스탬프 (밀리초)
     * @param endOfDay 오늘 23:59:59.999의 타임스탬프 (밀리초)
     */
    @Query("SELECT COUNT(DISTINCT callId) FROM transcriptions WHERE createdAt >= :startOfDay AND createdAt < :endOfDay")
    suspend fun getTodayCallCount(startOfDay: Long, endOfDay: Long): Int
    
    /**
     * 디버깅용: 전체 통화 개수 조회
     */
    @Query("SELECT COUNT(DISTINCT callId) FROM transcriptions")
    suspend fun getAllCallCount(): Int
    
    /**
     * 디버깅용: 전체 데이터 조회
     */
    @Query("SELECT * FROM transcriptions ORDER BY createdAt DESC LIMIT 10")
    suspend fun getRecentTranscriptions(): List<TranscriptionEntity>
}
