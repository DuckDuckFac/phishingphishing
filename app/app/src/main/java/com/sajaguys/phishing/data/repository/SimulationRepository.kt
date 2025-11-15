package com.sajaguys.phishing.data.repository

import com.sajaguys.phishing.data.api.SimulationApiService
import com.sajaguys.phishing.data.model.MessageRequest
import com.sajaguys.phishing.data.model.MessageResponse
import com.sajaguys.phishing.data.model.ScenarioItem
import com.sajaguys.phishing.data.model.ScenarioResponse
import com.sajaguys.phishing.data.model.SimulationReportResponse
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
    
    /**
     * 시뮬레이션 메시지 전송
     * @param accessToken JWT 액세스 토큰
     * @param sessionId 세션 ID
     * @param userText 사용자 메시지
     * @param checkpointId 체크포인트 ID (선택)
     * @param choiceId 선택지 ID (선택)
     * @return 메시지 응답
     */
    suspend fun sendMessage(
        accessToken: String,
        sessionId: String,
        userText: String,
        checkpointId: String? = null,
        choiceId: String? = null
    ): Response<MessageResponse> {
        val request = MessageRequest(
            sessionId = sessionId,
            userText = userText,
            checkpointId = checkpointId,
            choiceId = choiceId
        )
        return apiService.sendMessage("Bearer $accessToken", request)
    }
    
    /**
     * 시뮬레이션 리포트 조회
     * @param accessToken JWT 액세스 토큰
     * @param sessionId 세션 ID
     * @return 리포트 응답
     */
    suspend fun getReport(
        accessToken: String,
        sessionId: String
    ): Response<SimulationReportResponse> {
        return apiService.getReport("Bearer $accessToken", sessionId)
    }
}

