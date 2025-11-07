package com.sajaguys.phishing.core.data.ml

import android.content.Context
import android.util.Log
import com.sajaguys.phishing.core.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 피싱 탐지 통합 관리자
 * 
 * 1단계(TF-IDF + NB)와 2단계(LLM)를 조합하여 최종 판정
 */
@Singleton
class PhishingDetectionManager @Inject constructor(
    private val stage1Model: Stage1Model,
    private val stage2Model: Stage2Model,
    private val tfidfPreprocessor: TfidfPreprocessor
) {
    
    companion object {
        private const val TAG = "PhishingDetectionManager"
        
        // 가중치 설정
        private const val STAGE1_WEIGHT = 0.3f
        private const val STAGE2_WEIGHT = 0.7f
        
        // 임계값
        private const val PHISHING_THRESHOLD = 50f
    }
    
    private var isInitialized = false
    private var stage2Initialized = false
    private val stage2InitMutex = Mutex()
    private var contextRef: Context? = null
    
    /**
     * 초기화
     * 
     * ⚠️ Stage2는 무거우므로 여기서 초기화하지 않음 (지연 로딩)
     */
    fun init(context: Context) {
        if (isInitialized) return
        
        try {
            Log.i(TAG, "피싱 탐지 시스템 초기화 시작...")
            
            // Context 저장 (Stage2 지연 로딩용)
            contextRef = context.applicationContext
            
            // TF-IDF 전처리기 초기화
            tfidfPreprocessor.init()
            
            // 1단계 모델 초기화 (가벼움)
            stage1Model.init(context)
            
            // 2단계 모델은 지연 로딩 (사용 시점에 초기화)
            Log.i(TAG, "⏳ 2단계 LLM 모델은 첫 사용 시 자동 로드됩니다")
            
            isInitialized = true
            Log.i(TAG, "✅ 피싱 탐지 시스템 초기화 완료 (1단계만)")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ 초기화 실패: ${e.message}", e)
            throw RuntimeException("PhishingDetectionManager 초기화 실패", e)
        }
    }
    
    /**
     * Stage2 모델 지연 초기화
     * 
     * IO 스레드에서 안전하게 초기화
     */
    private suspend fun ensureStage2Initialized() {
        if (stage2Initialized) return
        
        stage2InitMutex.withLock {
            if (stage2Initialized) return
            
            withContext(Dispatchers.IO) {
                try {
                    Log.i(TAG, "🔥 2단계 LLM 모델 초기화 시작 (백그라운드)...")
                    val ctx = contextRef ?: throw IllegalStateException("Context not available")
                    
                    stage2Model.init(ctx)
                    stage2Initialized = true
                    
                    Log.i(TAG, "✅ 2단계 LLM 모델 준비 완료!")
                } catch (e: Exception) {
                    Log.e(TAG, "❌ 2단계 모델 초기화 실패: ${e.message}", e)
                    Log.w(TAG, "규칙 기반 폴백으로 계속 진행")
                    stage2Initialized = true  // 실패해도 재시도 방지
                }
            }
        }
    }
    
    /**
     * 피싱 탐지 메인 함수
     * 
     * @param inputText 분석할 텍스트
     * @return PhishingResult
     */
    suspend fun detectPhishing(inputText: String): PhishingResult {
        return withContext(Dispatchers.Default) {
            if (!isInitialized) {
                throw IllegalStateException("PhishingDetectionManager가 초기화되지 않았습니다. init()을 먼저 호출하세요.")
            }
            
            val overallStartTime = System.currentTimeMillis()
            val initialRam = getMemoryUsageMb()
            
            try {
                // 입력 검증
                val validatedText = validateInput(inputText)
                Log.d(TAG, "입력 텍스트 검증 완료 - 길이: ${validatedText.length}")
                
                // 1단계: TF-IDF + Naive Bayes
                val stage1Result = stage1Model.predict(validatedText, tfidfPreprocessor)
                Log.i(TAG, "1단계 완료 - 확률: ${stage1Result.phishingProbability}%, 시간: ${stage1Result.processingTimeMs}ms")

                // 2단계: LLM 기반 분석 (임시 비활성화)
                // TODO: Stage2 모델을 다시 사용하려면 아래 주석을 복원하세요.
//                ensureStage2Initialized()
//
//                val ctx = contextRef ?: throw IllegalStateException("Context not initialized")
//                val stage2Result = stage2Model.predict(
//                    ctx,
//                    validatedText,
//                    stage1Result.attentionWords,
//                    stage1Result.phishingProbability
//                )
//                Log.i(TAG, "2단계 완료 - 결과: ${stage2Result.result}, 신뢰도: ${stage2Result.confidence}%, 시간: ${stage2Result.processingTimeMs}ms")

                val stage2Result = Stage2Result(
                    result = "스킵",
                    confidence = stage1Result.phishingProbability.toInt(),
                    reason = "Stage2 모델 비활성화 (OOM 회피)",
                    processingTimeMs = 0
                )

                // 최종 판정: 1단계 결과만 사용
                val finalProb = stage1Result.phishingProbability

                val finalResult = if (finalProb >= PHISHING_THRESHOLD) "피싱" else "정상"

                val method = "1단계(${stage1Result.phishingProbability.toInt()}%)만 사용 (Stage2 비활성화)"

                // 성능 지표 수집
                val finalRam = getMemoryUsageMb()
                val totalTime = System.currentTimeMillis() - overallStartTime
                
                val result = PhishingResult(
                    isFinal = true,
                    stage1 = stage1Result,
                    stage2 = stage2Result,
                    final = FinalResult(
                        result = finalResult,
                        probability = finalProb,
                        method = method
                    ),
                    metrics = PerformanceMetrics(
                        totalTimeMs = totalTime,
                        ramUsedMb = finalRam - initialRam,
                        gpuUsedMb = 0f,
                        deviceType = "CPU"
                    )
                )
                
                Log.i(TAG, "✅ 최종 판정: $finalResult (${finalProb.toInt()}%) - 총 소요시간: ${totalTime}ms")
                result
                
            } catch (e: Exception) {
                Log.e(TAG, "❌ 피싱 탐지 실패: ${e.message}", e)
                createErrorResult(e, System.currentTimeMillis() - overallStartTime)
            }
        }
    }
    
    /**
     * 간단한 피싱 탐지 (1단계만 사용)
     * 
     * 빠른 응답이 필요한 경우 사용
     * 
     * @param inputText 분석할 텍스트
     * @return 피싱 확률 (0-100)
     */
    suspend fun detectPhishingQuick(inputText: String): Float {
        return withContext(Dispatchers.Default) {
            if (!isInitialized) {
                throw IllegalStateException("PhishingDetectionManager가 초기화되지 않았습니다.")
            }
            
            try {
                val validatedText = validateInput(inputText)
                val stage1Result = stage1Model.predict(validatedText, tfidfPreprocessor)
                stage1Result.phishingProbability
            } catch (e: Exception) {
                Log.e(TAG, "빠른 탐지 실패: ${e.message}", e)
                50f
            }
        }
    }
    
    /**
     * 입력 검증
     */
    private fun validateInput(text: String): String {
        if (text.isEmpty()) {
            throw IllegalArgumentException("입력 텍스트가 비어있습니다")
        }
        
        // 너무 긴 텍스트는 잘라냄
        return if (text.length > 4000) {
            Log.w(TAG, "텍스트가 너무 길어 4000자로 제한합니다")
            text.take(4000)
        } else {
            text
        }
    }
    
    /**
     * 메모리 사용량 조회 (MB)
     */
    private fun getMemoryUsageMb(): Float {
        return try {
            val runtime = Runtime.getRuntime()
            val usedMemory = (runtime.totalMemory() - runtime.freeMemory()) / 1048576L
            usedMemory.toFloat()
        } catch (e: Exception) {
            0f
        }
    }
    
    /**
     * 오류 결과 생성
     */
    private fun createErrorResult(e: Exception, timeMs: Long): PhishingResult {
        return PhishingResult(
            isFinal = true,
            stage1 = Stage1Result(),
            stage2 = Stage2Result(),
            final = FinalResult(
                result = "오류",
                probability = 0f,
                method = "오류: ${e.message}"
            ),
            metrics = PerformanceMetrics(
                totalTimeMs = timeMs,
                ramUsedMb = 0f,
                gpuUsedMb = 0f,
                deviceType = "ERROR"
            )
        )
    }
    
    /**
     * 리소스 정리
     */
    fun release() {
        try {
            stage1Model.release()
            stage2Model.release()
            isInitialized = false
            Log.i(TAG, "✓ 모든 리소스 정리 완료")
        } catch (e: Exception) {
            Log.e(TAG, "리소스 정리 실패: ${e.message}", e)
        }
    }
    
    /**
     * 준비 상태 확인
     */
    fun isReady(): Boolean = isInitialized && 
                            stage1Model.isReady() && 
                            stage2Model.isReady() && 
                            tfidfPreprocessor.isReady()
}

