package com.sajaguys.phishing.data.model

import com.google.gson.annotations.SerializedName

/**
 * 시뮬레이션 메시지 전송 요청 모델
 */
data class MessageRequest(
    @SerializedName("sessionId")
    val sessionId: String,
    
    @SerializedName("userText")
    val userText: String,
    
    @SerializedName("checkpointId")
    val checkpointId: String? = null,
    
    @SerializedName("choiceId")
    val choiceId: String? = null
)

