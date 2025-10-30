package com.sajaguys.phishing.onnx

import android.content.Context
import ai.onnxruntime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * ONNX 분류 모델 voice_phishing_model.onnx 호출 헬퍼
 * 
 * [모델 I/O 스펙]
 * 입력:
 *   - name: input_text
 *   - shape: [N, 1] (배치, 1컬럼)
 *   - dtype: string
 *   - 설명: 문자열 리스트를 (N,1) 형태의 문자열 배열로 구성해 OnnxTensor로 전달
 * 
 * 출력:
 *   1) output_label
 *      - shape: [N]
 *      - dtype: int64
 *      - 의미: 각 샘플의 예측 라벨 ID (정수)
 *   2) output_probability
 *      - type: seq(map(int64, tensor(float)))
 *      - 의미: 길이 N의 시퀀스. 각 원소는 {labelId -> float 확률} 맵
 *      - Java/Kotlin ORT 표현: OnnxSequence → List<*> → 각 요소는 Map<Long, OnnxTensor>
 */
data class Result(
    val label: Long,
    val probs: Map<Long, Float>
)

object OnnxInferenceHelper {
    private var environment: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var isInitialized = false
    
    // 정책 상수
    private const val MAX_TEXT_LENGTH = 512
    
    /**
     * 모델 초기화
     * @param context Android Context
     * @param onnxAssetName assets 폴더의 모델 파일명 (기본값: "voice_phishing_model.onnx")
     */
    fun init(context: Context, onnxAssetName: String = "models/voice_phishing_model.onnx") {
        if (isReady()) return
        
        try {
            // 1. 모델을 filesDir로 복사
            val modelFile = copyModelToFilesDir(context, onnxAssetName)
            
            // 2. OrtEnvironment 생성
            environment = OrtEnvironment.getEnvironment()
            
            // 3. OrtSession 생성 (CPU 기본, 별도 EP 설정 불필요)
            val sessionOptions = OrtSession.SessionOptions()
            session = environment!!.createSession(modelFile.absolutePath, sessionOptions)
            
            isInitialized = true
            
                    android.util.Log.d("OnnxInferenceHelper", "모델 초기화 완료")
                    android.util.Log.d("OnnxInferenceHelper", "입력 이름들: ${session!!.inputNames}")
                    android.util.Log.d("OnnxInferenceHelper", "출력 이름들: ${session!!.outputNames}")
                    
                    // 모델 입력/출력 정보 상세 로깅
                    try {
                        val inputInfo = session!!.inputInfo
                        val outputInfo = session!!.outputInfo
                        android.util.Log.d("OnnxInferenceHelper", "입력 정보: $inputInfo")
                        android.util.Log.d("OnnxInferenceHelper", "출력 정보: $outputInfo")
                        
                        // 입력 타입 상세 확인
                        val inputTextInfo = inputInfo["input_text"]
                        android.util.Log.d("OnnxInferenceHelper", "input_text 정보: $inputTextInfo")
                        if (inputTextInfo != null) {
                            android.util.Log.d("OnnxInferenceHelper", "input_text 타입: ${inputTextInfo.javaClass.simpleName}")
                            android.util.Log.d("OnnxInferenceHelper", "input_text 상세: ${inputTextInfo.toString()}")
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("OnnxInferenceHelper", "모델 정보 조회 실패: ${e.message}")
                    }
            
        } catch (e: Exception) {
            android.util.Log.e("OnnxInferenceHelper", "모델 초기화 실패: ${e.message}", e)
            throw RuntimeException("ONNX 모델 초기화 실패", e)
        }
    }
    
    /**
     * 초기화 상태 확인
     */
    fun isReady(): Boolean = isInitialized && session != null
    
    /**
     * 동기 예측 (메인 스레드에서 호출 금지)
     * @param texts 분석할 텍스트 리스트
     * @return 예측 결과 리스트
     */
    fun predict(texts: List<String>): List<Result> {
        checkInitialized()
        
        if (texts.isEmpty()) {
            throw IllegalArgumentException("입력 텍스트 리스트가 비어있습니다")
        }
        
        return try {
            // 1. 입력 텍스트 전처리 (길이 제한)
            val processedTexts = texts.map { text ->
                if (text.length > MAX_TEXT_LENGTH) {
                    text.substring(0, MAX_TEXT_LENGTH)
                } else {
                    text
                }
            }
            
            // 2. 입력을 (N, 1) 형태의 문자열 배열로 변환
            val inputArray = processedTexts.map { arrayOf(it) }.toTypedArray()
            
                    android.util.Log.d("OnnxInferenceHelper", "입력 텍스트 개수: ${processedTexts.size}")
                    android.util.Log.d("OnnxInferenceHelper", "입력 배열 형태: ${inputArray.size}x${inputArray[0].size}")
                    android.util.Log.d("OnnxInferenceHelper", "첫 번째 텍스트: ${processedTexts.first()}")
                    android.util.Log.d("OnnxInferenceHelper", "입력 텍스트 해시: ${processedTexts.first().hashCode()}")
                    android.util.Log.d("OnnxInferenceHelper", "입력 텍스트 길이: ${processedTexts.first().length}")
                    android.util.Log.d("OnnxInferenceHelper", "입력 텍스트 바이트: ${processedTexts.first().toByteArray().contentToString()}")
            
            // 3. OnnxTensor 생성
            android.util.Log.d("OnnxInferenceHelper", "OnnxTensor 생성 시작...")
            val inputTensor = OnnxTensor.createTensor(
                environment!!,
                inputArray
            )
            android.util.Log.d("OnnxInferenceHelper", "OnnxTensor 생성 완료")
            
            // 4. 모델 실행
            android.util.Log.d("OnnxInferenceHelper", "모델 실행 시작...")
            val results = session!!.run(mapOf("input_text" to inputTensor))
            android.util.Log.d("OnnxInferenceHelper", "모델 실행 완료")
            
            // 5. 결과 파싱
            android.util.Log.d("OnnxInferenceHelper", "결과 파싱 시작...")
            val labels = results[0].value as LongArray
            android.util.Log.d("OnnxInferenceHelper", "라벨 파싱 완료: ${labels.contentToString()}")
            
            val probabilities = parseProbabilities(results[1].value)
            android.util.Log.d("OnnxInferenceHelper", "확률 파싱 완료: ${probabilities.size}개")
            
            // 6. 리소스 정리
            inputTensor.close()
            results.close()
            
            // 7. Result 객체 생성
            val finalResults = labels.mapIndexed { index, label ->
                Result(
                    label = label,
                    probs = probabilities[index]
                )
            }
            
            android.util.Log.d("OnnxInferenceHelper", "최종 결과 생성 완료: ${finalResults.size}개")
            finalResults
            
        } catch (e: Exception) {
            android.util.Log.e("OnnxInferenceHelper", "예측 실행 실패: ${e.message}", e)
            android.util.Log.e("OnnxInferenceHelper", "에러 스택트레이스:", e)
            throw RuntimeException("ONNX 예측 실행 실패", e)
        }
    }
    
    /**
     * 비동기 예측 (IO 스레드에서 실행)
     * @param texts 분석할 텍스트 리스트
     * @return 예측 결과 리스트
     */
    suspend fun predictAsync(texts: List<String>): List<Result> = withContext(Dispatchers.IO) {
        predict(texts)
    }
    
    /**
     * 리소스 정리
     */
    fun close() {
        try {
            session?.close()
            environment?.close()
            session = null
            environment = null
            isInitialized = false
            android.util.Log.d("OnnxInferenceHelper", "리소스 정리 완료")
        } catch (e: Exception) {
            android.util.Log.e("OnnxInferenceHelper", "리소스 정리 실패: ${e.message}", e)
        }
    }
    
    /**
     * 모델 파일을 assets에서 filesDir로 복사
     */
    private fun copyModelToFilesDir(context: Context, assetName: String): File {
        val modelFile = File(context.filesDir, "voice_phishing_model.onnx")
        
        if (!modelFile.exists()) {
            context.assets.open(assetName).use { inputStream ->
                FileOutputStream(modelFile).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
            android.util.Log.d("OnnxInferenceHelper", "모델 파일 복사 완료: ${modelFile.absolutePath}")
        }
        
        return modelFile
    }
    
    /**
     * 초기화 상태 확인
     */
    private fun checkInitialized() {
        if (!isReady()) {
            throw IllegalStateException("OnnxInferenceHelper가 초기화되지 않았습니다. init()을 먼저 호출하세요.")
        }
    }
    
    /**
     * output_probability 파싱
     * OnnxSequence → List<*> → Map<Long, *> 순회하여 확률값 추출
     */
    private fun parseProbabilities(probabilityValue: Any): List<Map<Long, Float>> {
        return try {
            android.util.Log.d("OnnxInferenceHelper", "prob value class: ${probabilityValue?.javaClass?.name}")
            
            // output_probability의 런타임 타입 분기 처리
            val batchList: List<*> = when (probabilityValue) {
                is OnnxValue -> {
                    val anyVal: Any? = probabilityValue.value
                    when (anyVal) {
                        is OnnxSequence -> {
                            @Suppress("UNCHECKED_CAST")
                            (anyVal.value as? List<*>) 
                                ?: error("Unexpected OnnxSequence.value: ${(anyVal.value)?.javaClass?.name}")
                        }
                        is List<*> -> {
                            anyVal                                      // ✅ 지금 로그에선 이 케이스
                        }
                        is OnnxMap -> {
                            // 혹시 단일 맵이 오는 특수 케이스 대응 (모델이 1배치만 반환하는 경우 등)
                            listOf(anyVal.value as Map<Long, *>)
                        }
                        else -> error("Unexpected output_probability value type: ${anyVal?.javaClass?.name}")
                    }
                }
                is OnnxSequence -> {
                    @Suppress("UNCHECKED_CAST")
                    (probabilityValue.value as? List<*>) 
                        ?: error("Unexpected OnnxSequence.value: ${(probabilityValue.value)?.javaClass?.name}")
                }
                is List<*> -> {
                    probabilityValue                                      // ✅ 지금 로그에선 이 케이스
                }
                is OnnxMap -> {
                    // 혹시 단일 맵이 오는 특수 케이스 대응 (모델이 1배치만 반환하는 경우 등)
                    listOf(probabilityValue.value as Map<Long, *>)
                }
                else -> error("Unexpected output_probability value type: ${probabilityValue?.javaClass?.name}")
            }
            
            android.util.Log.d("OnnxInferenceHelper", "prob entry[0] class: ${batchList.firstOrNull()?.javaClass?.name}")
            android.util.Log.d("OnnxInferenceHelper", "batchList size: ${batchList.size}")
            
            val results = ArrayList<Map<Long, Float>>(batchList.size)
            for (i in batchList.indices) {
                val entry = batchList[i]
                android.util.Log.d("OnnxInferenceHelper", "entry[$i] class: ${entry?.javaClass?.name}")
                android.util.Log.d("OnnxInferenceHelper", "entry[$i] content: $entry")
                
                @Suppress("UNCHECKED_CAST")
                val map: Map<Long, *> = when (entry) {
                    is Map<*, *> -> entry as Map<Long, *>
                    is OnnxMap   -> (entry.value as? Map<Long, *>) ?: emptyMap<Long, Any>()
                    else         -> error("Unexpected prob entry type at $i: ${entry?.javaClass?.name}")
                }

                android.util.Log.d("OnnxInferenceHelper", "map[$i] size: ${map.size}")
                android.util.Log.d("OnnxInferenceHelper", "map[$i] keys: ${map.keys}")
                android.util.Log.d("OnnxInferenceHelper", "map[$i] values: ${map.values}")

                val probMap = HashMap<Long, Float>(map.size)
                for ((labelId, v) in map) {
                    val floatValue = extractFloat(v)
                    android.util.Log.d("OnnxInferenceHelper", "labelId: $labelId, rawValue: $v, extractedFloat: $floatValue")
                    probMap[labelId] = floatValue
                }
                android.util.Log.d("OnnxInferenceHelper", "final probMap[$i]: $probMap")
                results.add(probMap)
            }
            
            results
        } catch (e: Exception) {
            android.util.Log.e("OnnxInferenceHelper", "확률 파싱 실패: ${e.message}", e)
            throw RuntimeException("확률 파싱 실패", e)
        }
    }
    
    /**
     * 다양한 타입에서 Float 값 추출
     */
    @Suppress("UNCHECKED_CAST")
    private fun extractFloat(anyTensor: Any?): Float {
        if (anyTensor == null) return 0f
        return when (anyTensor) {
            is OnnxTensor -> {
                val v = anyTensor.value
                when (v) {
                    is Float -> v
                    is Double -> v.toFloat()
                    is FloatArray -> v.firstOrNull() ?: 0f
                    is DoubleArray -> (v.firstOrNull() ?: 0.0).toFloat()
                    is Array<*> -> {
                        val first = v.firstOrNull()
                        when (first) {
                            is Float -> first
                            is Double -> first.toFloat()
                            is Number -> first.toFloat()
                            else -> 0f
                        }
                    }
                    is Number -> v.toFloat()
                    else -> 0f
                }
            }
            is Number -> anyTensor.toFloat()
            is FloatArray -> anyTensor.firstOrNull() ?: 0f
            is DoubleArray -> (anyTensor.firstOrNull() ?: 0.0).toFloat()
            else -> 0f
        }
    }
}

/**
 * 사용 예제:
 * 
 * 1. Application.onCreate()에서 초기화:
 * ```kotlin
 * class MyApplication : Application() {
 *     override fun onCreate() {
 *         super.onCreate()
 *         OnnxInferenceHelper.init(this)
 *     }
 * }
 * ```
 * 
 * 2. ViewModel/Repository에서 사용:
 * ```kotlin
 * class PhishingViewModel : ViewModel() {
 *     suspend fun analyzeTexts(texts: List<String>): List<Result> {
 *         return OnnxInferenceHelper.predictAsync(texts)
 *     }
 * }
 * ```
 * 
 * 3. 결과 활용:
 * ```kotlin
 * val results = OnnxInferenceHelper.predictAsync(listOf("피싱 텍스트", "정상 텍스트"))
 * results.forEach { result ->
 *     println("라벨: ${result.label}, 확률: ${result.probs}")
 * }
 * ```
 */
