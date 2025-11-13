package com.sajaguys.phishing.core.data.ml

import android.content.Context
import ai.onnxruntime.*
import android.util.Log
import java.nio.FloatBuffer
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PhishingOrtRunner @Inject constructor() {
    
    private var environment: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var tfidfPreprocessor: TfidfPreprocessor? = null
    private var isInitialized = false
    
    /**
     * 초기화
     */
    fun init(context: Context) {
        if (isInitialized) return
        
        try {
            // 1. TF-IDF 전처리기 초기화
            tfidfPreprocessor = TfidfPreprocessor(context)
            tfidfPreprocessor!!.init()
            
            // 2. ONNX 환경 및 세션 생성
            environment = OrtEnvironment.getEnvironment()
            val sessionOptions = OrtSession.SessionOptions()
            
            // 모델 파일을 assets에서 직접 로드
            val modelBytes = context.assets.open("models/naivebayes/nb_numeric_model.onnx").readBytes()
            session = environment!!.createSession(modelBytes, sessionOptions)
            
            isInitialized = true
            
            Log.d("PhishingOrtRunner", "초기화 완료")
            Log.d("PhishingOrtRunner", "입력 이름들: ${session!!.inputNames}")
            Log.d("PhishingOrtRunner", "출력 이름들: ${session!!.outputNames}")
            
        } catch (e: Exception) {
            Log.e("PhishingOrtRunner", "초기화 실패: ${e.message}", e)
            throw RuntimeException("PhishingOrtRunner 초기화 실패", e)
        }
    }
    
    /**
     * 텍스트를 입력받아 피싱 감지 수행
     * @param text 입력 텍스트
     * @return [라벨, 피싱 확률] 형태의 FloatArray
     */
    fun infer(text: String): FloatArray {
        if (!isInitialized) {
            throw IllegalStateException("PhishingOrtRunner가 초기화되지 않았습니다. init()을 먼저 호출하세요.")
        }
        
        return try {
            Log.d("PhishingOrtRunner", "입력 텍스트: $text")
            
            // 1. TF-IDF 전처리
            val tfidfVector = tfidfPreprocessor!!.transform(text)
            Log.d("PhishingOrtRunner", "TF-IDF 벡터 생성 완료 - 차원: ${tfidfVector.size}")
            
            // 2. ONNX 모델 추론
            val inputTensor = OnnxTensor.createTensor(
                environment!!,
                FloatBuffer.wrap(tfidfVector),
                longArrayOf(1, tfidfVector.size.toLong())
            )
            
            val results = session!!.run(mapOf("input_vector" to inputTensor))
            
            // 디버깅: 실제 출력 이름들 확인
            val outputNames = session!!.outputNames.toList()
            Log.d("PhishingOrtRunner", "실제 출력 이름들: $outputNames")
            
            // 출력 이름 매칭
            val labelName = outputNames.firstOrNull { 
                it.equals("output_label", true) || it.contains("label", true) 
            } ?: outputNames[0]
            
            val probName = outputNames.firstOrNull { 
                it.equals("output_probability", true) || it.contains("prob", true) || it.contains("logit", true) 
            } ?: outputNames.getOrNull(1) ?: outputNames[0]
            
            Log.d("PhishingOrtRunner", "사용할 출력 이름 - 라벨: $labelName, 확률: $probName")
            
            // 출력 타입 디버깅
            outputNames.forEach { name ->
                val optionalValue = results.get(name)
                if (optionalValue.isPresent) {
                    val value = optionalValue.get()
                    val type = when (value) {
                        is OnnxTensor -> "Tensor(${value.info.type}, shape=${value.info.shape?.contentToString()})"
                        is OnnxMap -> "Map"
                        else -> value?.javaClass?.simpleName ?: "null"
                    }
                    Log.d("PhishingOrtRunner", "출력 [$name] -> $type")
                } else {
                    Log.w("PhishingOrtRunner", "출력 [$name] -> 없음")
                }
            }
            
            // 3. 결과 파싱 (타입별 안전 처리)
            val labelOptional = results.get(labelName)
            val probOptional = results.get(probName)
            
            if (!labelOptional.isPresent || !probOptional.isPresent) {
                throw RuntimeException("모델 출력에서 필요한 값들을 찾을 수 없습니다. 출력 이름들: $outputNames")
            }
            
            val labelValue = labelOptional.get()
            val probValue = probOptional.get()
            
            // 라벨 파싱 (안전한 방식)
            val predictedLabel: Long = when (labelValue) {
                is OnnxTensor -> {
                    val lv = labelValue.value
                    when {
                        lv is LongArray -> lv[0]
                        lv is IntArray -> lv[0].toLong()
                        lv is Array<*> && lv.isNotEmpty() && lv[0] is String -> {
                            @Suppress("UNCHECKED_CAST")
                            val strArray = lv as Array<String>
                            strArray[0].toLongOrNull() ?: error("String label '${strArray[0]}' not int")
                        }
                        else -> error("Unexpected label tensor value: ${lv?.javaClass}")
                    }
                }
                else -> error("Label is not a tensor: ${labelValue?.javaClass?.simpleName}")
            }
            
            // 확률 파싱 (새로운 유틸리티 함수 사용)
            val probMap: Map<String, Float> = toProbMap(probValue)
            val probabilities: Map<Long, Float> = probMap.mapKeys { it.key.toLongOrNull() ?: 0L }
            
            Log.d("PhishingOrtRunner", "파싱된 라벨: $predictedLabel")
            Log.d("PhishingOrtRunner", "파싱된 확률: $probabilities")
            
            // 4. 리소스 정리
            inputTensor.close()
            results.close()
            
            // 5. 최종 결과 생성
            val phishingProb = probabilities[1L] ?: 0.0f
            val finalResult = floatArrayOf(predictedLabel.toFloat(), phishingProb)
            
            Log.d("PhishingOrtRunner", "최종 결과: ${finalResult.contentToString()}")
            finalResult
            
        } catch (e: Exception) {
            Log.e("PhishingOrtRunner", "추론 실패: ${e.message}", e)
            throw RuntimeException("피싱 감지 추론 실패", e)
        }
    }
    
    /**
     * 확률 맵을 안전하게 파싱하는 유틸리티 함수
     */
    private fun toProbMap(any: Any?): Map<String, Float> {
        fun numToFloat(v: Any?): Float =
            when (v) {
                is Float -> v
                is Double -> v.toFloat()
                is Number -> v.toFloat()
                else -> error("Unsupported prob value type: ${v?.javaClass}")
            }

        fun normalizeMap(m: Map<*, *>): Map<String, Float> =
            m.entries.associate { (k, v) ->
                val key = when (k) {
                    null -> error("Null key in prob map")
                    is String -> k
                    is Number -> k.toLong().toString() // Long/Int 키 안전 변환
                    else -> k.toString()
                }
                key to numToFloat(v)
            }

        return when (any) {
            is OnnxMap -> normalizeMap(any.value as Map<*, *>)
            is Map<*, *> -> normalizeMap(any)
            is OnnxTensor -> {
                // zipmap=False 인 경우: (1 x C) 텐서
                val v = any.value
                val arr: FloatArray = when {
                    v is FloatArray -> v
                    v is Array<*> && v.isNotEmpty() && v[0] is FloatArray -> {
                        @Suppress("UNCHECKED_CAST")
                        (v as Array<FloatArray>)[0]
                    }
                    else -> error("Unexpected tensor value: ${v?.javaClass}")
                }
                arr.indices.associate { i -> i.toString() to arr[i] }
            }
            is OnnxSequence -> {
                // zipmap=True 배치 출력: 보통 [Map<*,*>] 1개 들어있음
                val list = any.value as List<*>
                val first = list.firstOrNull()
                    ?: error("Empty OnnxSequence for probability")
                toProbMap(first)
            }
            else -> error("Unsupported prob container: ${any?.javaClass}")
        }
    }
    
    /**
     * 리소스 정리
     */
    fun close() {
        session?.close()
        environment?.close()
        session = null
        environment = null
        tfidfPreprocessor = null
        isInitialized = false
        Log.d("PhishingOrtRunner", "리소스 정리 완료")
    }
    
    /**
     * 초기화 상태 확인
     */
    fun isReady(): Boolean = isInitialized && session != null && tfidfPreprocessor?.isReady() == true
}
