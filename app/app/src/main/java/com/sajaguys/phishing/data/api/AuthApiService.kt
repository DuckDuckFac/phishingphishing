package com.sajaguys.phishing.data.api

import com.sajaguys.phishing.data.model.LoginResponse
import com.sajaguys.phishing.data.model.SocialLoginRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * 백엔드 API 호출을 위한 Retrofit 인터페이스
 */
interface AuthApiService {

    /**
     * 소셜 로그인 API
     * 백엔드의 AuthController.socialLogin()과 매칭
     * @param request 소셜 로그인 요청 (provider, accessToken)
     * @return 백엔드 JWT 토큰
     */
    @POST("/login/oauth2/authorization/kakao")
    suspend fun socialLogin(
        @Body request: SocialLoginRequest
    ): Response<LoginResponse>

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
}