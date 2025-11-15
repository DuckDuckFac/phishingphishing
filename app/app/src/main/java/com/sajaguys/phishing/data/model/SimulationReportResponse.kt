package com.sajaguys.phishing.data.model

import com.google.gson.annotations.SerializedName

/**
 * 시뮬레이션 리포트 응답 모델
 */
data class SimulationReportResponse(
    @SerializedName("session_id")
    val sessionId: String,
    
    @SerializedName("scenario_id")
    val scenarioId: String,
    
    val result: String?,
    val score: Int?,
    val feedback: String?,
    
    @SerializedName("educational_content")
    val educationalContent: Map<String, Any>? = null,
    
    val tags: List<String>? = null
)

