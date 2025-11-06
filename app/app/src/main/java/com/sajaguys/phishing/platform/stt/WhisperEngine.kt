package com.sajaguys.phishing.platform.stt

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Whisper STT 엔진
 * 모델 로딩 및 음성 변환을 관리합니다
 */
class WhisperEngine(private val context: Context) {
    
    private var whisperContext: WhisperContext? = null
    private var isInitialized = false
    
    /**
     * 모델 초기화
     * @param modelFileName assets/stt/whisper.cpp/ 내의 모델 파일명
     */
    suspend fun initialize(modelFileName: String = DEFAULT_MODEL_NAME): Result<Unit> = 
        withContext(Dispatchers.IO) {
            try {
                if (isInitialized) {
                    Log.d(TAG, "Whisper engine already initialized")
                    return@withContext Result.success(Unit)
                }
                
                // Assets에서 모델 파일 복사
                val modelFile = WhisperContext.copyModelFromAssets(context, modelFileName)
                
                // Whisper context 생성
                whisperContext = WhisperContext.createContext(modelFile.absolutePath)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Failed to create Whisper context")
                    )
                
                isInitialized = true
                Log.d(TAG, "Whisper engine initialized successfully")
                Result.success(Unit)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize Whisper engine", e)
                Result.failure(e)
            }
        }
    
    /**
     * 음성 파일을 텍스트로 변환
     * @param audioFile WAV 파일
     * @return 변환된 텍스트
     */
    suspend fun transcribe(audioFile: File): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (!isInitialized) {
                return@withContext Result.failure(
                    IllegalStateException("Whisper engine not initialized")
                )
            }
            
            val text = whisperContext?.transcribeAudio(audioFile)
                ?: return@withContext Result.failure(
                    IllegalStateException("Whisper context is null")
                )
            
            Log.d(TAG, "Transcription completed: ${text.take(50)}...")
            Result.success(text)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to transcribe audio", e)
            Result.failure(e)
        }
    }
    
    /**
     * 리소스 해제
     */
    fun release() {
        whisperContext?.release()
        whisperContext = null
        isInitialized = false
        Log.d(TAG, "Whisper engine released")
    }
    
    fun isModelLoaded(): Boolean = isInitialized
    
    companion object {
        private const val TAG = "WhisperEngine"
        // Small 모델 사용
        private const val DEFAULT_MODEL_NAME = "ggml-small-q5_1.bin"
    }
}

