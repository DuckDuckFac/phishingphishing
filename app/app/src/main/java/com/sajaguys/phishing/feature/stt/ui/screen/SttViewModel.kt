package com.sajaguys.phishing.feature.stt.ui.screen

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sajaguys.phishing.core.domain.usecase.TranscribeAudioUseCase
import com.sajaguys.phishing.feature.stt.state.SttUiEvent
import com.sajaguys.phishing.feature.stt.state.SttUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * STT 화면 ViewModel
 */
@HiltViewModel
class SttViewModel @Inject constructor(
    private val transcribeAudioUseCase: TranscribeAudioUseCase,
    @ApplicationContext private val context: Context
) : ViewModel() {
    
    private val _state = MutableStateFlow(SttUiState())
    val state: StateFlow<SttUiState> = _state.asStateFlow()
    
    init {
        checkModelStatus()
    }
    
    fun onEvent(event: SttUiEvent) {
        when (event) {
            is SttUiEvent.TranscribeAudio -> transcribeAudio(event.audioFile)
            is SttUiEvent.LoadTestAudio -> loadTestAudio()
            is SttUiEvent.ClearResult -> clearResult()
        }
    }
    
    private fun checkModelStatus() {
        _state.update { it.copy(isModelLoaded = transcribeAudioUseCase.isModelLoaded()) }
    }
    
    private fun transcribeAudio(audioFile: File) {
        viewModelScope.launch {
            // 메모리 측정 시작
            val memoryBefore = getMemoryUsageMB()
            var peakMemory = memoryBefore
            
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            
            // 메모리 모니터링 코루틴
            val monitorJob = launch {
                while (true) {
                    kotlinx.coroutines.delay(100) // 100ms마다 체크
                    val currentMemory = getMemoryUsageMB()
                    if (currentMemory > peakMemory) {
                        peakMemory = currentMemory
                    }
                    _state.update { it.copy(memoryUsedMB = currentMemory, memoryPeakMB = peakMemory) }
                }
            }
            
            val result = transcribeAudioUseCase(audioFile)
            
            // 모니터링 종료
            monitorJob.cancel()
            val memoryAfter = getMemoryUsageMB()
            
            result.onSuccess { sttResult ->
                Log.d("SttViewModel", "Memory - Before: ${memoryBefore}MB, Peak: ${peakMemory}MB, After: ${memoryAfter}MB")
                _state.update { 
                    it.copy(
                        isLoading = false,
                        transcribedText = sttResult.text,
                        processingTimeMs = sttResult.durationMs,
                        isModelLoaded = true,
                        memoryUsedMB = memoryAfter,
                        memoryPeakMB = peakMemory
                    )
                }
            }
            
            result.onFailure { exception ->
                _state.update { 
                    it.copy(
                        isLoading = false,
                        errorMessage = exception.message ?: "알 수 없는 오류가 발생했습니다",
                        memoryUsedMB = memoryAfter,
                        memoryPeakMB = peakMemory
                    )
                }
            }
        }
    }
    
    private fun loadTestAudio() {
        viewModelScope.launch {
            try {
                // 실제 test-voice.wav 파일 사용 (assets에서 복사)
                val testFile = copyTestVoiceFromAssets()
                transcribeAudio(testFile)
            } catch (e: Exception) {
                _state.update { 
                    it.copy(errorMessage = "테스트 파일 로드 실패: ${e.message}")
                }
            }
        }
    }
    
    /**
     * assets에서 테스트 음성 파일 복사
     */
    private fun copyTestVoiceFromAssets(): File {
        val outputFile = File(context.cacheDir, "test-audio.wav")
        
        // normalized2.wav 파일 사용
        context.assets.open("stt/normalized2.wav").use { input ->
            outputFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        Log.d("SttViewModel", "Using test file: normalized2.wav")
        
        return outputFile
    }
    
    /**
     * 현재 메모리 사용량 측정 (MB)
     */
    private fun getMemoryUsageMB(): Float {
        val runtime = Runtime.getRuntime()
        val usedMemory = runtime.totalMemory() - runtime.freeMemory()
        return usedMemory / (1024f * 1024f)
    }
    
    private fun clearResult() {
        _state.update { 
            it.copy(
                transcribedText = "",
                errorMessage = null,
                processingTimeMs = 0
            )
        }
    }
    
}

