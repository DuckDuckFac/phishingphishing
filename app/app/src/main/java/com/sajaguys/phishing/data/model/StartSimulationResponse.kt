package com.sajaguys.phishing.data.model

import com.google.gson.annotations.SerializedName

/**
 * 시뮬레이션 시작 응답 모델
 */
data class StartSimulationResponse(
    @SerializedName("session_id")
    val sessionId: String,
    
    @SerializedName("scenario_id")
    val scenarioId: String,
    
    @SerializedName("user_profile")
    val userProfile: Map<String, String>,
    
    @SerializedName("opening_lines")
    val openingLines: String,
    
    @SerializedName("tags")
    val tags: List<String>
)

