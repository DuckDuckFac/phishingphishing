package com.sajaguys.phishing.feature.simulation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.auth.TokenManager
import com.sajaguys.phishing.data.repository.SimulationRepository
import com.sajaguys.phishing.feature.simulation.state.SimulationReportUiEffect
import com.sajaguys.phishing.feature.simulation.state.SimulationReportUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 시뮬레이션 리포트 ViewModel
 */
@HiltViewModel
class SimulationReportViewModel @Inject constructor(
    private val simulationRepository: SimulationRepository,
    private val tokenManager: TokenManager
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(SimulationReportUiState())
    val uiState = _uiState.asStateFlow()
    
    private val _uiEffect = Channel<SimulationReportUiEffect>()
    val uiEffect = _uiEffect.receiveAsFlow()
    
    fun loadReport(sessionId: String) {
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
                
                val response = simulationRepository.getReport(
                    accessToken = accessToken,
                    sessionId = sessionId
                )
                
                if (response.isSuccessful && response.body() != null) {
                    _uiState.update { 
                        it.copy(
                            isLoading = false,
                            report = response.body()!!
                        ) 
                    }
                } else {
                    val errorMsg = when (response.code()) {
                        404 -> "세션을 찾을 수 없습니다."
                        500 -> "서버 오류가 발생했습니다."
                        else -> "리포트를 불러올 수 없습니다."
                    }
                    _uiState.update { 
                        it.copy(
                            isLoading = false,
                            error = errorMsg
                        ) 
                    }
                    _uiEffect.send(SimulationReportUiEffect.ShowError(errorMsg))
                }
            } catch (e: Exception) {
                val errorMessage = when {
                    e.message?.contains("Unable to resolve host") == true -> 
                        "서버에 연결할 수 없습니다."
                    e.message?.contains("timeout") == true -> 
                        "서버 응답 시간이 초과되었습니다."
                    else -> e.message ?: "알 수 없는 오류가 발생했습니다"
                }
                _uiState.update { 
                    it.copy(
                        isLoading = false,
                        error = errorMessage
                    ) 
                }
                _uiEffect.send(SimulationReportUiEffect.ShowError(errorMessage))
            }
        }
    }
}

