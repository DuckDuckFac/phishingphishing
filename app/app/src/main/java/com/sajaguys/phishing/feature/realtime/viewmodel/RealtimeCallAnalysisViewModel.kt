package com.sajaguys.phishing.feature.realtime.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.core.domain.model.CallAnalysisResult
import com.sajaguys.phishing.core.domain.repository.CallAnalysisRepository
import com.sajaguys.phishing.feature.realtime.state.RealtimeCallAnalysisUiState
import com.sajaguys.phishing.platform.call.CallAnalyzer
import com.sajaguys.phishing.wear.WatchMessenger
import com.sajaguys.phishing.wear.dismissWearAlert
import com.sajaguys.phishing.wear.notifyWearAlert
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 실시간 통화 분석 ViewModel
 * 서버에서 받은 분석 결과를 UI에 표시하고 워치에 동기화
 */
@HiltViewModel
class RealtimeCallAnalysisViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val callAnalysisRepository: CallAnalysisRepository,
    private val callAnalyzer: CallAnalyzer
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(RealtimeCallAnalysisUiState.initial())
    val uiState: StateFlow<RealtimeCallAnalysisUiState> = _uiState.asStateFlow()
    
    // 워치 메신저
    private val watchMessenger = WatchMessenger(context)
    
    init {
        // CallAnalyzer의 결과를 observe하여 UI 상태 업데이트
        callAnalyzer.analysisResult
            .onEach { result ->
                if (result != null) {
                    updateAnalysisResult(result)
                } else {
                    // 통화 종료 시 callId를 초기화하여 UI가 Home으로 이동하게 함
                    android.util.Log.i("RealtimeCallAnalysisVM", "🛑 분석 종료 감지 - UI 초기화")
                    _uiState.value = RealtimeCallAnalysisUiState.initial()
                    viewModelScope.launch {
                        dismissWatchAlert()
                    }
                }
            }
            .launchIn(viewModelScope)
    }
    
    /**
     * 분석 결과 업데이트
     * CallAnalyzer에서 호출하여 서버 응답 결과를 UI에 반영하고 워치에 동기화
     */
    fun updateAnalysisResult(result: Result<CallAnalysisResult>) {
        viewModelScope.launch {
            result.onSuccess { analysisResult ->
                android.util.Log.i("RealtimeCallAnalysisVM", "✅ UI 업데이트: 피싱=${analysisResult.isPhishing}, 신뢰도=${(analysisResult.confidence * 100).toInt()}%")
                
                _uiState.value = _uiState.value.copy(
                    currentResult = analysisResult,
                    snapshotCount = analysisResult.snapshotCount,
                    error = null,
                    isAnalyzing = false
                )
                
                // 워치에 분석 결과 전송
                sendToWatch(analysisResult)
            }.onFailure { error ->
                android.util.Log.e("RealtimeCallAnalysisVM", "❌ UI 업데이트 실패: ${error.message}")
                
                _uiState.value = _uiState.value.copy(
                    error = error.message ?: "분석 실패",
                    isAnalyzing = false
                )
            }
        }
    }
    
    /**
     * 워치에 분석 결과 전송
     * safe -> 안전 (SAFE)
     * low, medium -> 주의 (CAUTION)
     * high, critical -> 위험 (DANGER)
     */
    private suspend fun sendToWatch(result: CallAnalysisResult) {
        try {
            // riskLevel을 워치에서 인식할 수 있는 형식으로 변환
            val watchLevel = when (result.riskLevel.uppercase()) {
                "SAFE" -> "SAFE"
                "LOW" -> "CAUTION"
                "MEDIUM" -> "CAUTION"
                "HIGH" -> "DANGER"
                "CRITICAL" -> "DANGER"
                else -> "SAFE"
            }
            
            android.util.Log.i("RealtimeCallAnalysisVM", "📱 워치로 알림 전송: level=$watchLevel, riskLevel=${result.riskLevel}")
            
            notifyWearAlert(
                m = watchMessenger,
                level = watchLevel,
                reason = result.reason.ifEmpty { "통화 내용 분석 결과" }
            )
        } catch (e: Exception) {
            android.util.Log.e("RealtimeCallAnalysisVM", "❌ 워치 알림 전송 실패", e)
        }
    }
    
    /**
     * 워치 경고 화면 닫기
     */
    private suspend fun dismissWatchAlert() {
        try {
            android.util.Log.i("RealtimeCallAnalysisVM", "📱 워치 경고 화면 닫기 전송")
            dismissWearAlert(watchMessenger)
        } catch (e: Exception) {
            android.util.Log.e("RealtimeCallAnalysisVM", "❌ 워치 경고 화면 닫기 실패", e)
        }
    }
    
    /**
     * 분석 시작
     */
    fun startAnalysis(callId: String) {
        _uiState.value = _uiState.value.copy(
            callId = callId,
            isAnalyzing = true,
            error = null
        )
    }
    
    /**
     * 분석 종료
     */
    fun stopAnalysis() {
        _uiState.value = RealtimeCallAnalysisUiState.initial()
        viewModelScope.launch {
            dismissWatchAlert()
        }
    }
    
    /**
     * 에러 초기화
     */
    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}

