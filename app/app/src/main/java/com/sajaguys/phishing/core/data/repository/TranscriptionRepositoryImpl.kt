package com.sajaguys.phishing.core.data.repository

import com.sajaguys.phishing.core.data.local.db.AppDatabase
import com.sajaguys.phishing.core.data.local.entity.TranscriptionEntity
import com.sajaguys.phishing.core.domain.model.Transcription
import com.sajaguys.phishing.core.domain.repository.TranscriptionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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
