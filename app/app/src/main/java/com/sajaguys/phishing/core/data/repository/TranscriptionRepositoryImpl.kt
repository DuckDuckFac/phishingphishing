package com.sajaguys.phishing.core.data.repository

import com.sajaguys.phishing.core.data.local.db.AppDatabase
import com.sajaguys.phishing.core.data.local.entity.TranscriptionEntity
import com.sajaguys.phishing.core.domain.model.Transcription
import com.sajaguys.phishing.core.domain.repository.TranscriptionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TranscriptionRepositoryImpl @Inject constructor(
    private val database: AppDatabase
) : TranscriptionRepository {
    
    private val dao = database.transcriptionDao()
    
    override suspend fun save(callId: String, text: String, riskScore: Float?): Long {
        val entity = TranscriptionEntity(
            callId = callId,
            createdAt = System.currentTimeMillis(),
            text = text,
            riskScore = riskScore
        )
        return dao.insert(entity)
    }
    
    override fun observeByCall(callId: String): Flow<List<Transcription>> {
        return dao.observeByCall(callId).map { entities ->
            entities.map { it.toDomain() }
        }
    }
    
    override suspend fun getTodayCallCount(): Int {
        val calendar = Calendar.getInstance()
        
        // 오늘 00:00:00.000
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfDay = calendar.timeInMillis
        
        // 내일 00:00:00.000 (오늘의 끝)
        calendar.add(Calendar.DAY_OF_MONTH, 1)
        val endOfDay = calendar.timeInMillis
        
        return dao.getTodayCallCount(startOfDay, endOfDay)
    }
    
    private fun TranscriptionEntity.toDomain(): Transcription {
        return Transcription(
            id = id,
            callId = callId,
            createdAt = createdAt,
            text = text,
            riskScore = riskScore
        )
    }
}
