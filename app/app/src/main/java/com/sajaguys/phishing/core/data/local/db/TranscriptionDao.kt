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
}
