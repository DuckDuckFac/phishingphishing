package com.sajaguys.phishing.core.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 통화 기록 엔티티
 * RoomDB에 저장되는 통화 분석 기록
 */
@Entity(tableName = "call_records")
data class CallRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    
    /** 전화번호 */
    val phoneNumber: String,
    
    /** 통화 날짜 (yyyy-MM-dd 형식) */
    val callDate: String,
    
    /** 통화 시간 (HH:mm:ss 형식) */
    val callTime: String,
    
    /** 분석 사유 (예: 피싱 의심, 정상 통화 등) */
    val analysisReason: String,
    
    /** STT 텍스트 (음성을 텍스트로 변환한 결과) */
    val sttText: String,
    
    /** 생성 시간 (타임스탬프) */
    val createdAt: Long = System.currentTimeMillis(),
    
    /** 피싱 여부 */
    val isPhishing: Boolean = false,
    
    /** 신뢰도 (0.0 ~ 1.0) */
    val confidence: Float = 0f,
    
    /** 위험도 레벨 (SAFE, LOW, MEDIUM, HIGH, CRITICAL) */
    val riskLevel: String = "SAFE"
)

