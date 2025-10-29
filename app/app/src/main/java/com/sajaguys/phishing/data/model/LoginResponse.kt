package com.sajaguys.phishing.data.model

import com.google.gson.annotations.SerializedName

/**
 * 백엔드 API에서 받아올 로그인 응답 모델
 * 백엔드의 LoginResponse.java와 매칭됨
 */
data class LoginResponse(
    // accessToken: 백엔드 API 호출할 때 사용하는 JWT 토큰 (짧은 만료 시간)
    @SerializedName("accessToken")
    val accessToken: String,

    // refreshToken: AccessToken 갱신할 때 사용하는 토큰 (긴 만료 시간)
    @SerializedName("refreshToken")
    val refreshToken: String
)