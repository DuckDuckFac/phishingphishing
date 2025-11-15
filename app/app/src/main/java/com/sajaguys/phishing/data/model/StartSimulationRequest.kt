package com.sajaguys.phishing.data.model

import com.google.gson.annotations.SerializedName

/**
 * 시뮬레이션 시작 요청 모델
 */
data class StartSimulationRequest(
    @SerializedName("scenarioId")
    val scenarioId: String
)

