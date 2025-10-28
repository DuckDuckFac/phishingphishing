package com.sajaguys.phishing.data.repository

import com.sajaguys.phishing.data.api.AuthApiService
import com.sajaguys.phishing.data.model.LoginResponse
import retrofit2.Response

/**
 * 인증 관련 데이터를 관리하는 Repository
 * API 호출과 데이터 처리를 담당
 */
class AuthRepository(private val apiService: AuthApiService) {

    /**
     * 토큰 재발급
     * @param refreshToken 저장된 refresh token
     * @return 새로운 accessToken과 refreshToken
     */
    suspend fun reissueToken(refreshToken: String): Response<LoginResponse> {
        return apiService.reissueToken(refreshToken)
    }

    /**
     * 로그아웃
     * @param accessToken 현재 access token
     */
    suspend fun logout(accessToken: String): Response<Void> {
        return apiService.logout(accessToken)
    }
}