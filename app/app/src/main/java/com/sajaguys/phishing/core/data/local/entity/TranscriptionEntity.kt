package com.sajaguys.phishing.core.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transcriptions")
data class TranscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val callId: String,
    val createdAt: Long,
    val text: String,
    val riskScore: Float? = null
)
