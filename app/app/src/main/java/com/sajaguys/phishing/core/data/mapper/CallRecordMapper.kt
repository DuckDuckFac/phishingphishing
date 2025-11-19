package com.sajaguys.phishing.core.data.mapper

import com.sajaguys.phishing.core.data.local.entity.CallRecordEntity
import com.sajaguys.phishing.core.domain.model.CallAnalysisResult
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * CallAnalysisResult를 CallRecordEntity로 변환
 * 날짜 형식을 yyyy-MM-dd로 통일
 */
fun CallAnalysisResult.toEntity(): CallRecordEntity {
    // 날짜 형식 변환: yyyy.MM.dd → yyyy-MM-dd
    val normalizedDate = try {
        if (callDate.contains(".")) {
            // 점으로 구분된 경우 하이픈으로 변경
            callDate.replace(".", "-")
        } else {
            callDate
        }
    } catch (e: Exception) {
        callDate
    }
    
    return CallRecordEntity(
        phoneNumber = phoneNumber,
        callDate = normalizedDate,
        callTime = callTime,
        analysisReason = reason,
        sttText = transcriptionText,
        createdAt = timestamp,
        isPhishing = isPhishing,
        confidence = confidence,
        riskLevel = riskLevel
    )
}

/**
 * CallRecordEntity를 CallAnalysisResult로 변환
 */
fun CallRecordEntity.toDomain(callId: String): CallAnalysisResult {
    return CallAnalysisResult(
        callId = callId,
        phoneNumber = phoneNumber,
        callDate = callDate,
        callTime = callTime,
        timestamp = createdAt,
        transcriptionText = sttText,
        isPhishing = isPhishing,
        confidence = confidence,
        riskLevel = riskLevel,
        reason = analysisReason,
        detectedPatterns = emptyList(), // DB에 저장되지 않은 필드는 기본값 사용
        repaired = false,
        snapshotCount = 0
    )
}

