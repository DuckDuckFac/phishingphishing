package com.sajaguys.phishing.data.model

import com.google.gson.annotations.SerializedName

/**
 * 통화 분석 API 응답 모델
 * 서버에서 STT + 피싱 탐지 결과를 받아옴
 */
data class CallAnalysisResponse(
    @SerializedName("success")
    val success: Boolean,
    
    @SerializedName("filename")
    val filename: String,
    
    @SerializedName("file_type")
    val fileType: String,
    
    @SerializedName("repaired")
    val repaired: Boolean,
    
    @SerializedName("transcription")
    val transcription: TranscriptionResult,
    
    @SerializedName("phishing_detection")
    val phishingDetection: PhishingDetectionResult
)

data class TranscriptionResult(
    @SerializedName("text")
    val text: String,
    
    @SerializedName("usage")
    val usage: TranscriptionUsage? = null
)

data class TranscriptionUsage(
    @SerializedName("type")
    val type: String,
    
    @SerializedName("seconds")
    val seconds: Int
)

data class PhishingDetectionResult(
    @SerializedName("is_phishing")
    val isPhishing: Boolean,
    
    @SerializedName("confidence")
    val confidence: Float,
    
    @SerializedName("risk_level")
    val riskLevel: String,
    
    @SerializedName("reason")
    val reason: String,
    
    @SerializedName("detected_patterns")
    val detectedPatterns: List<String>
)





