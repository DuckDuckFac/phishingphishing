package com.sajaguys.phishing.core.data.ml

import android.content.Context
import android.util.Log
import ai.onnxruntime.*
import com.sajaguys.phishing.core.domain.model.Stage1Result
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 1단계 모델: TF-IDF + Naive Bayes
 * 
 * 빠른 사전 필터링을 위한 경량 모델
 */
@Singleton
class Stage1Model @Inject constructor() {
    
    companion object {
        private const val TAG = "Stage1Model"
        private const val TFIDF_MODEL = "models/1stage/tfidf_vectorizer.onnx"
        private const val NB_MODEL = "models/1stage/nb_classifier.onnx"
        private const val VOCABULARY_FILE = "models/1stage/vocabulary.json"
    }
    
    private var environment: OrtEnvironment? = null
    private var tfidfSession: OrtSession? = null
    private var nbSession: OrtSession? = null
    private var vocabulary: Map<String, Int> = emptyMap()
    private var isInitialized = false
    
    /**
     * 모델 초기화
     */
    fun init(context: Context) {
        if (isInitialized) return
        
        try {
            Log.i(TAG, "1단계 모델 초기화 시작...")
            
            // ONNX Runtime 환경 초기화
            environment = OrtEnvironment.getEnvironment()
            
            // 어휘 사전 로드
            loadVocabulary(context)
            
            // TF-IDF 모델 로드
            loadTfidfModel(context)
            
            // Naive Bayes 모델 로드
            loadNBModel(context)
            
            isInitialized = true
            Log.i(TAG, "✓ 1단계 모델 로드 완료")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ 1단계 모델 로드 실패: ${e.message}", e)
            throw RuntimeException("Stage1Model 초기화 실패", e)
        }
    }
    
    /**
     * 어휘 사전 로드
     */
    private fun loadVocabulary(context: Context) {
        try {
            val json = context.assets.open(VOCABULARY_FILE)
                .bufferedReader().use { it.readText() }
            
            val jsonObject = JSONObject(json)
            vocabulary = jsonObject.keys().asSequence()
                .associateWith { jsonObject.getInt(it) }
            
            Log.d(TAG, "✓ 어휘 사전 로드 완료 - 크기: ${vocabulary.size}")
        } catch (e: Exception) {
            Log.e(TAG, "어휘 사전 로드 실패: ${e.message}", e)
            // 폴백: 기존 TfidfPreprocessor 사용
            Log.w(TAG, "기존 전처리기로 폴백")
        }
    }
    
    /**
     * TF-IDF 모델 로드
     */
    private fun loadTfidfModel(context: Context) {
        try {
            val modelBytes = context.assets.open(TFIDF_MODEL).readBytes()
            val sessionOptions = OrtSession.SessionOptions()
            
            tfidfSession = environment?.createSession(modelBytes, sessionOptions)
            Log.d(TAG, "✓ TF-IDF 모델 로드 완료")
        } catch (e: Exception) {
            Log.e(TAG, "TF-IDF 모델 로드 실패: ${e.message}", e)
            // 폴백: 기존 TfidfPreprocessor 사용
        }
    }
    
    /**
     * Naive Bayes 모델 로드
     */
    private fun loadNBModel(context: Context) {
        try {
            val modelBytes = context.assets.open(NB_MODEL).readBytes()
            val sessionOptions = OrtSession.SessionOptions()
            
            nbSession = environment?.createSession(modelBytes, sessionOptions)
            Log.d(TAG, "✓ NB 모델 로드 완료")
        } catch (e: Exception) {
            Log.e(TAG, "NB 모델 로드 실패: ${e.message}", e)
            throw RuntimeException("NB 모델 로드 실패", e)
        }
    }
    
    /**
     * 1단계 예측 실행
     * 
     * @param text 입력 텍스트
     * @param tfidfPreprocessor 기존 전처리기 (폴백용)
     * @return Stage1Result
     */
    fun predict(text: String, tfidfPreprocessor: TfidfPreprocessor? = null): Stage1Result {
        if (!isInitialized) {
            throw IllegalStateException("Stage1Model이 초기화되지 않았습니다. init()을 먼저 호출하세요.")
        }
        
        val startTime = System.currentTimeMillis()
        
        return try {
            // TF-IDF 벡터화
            val tfidfVector = if (tfidfSession != null) {
                transformTfidf(text)
            } else {
                // 폴백: 기존 전처리기 사용
                tfidfPreprocessor?.transform(text) ?: throw IllegalStateException("TF-IDF 전처리 불가")
            }
            
            // Naive Bayes 예측
            val phishingProb = predictWithNB(tfidfVector)
            
            // 의심 단어 추출
            val attentionWords = extractAttentionWords(text, tfidfVector)
            
            val processingTime = System.currentTimeMillis() - startTime
            Log.d(TAG, "1단계 예측 완료: ${phishingProb.toInt()}% (${processingTime}ms)")
            
            Stage1Result(
                phishingProbability = phishingProb,
                attentionWords = attentionWords,
                processingTimeMs = processingTime
            )
            
        } catch (e: Exception) {
            Log.e(TAG, "1단계 예측 실패: ${e.message}", e)
            Stage1Result(
                phishingProbability = 50f,
                attentionWords = emptyList(),
                processingTimeMs = System.currentTimeMillis() - startTime
            )
        }
    }
    
    /**
     * TF-IDF 벡터화
     */
    private fun transformTfidf(text: String): FloatArray {
        return try {
            val session = tfidfSession ?: return FloatArray(vocabulary.size)
            
            // 텍스트를 토큰화
            val tokenRegex = Regex("\\b[가-힣a-zA-Z0-9]{2,}\\b")
            val tokens = tokenRegex.findAll(text.lowercase())
                .map { it.value }
                .toList()
            
            // TF 계산
            val termFrequencies = tokens.groupingBy { it }.eachCount()
            
            // TF-IDF 벡터 생성
            val tfidfVector = FloatArray(vocabulary.size)
            for ((word, tf) in termFrequencies) {
                val wordIndex = vocabulary[word]
                if (wordIndex != null && wordIndex < tfidfVector.size) {
                    tfidfVector[wordIndex] = tf.toFloat()
                }
            }
            
            tfidfVector
            
        } catch (e: Exception) {
            Log.e(TAG, "TF-IDF 변환 실패: ${e.message}", e)
            FloatArray(vocabulary.size)
        }
    }
    
    /**
     * Naive Bayes 예측
     */
    private fun predictWithNB(tfidfVector: FloatArray): Float {
        return try {
            val session = nbSession ?: return 50f
            val env = environment ?: return 50f
            
            // 입력 텐서 생성
            val inputTensor = OnnxTensor.createTensor(
                env,
                java.nio.FloatBuffer.wrap(tfidfVector),
                longArrayOf(1, tfidfVector.size.toLong())
            )
            
            // 추론 실행
            val inputName = session.inputNames.firstOrNull() ?: "input_vector"
            val results = session.run(mapOf(inputName to inputTensor))
            
            // 출력 파싱
            val outputNames = session.outputNames.toList()
            val probName = outputNames.firstOrNull { 
                it.contains("prob", ignoreCase = true) || it.contains("logit", ignoreCase = true)
            } ?: outputNames.lastOrNull() ?: outputNames[0]
            
            val probOptional = results.get(probName)
            val probValue = probOptional.get()
            
            // 확률 추출
            val probMap = parseProbability(probValue)
            val phishingProb = probMap[1L] ?: probMap.values.lastOrNull() ?: 0.5f
            
            // 리소스 정리
            inputTensor.close()
            results.close()
            
            // 백분율로 변환
            (phishingProb * 100).coerceIn(0f, 100f)
            
        } catch (e: Exception) {
            Log.e(TAG, "NB 예측 실패: ${e.message}", e)
            50f
        }
    }
    
    /**
     * 확률 파싱
     */
    private fun parseProbability(value: Any?): Map<Long, Float> {
        return try {
            when (value) {
                is OnnxMap -> {
                    val map = value.value as Map<*, *>
                    map.entries.associate { (k, v) ->
                        val key = when (k) {
                            is Number -> k.toLong()
                            is String -> k.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        val floatValue = when (v) {
                            is Float -> v
                            is Double -> v.toFloat()
                            is Number -> v.toFloat()
                            else -> 0f
                        }
                        key to floatValue
                    }
                }
                is OnnxTensor -> {
                    val tensorValue = value.value
                    val floatArray = when (tensorValue) {
                        is FloatArray -> tensorValue
                        is Array<*> -> {
                            @Suppress("UNCHECKED_CAST")
                            (tensorValue as? Array<FloatArray>)?.firstOrNull() ?: floatArrayOf(0f, 0.5f)
                        }
                        else -> floatArrayOf(0f, 0.5f)
                    }
                    floatArray.indices.associate { i -> i.toLong() to floatArray[i] }
                }
                is OnnxSequence -> {
                    val list = value.value as List<*>
                    val first = list.firstOrNull()
                    parseProbability(first)
                }
                else -> mapOf(0L to 0.5f, 1L to 0.5f)
            }
        } catch (e: Exception) {
            Log.e(TAG, "확률 파싱 실패: ${e.message}", e)
            mapOf(0L to 0.5f, 1L to 0.5f)
        }
    }
    
    /**
     * 상위 의심 단어 추출
     */
    private fun extractAttentionWords(text: String, tfidfVector: FloatArray): List<String> {
        return try {
            val wordScores = mutableListOf<Pair<String, Float>>()
            
            vocabulary.forEach { (word, idx) ->
                if (idx < tfidfVector.size && tfidfVector[idx] > 0) {
                    wordScores.add(word to tfidfVector[idx])
                }
            }
            
            wordScores
                .sortedByDescending { it.second }
                .take(5)
                .map { it.first }
                
        } catch (e: Exception) {
            Log.e(TAG, "의심 단어 추출 실패: ${e.message}", e)
            emptyList()
        }
    }
    
    /**
     * 리소스 정리
     */
    fun release() {
        try {
            tfidfSession?.close()
            nbSession?.close()
            environment?.close()
            
            tfidfSession = null
            nbSession = null
            environment = null
            isInitialized = false
            
            Log.d(TAG, "✓ 1단계 모델 리소스 정리 완료")
        } catch (e: Exception) {
            Log.e(TAG, "리소스 정리 실패: ${e.message}", e)
        }
    }
    
    /**
     * 준비 상태 확인
     */
    fun isReady(): Boolean = isInitialized && nbSession != null
}





