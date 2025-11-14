package com.sajaguys.phishing.data.repository

import com.sajaguys.phishing.data.api.SimulationApiService
import com.sajaguys.phishing.data.model.ScenarioItem
import com.sajaguys.phishing.data.model.ScenarioResponse
import com.sajaguys.phishing.data.model.StartSimulationRequest
import com.sajaguys.phishing.data.model.StartSimulationResponse
import retrofit2.Response

/**
 * 시뮬레이션 관련 데이터를 관리하는 Repository
 */
class SimulationRepository(
    private val apiService: SimulationApiService
) {

    /**
     * 시나리오 목록 조회
     * @param accessToken JWT 액세스 토큰
     * @return 시나리오 목록 응답
     */
    suspend fun getScenarios(accessToken: String): Response<ScenarioResponse> {
        return apiService.getScenarios("Bearer $accessToken")
    }
    
    /**
     * 시뮬레이션 시작
     * @param accessToken JWT 액세스 토큰
     * @param scenarioId 시나리오 ID
     * @return 시뮬레이션 시작 응답
     */
    suspend fun startSimulation(accessToken: String, scenarioId: String): Response<StartSimulationResponse> {
        val request = StartSimulationRequest(scenarioId)
        return apiService.startSimulation("Bearer $accessToken", request)
    }
}

