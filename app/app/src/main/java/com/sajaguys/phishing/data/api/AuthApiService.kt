package com.sajaguys.phishing.data.api

import com.sajaguys.phishing.data.model.LoginResponse
import retrofit2.Response
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * 백엔드 API 호출을 위한 Retrofit 인터페이스
 */
interface AuthApiService {

    /**
     * 토큰 재발급 API
     * 백엔드의 AuthController.reissue()와 매칭
     */
    @POST("/api/v1/auth/reissue")
    suspend fun reissueToken(
        @Header("Authorization-Refresh") refreshToken: String
    ): Response<LoginResponse>

    /**
     * 로그아웃 API
     * 백엔드의 AuthController.logout()과 매칭
     */
    @POST("/api/v1/auth/logout")
    suspend fun logout(
        @Header("Authorization") accessToken: String
    ): Response<Void>
    
    /**
     * 카카오 로그인 API
     * @param kakaoAccessToken 카카오 액세스 토큰
     * @return 백엔드 JWT 토큰
     */
    @POST("/api/v1/auth/kakao")
    suspend fun loginWithKakao(
        @Header("Authorization") kakaoAccessToken: String
    ): Response<LoginResponse>
}