package com.sajaguys.phishing.data.model

import com.google.gson.annotations.SerializedName

/**
 * 소셜 로그인 요청 모델
 * 백엔드 API 명세에 맞춘 요청 모델
 */
data class SocialLoginRequest(
    @SerializedName("kakaoAccessToken")
    val kakaoAccessToken: String,
    
    @SerializedName("provider")
    val provider: String
)


