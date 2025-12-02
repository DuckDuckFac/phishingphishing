package com.sajaguys.phishing.feature.realtime.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.core.domain.model.RealtimeAnalysisResult
import com.sajaguys.phishing.core.domain.usecase.StartRealtimeAnalysisUseCase
import com.sajaguys.phishing.core.domain.usecase.StopRealtimeAnalysisUseCase
import com.sajaguys.phishing.feature.realtime.state.RealtimeMonitoringUiEffect
import com.sajaguys.phishing.feature.realtime.state.RealtimeMonitoringUiEvent
import com.sajaguys.phishing.feature.realtime.state.RealtimeMonitoringUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * 실시간 모니터링 ViewModel
 * UDF 패턴: StateFlow 기반 상태 관리
 */
@HiltViewModel
class RealtimeMonitoringViewModel @Inject constructor(
    private val startRealtimeAnalysisUseCase: StartRealtimeAnalysisUseCase,
    private val stopRealtimeAnalysisUseCase: StopRealtimeAnalysisUseCase
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(RealtimeMonitoringUiState.initial())
    val uiState = _uiState.asStateFlow()
    
    private val _uiEffect = Channel<RealtimeMonitoringUiEffect>()
    val uiEffect = _uiEffect.receiveAsFlow()
    
    private var previousRiskScore = 0f
    
    /**
     * UI 이벤트 처리
     */
    fun onEvent(event: RealtimeMonitoringUiEvent) {
        when (event) {
            is RealtimeMonitoringUiEvent.StartMonitoring -> {
                startMonitoring(event.recordingFile, event.callId)
            }
            is RealtimeMonitoringUiEvent.StopMonitoring -> {
                stopMonitoring()
            }
            is RealtimeMonitoringUiEvent.SelectRecordingFile -> {
                _uiState.value = _uiState.value.copy(
                    recordingFilePath = event.filePath
                )
            }
        }
    }
    
    /**
     * 실시간 모니터링 시작
     */
    private fun startMonitoring(recordingFile: File, callId: String) {
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(
                    isLoading = true,
                    error = null
                )
                
                // 파일 존재 확인
                if (!recordingFile.exists()) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = "녹음 파일이 존재하지 않습니다"
                    )
                    _uiEffect.send(RealtimeMonitoringUiEffect.ShowError("녹음 파일이 존재하지 않습니다"))
                    return@launch
                }
                
                _uiState.value = _uiState.value.copy(
                    isMonitoring = true,
                    isLoading = false,
                    callId = callId,
                    recordingFilePath = recordingFile.absolutePath
                )
                
                _uiEffect.send(RealtimeMonitoringUiEffect.ShowSuccess("실시간 모니터링 시작"))
                
                // 실시간 분석 시작 및 결과 수신
                startRealtimeAnalysisUseCase(recordingFile, callId)
                    .collect { result ->
                        handleAnalysisResult(result)
                    }
                    
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isMonitoring = false,
                    error = "모니터링 시작 실패: ${e.message}"
                )
                _uiEffect.send(RealtimeMonitoringUiEffect.ShowError("모니터링 시작 실패: ${e.message}"))
            }
        }
    }
    
    /**
     * 분석 결과 처리
     */
    private suspend fun handleAnalysisResult(result: Result<RealtimeAnalysisResult>) {
        if (result.isFailure) {
            val error = result.exceptionOrNull()?.message ?: "알 수 없는 오류"
            _uiState.value = _uiState.value.copy(
                error = error
            )
            _uiEffect.send(RealtimeMonitoringUiEffect.ShowError(error))
            return
        }
        
        val analysisResult = result.getOrNull() ?: return
        
        // UI 상태 업데이트
        _uiState.value = _uiState.value.copy(
            accumulatedText = analysisResult.accumulatedText,
            latestSegmentText = analysisResult.latestSegmentText,
            currentRiskScore = analysisResult.currentRiskScore,
            isPhishingSuspected = analysisResult.isPhishingSuspected,
            segmentCount = analysisResult.segmentCount,
            error = null
        )
        
        // 위험도가 임계값을 초과하면 알림
        if (analysisResult.isPhishingSuspected && 
            analysisResult.currentRiskScore > previousRiskScore) {
            _uiEffect.send(
                RealtimeMonitoringUiEffect.ShowPhishingAlert(analysisResult.currentRiskScore)
            )
        }
        
        previousRiskScore = analysisResult.currentRiskScore
    }
    
    /**
     * 실시간 모니터링 종료
     */
    private fun stopMonitoring() {
        viewModelScope.launch {
            try {
                stopRealtimeAnalysisUseCase()
                
                _uiState.value = _uiState.value.copy(
                    isMonitoring = false
                )
                
                previousRiskScore = 0f
                
                _uiEffect.send(RealtimeMonitoringUiEffect.ShowSuccess("모니터링 종료"))
                
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = "모니터링 종료 실패: ${e.message}"
                )
                _uiEffect.send(RealtimeMonitoringUiEffect.ShowError("모니터링 종료 실패: ${e.message}"))
            }
        }
    }
    
    override fun onCleared() {
        super.onCleared()
        // ViewModel이 파괴될 때 모니터링 종료
        viewModelScope.launch {
            stopRealtimeAnalysisUseCase()
        }
    }
}












