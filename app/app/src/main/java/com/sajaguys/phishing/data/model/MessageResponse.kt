package com.sajaguys.phishing.data.model

import com.google.gson.annotations.SerializedName

/**
 * 시뮬레이션 메시지 응답 모델
 */
data class MessageResponse(
    val content: String,
    val event: String? = null,
    val report: Map<String, Any>? = null,
    
    @SerializedName("user_reaction")
    val userReaction: String? = null,
    
    @SerializedName("current_state")
    val currentState: String,
    
    @SerializedName("next_state")
    val nextState: String,
    
    val checkpoint: Map<String, Any>? = null,
    
    @SerializedName("input_locked")
    val inputLocked: Boolean? = null,
    
    @SerializedName("checkpoint_choice")
    val checkpointChoice: Map<String, Any>? = null
)

