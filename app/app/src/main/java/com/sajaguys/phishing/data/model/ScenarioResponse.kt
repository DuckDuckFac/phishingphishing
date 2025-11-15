package com.sajaguys.phishing.data.model

import com.google.gson.annotations.SerializedName

/**
 * 시나리오 목록 응답 모델
 */
data class ScenarioResponse(
    @SerializedName("items")
    val items: List<ScenarioItem>
)

/**
 * 시나리오 아이템 모델
 */
data class ScenarioItem(
    @SerializedName("id")
    val id: String,
    
    @SerializedName("title")
    val title: String,
    
    @SerializedName("summary")
    val summary: String,
    
    @SerializedName("version")
    val version: String
)


