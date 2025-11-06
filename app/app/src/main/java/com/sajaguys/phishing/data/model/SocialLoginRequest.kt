package com.sajaguys.phishing.data.model

import com.google.gson.annotations.SerializedName

/**
 * 소셜 로그인 요청 모델
 * 백엔드의 SocialLoginRequest.java와 매칭됨
 */
data class SocialLoginRequest(
    @SerializedName("provider")
    val provider: String,
    
    @SerializedName("accessToken")
    val accessToken: String
)


