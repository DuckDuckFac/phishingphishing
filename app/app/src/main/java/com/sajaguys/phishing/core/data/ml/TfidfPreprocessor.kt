package com.sajaguys.phishing.core.data.ml

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.sqrt

/**
 * TF-IDF 전처리기
 * 텍스트를 TF-IDF 벡터로 변환하는 클래스
 */
class TfidfPreprocessor(private val context: Context) {
    
    private var vocabulary: Map<String, Int> = emptyMap()
    private var idfValues: FloatArray = floatArrayOf()
    private var isInitialized = false
    
    /**
     * 초기화 - JSON 파일들에서 단어 사전과 IDF 값들을 로드
     */
    fun init() {
        if (isInitialized) return
        
        try {
            // 1. 단어 사전 로드
            val vocabJson = context.assets.open("models/naivebayes/tfidf_vocab.json").bufferedReader().use { it.readText() }
            val vocabObj = JSONObject(vocabJson)
            vocabulary = vocabObj.keys().asSequence().associateWith { vocabObj.getInt(it) }
            
            // 2. IDF 값들 로드
            val idfJson = context.assets.open("models/naivebayes/tfidf_idf.json").bufferedReader().use { it.readText() }
            val idfArray = JSONArray(idfJson)
            idfValues = FloatArray(idfArray.length()) { i -> idfArray.getDouble(i).toFloat() }
            
            isInitialized = true
            
            Log.d("TfidfPreprocessor", "초기화 완료 - 단어 수: ${vocabulary.size}, IDF 차원: ${idfValues.size}")
            
        } catch (e: Exception) {
            Log.e("TfidfPreprocessor", "초기화 실패: ${e.message}", e)
            throw RuntimeException("TF-IDF 전처리기 초기화 실패", e)
        }
    }
    
    /**
     * 텍스트를 TF-IDF 벡터로 변환
     * @param text 입력 텍스트
     * @return TF-IDF 벡터 (FloatArray)
     */
    fun transform(text: String): FloatArray {
        if (!isInitialized) {
            throw IllegalStateException("TfidfPreprocessor가 초기화되지 않았습니다. init()을 먼저 호출하세요.")
        }
        
        // 1. 토큰화: 한글, 영문, 숫자 포함 2글자 이상 단어 추출
        val tokenRegex = Regex("\\b[가-힣a-zA-Z0-9]{2,}\\b")
        val tokens = tokenRegex.findAll(text.lowercase())
            .map { it.value }
            .toList()
        
        Log.d("TfidfPreprocessor", "토큰화 결과: ${tokens.take(10)}... (총 ${tokens.size}개)")
        
        // 2. TF 계산: 각 단어의 등장 횟수
        val termFrequencies = tokens.groupingBy { it }.eachCount()
        
        // 3. TF-IDF 벡터 생성
        val tfidfVector = FloatArray(vocabulary.size)
        
        for ((word, tf) in termFrequencies) {
            val wordIndex = vocabulary[word]
            if (wordIndex != null && wordIndex < idfValues.size) {
                val tfidf = tf.toFloat() * idfValues[wordIndex]
                tfidfVector[wordIndex] = tfidf
            }
        }
        
        // nnz (0이 아닌 항목 개수) 및 상위 값들 로깅
        val nonZeroIndices = tfidfVector.indices.filter { tfidfVector[it] != 0f }
        val nnz = nonZeroIndices.size
        val topValues = nonZeroIndices
            .map { it to tfidfVector[it] }
            .sortedByDescending { it.second }
            .take(5)
        
        Log.d("TfidfPreprocessor", "TF-IDF 벡터 생성 완료 - 차원: ${tfidfVector.size}, nnz: $nnz")
        Log.d("TfidfPreprocessor", "상위 5개 값: $topValues")
        
        // 4. L2 정규화
        val norm = sqrt(tfidfVector.sumOf { it.toDouble() * it.toDouble() }).toFloat()
        if (norm > 0) {
            for (i in tfidfVector.indices) {
                tfidfVector[i] /= norm
            }
        }
        
        Log.d("TfidfPreprocessor", "L2 정규화 완료 - norm: $norm")
        
        return tfidfVector
    }
    
    /**
     * 초기화 상태 확인
     */
    fun isReady(): Boolean = isInitialized
}
