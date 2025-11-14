package com.sajaguys.phishing.feature.simulation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.auth.TokenManager
import com.sajaguys.phishing.data.model.ScenarioItem
import com.sajaguys.phishing.data.repository.SimulationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 시뮬레이션 카테고리 선택 화면 ViewModel
 */
@HiltViewModel
class SimulationConsentViewModel @Inject constructor(
    private val simulationRepository: SimulationRepository,
    private val tokenManager: TokenManager
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(SimulationConsentUiState())
    val uiState = _uiState.asStateFlow()
    
    init {
        loadScenarios()
    }
    
    /**
     * 시나리오 목록 로드
     */
    private fun loadScenarios() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            
            try {
                val accessToken = tokenManager.getAccessToken()
                if (accessToken == null) {
                    _uiState.update { 
                        it.copy(
                            isLoading = false,
                            error = "로그인이 필요합니다"
                        ) 
                    }
                    return@launch
                }
                
                val response = simulationRepository.getScenarios(accessToken)
                
                if (response.isSuccessful && response.body() != null) {
                    _uiState.update { 
                        it.copy(
                            scenarios = response.body()!!.items,
                            isLoading = false,
                            error = null
                        ) 
                    }
                } else {
                    _uiState.update { 
                        it.copy(
                            isLoading = false,
                            error = "시나리오 목록을 불러오는데 실패했습니다"
                        ) 
                    }
                }
            } catch (e: Exception) {
                val errorMessage = when {
                    e.message?.contains("Unable to resolve host") == true || 
                    e.message?.contains("No address associated with hostname") == true -> {
                        "서버에 연결할 수 없습니다.\n네트워크 연결을 확인해주세요."
                    }
                    e.message?.contains("timeout") == true || 
                    e.message?.contains("Timeout") == true -> {
                        "서버 응답 시간이 초과되었습니다.\n잠시 후 다시 시도해주세요."
                    }
                    e.message?.contains("Failed to connect") == true -> {
                        "서버에 연결할 수 없습니다.\n서버 주소를 확인해주세요."
                    }
                    else -> {
                        e.message ?: "알 수 없는 오류가 발생했습니다"
                    }
                }
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        error = errorMessage
                    ) 
                }
            }
        }
    }
    
    /**
     * 시나리오 선택
     */
    fun selectScenario(scenario: ScenarioItem) {
        _uiState.update { it.copy(selectedScenario = scenario) }
    }
    
    /**
     * 시나리오 목록 다시 로드
     */
    fun retryLoadScenarios() {
        loadScenarios()
    }
    
    /**
     * 시뮬레이션 시작
     */
    fun startSimulation(
        scenarioId: String,
        onSuccess: (String, String) -> Unit, // sessionId, openingLines
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { 
                it.copy(
                    isStarting = true,
                    startError = null
                ) 
            }
            
            try {
                val accessToken = tokenManager.getAccessToken()
                if (accessToken == null) {
                    val errorMsg = "로그인이 필요합니다"
                    _uiState.update { 
                        it.copy(
                            isStarting = false,
                            startError = errorMsg
                        ) 
                    }
                    onError(errorMsg)
                    return@launch
                }
                
                val response = simulationRepository.startSimulation(accessToken, scenarioId)
                
                if (response.isSuccessful && response.body() != null) {
                    val responseBody = response.body()!!
                    val sessionId = responseBody.sessionId
                    val openingLines = responseBody.openingLines
                    _uiState.update { 
                        it.copy(
                            isStarting = false,
                            startError = null
                        ) 
                    }
                    onSuccess(sessionId, openingLines)
                } else {
                    val errorMsg = when (response.code()) {
                        400 -> "잘못된 요청입니다. 시나리오 ID를 확인해주세요."
                        404 -> "시나리오를 찾을 수 없습니다."
                        500 -> "서버 오류가 발생했습니다. 잠시 후 다시 시도해주세요."
                        else -> "시뮬레이션 시작에 실패했습니다."
                    }
                    _uiState.update { 
                        it.copy(
                            isStarting = false,
                            startError = errorMsg
                        ) 
                    }
                    onError(errorMsg)
                }
            } catch (e: Exception) {
                val errorMessage = when {
                    e.message?.contains("Unable to resolve host") == true || 
                    e.message?.contains("No address associated with hostname") == true -> {
                        "서버에 연결할 수 없습니다.\n네트워크 연결을 확인해주세요."
                    }
                    e.message?.contains("timeout") == true || 
                    e.message?.contains("Timeout") == true -> {
                        "서버 응답 시간이 초과되었습니다.\n잠시 후 다시 시도해주세요."
                    }
                    e.message?.contains("Failed to connect") == true -> {
                        "서버에 연결할 수 없습니다.\n서버 주소를 확인해주세요."
                    }
                    else -> {
                        e.message ?: "알 수 없는 오류가 발생했습니다"
                    }
                }
                _uiState.update { 
                    it.copy(
                        isStarting = false,
                        startError = errorMessage
                    ) 
                }
                onError(errorMessage)
            }
        }
    }
}

/**
 * 시뮬레이션 카테고리 선택 UI 상태
 */
data class SimulationConsentUiState(
    val scenarios: List<ScenarioItem> = emptyList(),
    val selectedScenario: ScenarioItem? = null,
    val isLoading: Boolean = false,
    val isStarting: Boolean = false,
    val error: String? = null,
    val startError: String? = null
)

