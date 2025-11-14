package com.sajaguys.phishing.data.api

import com.sajaguys.phishing.data.model.ScenarioResponse
import com.sajaguys.phishing.data.model.StartSimulationRequest
import com.sajaguys.phishing.data.model.StartSimulationResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * 시뮬레이션 API 호출을 위한 Retrofit 인터페이스
 */
interface SimulationApiService {

    /**
     * 시나리오 목록 조회 API
     * @param accessToken JWT 액세스 토큰
     * @return 시나리오 목록
     */
    @GET("/api/v1/simulation/scenarios")
    suspend fun getScenarios(
        @Header("Authorization") accessToken: String
    ): Response<ScenarioResponse>
    
    /**
     * 시뮬레이션 시작 API
     * @param accessToken JWT 액세스 토큰
     * @param request 시뮬레이션 시작 요청
     * @return 시뮬레이션 시작 응답
     */
    @POST("/api/v1/simulation/start")
    suspend fun startSimulation(
        @Header("Authorization") accessToken: String,
        @Body request: StartSimulationRequest
    ): Response<StartSimulationResponse>
}


