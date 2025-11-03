package com.sajaguys.phishing.core.data.repository

import android.content.Context
import com.sajaguys.phishing.core.domain.model.SttResult
import com.sajaguys.phishing.core.domain.repository.SttRepository
import com.sajaguys.phishing.platform.stt.WhisperEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * STT Repository 구현체
 * Whisper 엔진을 사용하여 음성을 텍스트로 변환합니다
 */
@Singleton
class SttRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : SttRepository {
    
    private val whisperEngine = WhisperEngine(context)
    
    override suspend fun transcribeAudio(audioFile: File): Result<SttResult> = 
        withContext(Dispatchers.IO) {
            try {
                // 모델이 로드되지 않았으면 초기화
                if (!whisperEngine.isModelLoaded()) {
                    val initResult = whisperEngine.initialize()
                    if (initResult.isFailure) {
                        return@withContext Result.failure(
                            initResult.exceptionOrNull() ?: Exception("Failed to initialize model")
                        )
                    }
                }
                
                val startTime = System.currentTimeMillis()
                
                // 음성 변환
                val transcribeResult = whisperEngine.transcribe(audioFile)
                if (transcribeResult.isFailure) {
                    return@withContext Result.failure(
                        transcribeResult.exceptionOrNull() ?: Exception("Failed to transcribe audio")
                    )
                }
                
                val durationMs = System.currentTimeMillis() - startTime
                val text = transcribeResult.getOrThrow()
                
                val result = SttResult(
                    text = text,
                    language = "ko", // Whisper는 자동 언어 감지 지원
                    confidence = 0f, // Whisper.cpp 기본 구현에서는 confidence 제공 안함
                    durationMs = durationMs
                )
                
                Result.success(result)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    
    override fun isModelLoaded(): Boolean = whisperEngine.isModelLoaded()
    
    /**
     * 리소스 정리
     */
    fun release() {
        whisperEngine.release()
    }
}



