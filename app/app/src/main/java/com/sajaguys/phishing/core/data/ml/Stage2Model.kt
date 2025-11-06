package com.sajaguys.phishing.core.data.ml

import android.content.Context
import android.util.Log
import ai.onnxruntime.*
import com.sajaguys.phishing.core.domain.model.Stage2Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ONNX Result 수명 관리 래퍼
 * 
 * Result를 안전하게 관리하여 메모리 누수 방지
 * ⚠️ Result를 직접 보관해야 present.*가 유효하게 유지됨
 */
private class ResultHolder(
    val result: OrtSession.Result,
    val kvCache: Map<String, OnnxValue>
) {
    fun close() {
        // Result를 닫으면 그 안의 present.*도 함께 닫힘
        try {
            result.close()
        } catch (e: Exception) {
            // Already closed 무시
        }
    }
}

/**
 * 2단계 모델: Kanana LLM (ONNX)
 * 
 * ✅ Stage1 결과를 받아서 LLM으로 정교하게 분석
 * ✅ model.safetensors → model_quantized.onnx 변환 후 사용
 * ✅ 순수 온디바이스 실행!
 * ✅ 메모리 안전 패턴 적용
 */
@Singleton
class Stage2Model @Inject constructor() {
    
    companion object {
        private const val TAG = "Stage2Model"
        private const val LLM_MODEL = "models/2stage/model_quantized.onnx"
        private const val TOKENIZER_FILE = "models/2stage/tokenizer.json"
        private const val CONFIG_FILE = "models/2stage/config.json"
        private const val PROMPT_TEMPLATE = "models/prompts/prompt_template.txt"  // 경로 수정!
        private const val PHISHING_THRESHOLD = 70f
        private const val MAX_NEW_TOKENS = 200  // 실제로는 50으로 제한됨 (메모리 보호)
    }
    
    private var environment: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var promptTemplate: String = ""
    private var config: ModelConfig? = null
    
    // 재사용 버퍼 (메모리 절약)
    private var logitsScratch: FloatArray? = null
    private var isInitialized = false
    
    /**
     * 모델 초기화
     * 
     * ✅ HfTokenizer 사용으로 suspend 필요
     */
    suspend fun init(context: Context) {
        if (isInitialized) return
        
        try {
            Log.i(TAG, "🔥 2단계 LLM 모델 초기화 시작 (ONNX)...")
            
            // 1. ONNX Runtime 환경 초기화
            environment = OrtEnvironment.getEnvironment()
            
            // 2. Config 로드
            loadConfig(context)
            
            // 3. HfTokenizer 페어링 검증
            verifyTokenizer(context)
            
            // 4. 프롬프트 템플릿 로드
            loadPromptTemplate(context)
            
            // 5. LLM 모델 로드
            loadLLMModel(context)
            
            isInitialized = true
            
            Log.i(TAG, "✅ 2단계 LLM 모델 로드 완료!")
            Log.i(TAG, "  - ONNX 모델: model_quantized.onnx")
            Log.i(TAG, "  - Tokenizer: 사용 가능")
            Log.i(TAG, "  - 온디바이스 실행 준비 완료")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ 2단계 모델 로드 실패: ${e.message}", e)
            Log.w(TAG, "규칙 기반 폴백으로 전환")
            
            promptTemplate = """
                다음 메시지가 피싱인지 분석해주세요.
                
                의심 단어: {attention_words}
                
                메시지 내용:
                {input_text}
                
                피싱 여부를 판단하고 이유를 설명해주세요.
            """.trimIndent()
            
            isInitialized = true
        }
    }
    
    /**
     * Config 로드
     */
    private fun loadConfig(context: Context) {
        try {
            val configJson = context.assets.open(CONFIG_FILE)
                .bufferedReader().use { it.readText() }
            
            val json = JSONObject(configJson)
            config = ModelConfig(
                vocabSize = json.optInt("vocab_size", 32000),
                maxPositionEmbeddings = json.optInt("max_position_embeddings", 2048),
                hiddenSize = json.optInt("hidden_size", 4096),
                eosTokenId = json.optInt("eos_token_id", 2),
                bosTokenId = json.optInt("bos_token_id", 1),
                padTokenId = json.optInt("pad_token_id", 0)
            )
            
            Log.d(TAG, "✓ Config 로드 완료: vocab=${config?.vocabSize}, maxPos=${config?.maxPositionEmbeddings}, BOS=${config?.bosTokenId}, EOS=${config?.eosTokenId}, PAD=${config?.padTokenId}")
        } catch (e: Exception) {
            Log.e(TAG, "Config 로드 실패: ${e.message}", e)
        }
    }
    
    /**
     * LLM 모델 로드 (ONNX)
     * 
     * ⚠️ 큰 모델이므로 파일 경로로 직접 로드 (메모리 절약)
     */
    private fun loadLLMModel(context: Context) {
        try {
            Log.i(TAG, "📦 LLM ONNX 모델 준비 중...")
            
            // 1. assets → 내부 저장소로 복사 (스트리밍, 메모리 절약)
            val modelFile = File(context.filesDir, "models/llm_quantized.onnx")
            
            if (!modelFile.exists()) {
                Log.i(TAG, "모델 파일 복사 시작... (시간이 걸릴 수 있습니다)")
                copyAssetToFile(context, LLM_MODEL, modelFile)
                Log.i(TAG, "✓ 모델 파일 복사 완료: ${modelFile.length() / 1024 / 1024}MB")
            } else {
                Log.d(TAG, "기존 모델 파일 사용: ${modelFile.length() / 1024 / 1024}MB")
            }
            
            // 2. 파일 경로로 세션 생성 (메모리 최적화)
            val sessionOptions = OrtSession.SessionOptions()
            sessionOptions.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            sessionOptions.setIntraOpNumThreads(1)  // 메모리 압박 완화: 단일 스레드
            sessionOptions.setInterOpNumThreads(1)  // 메모리 압박 완화: 단일 스레드
            sessionOptions.setMemoryPatternOptimization(false)  // 피크 메모리 완화
            sessionOptions.setCPUArenaAllocator(false)  // CPU Arena 비활성화 (메모리 절약)
            
            session = environment?.createSession(modelFile.absolutePath, sessionOptions)
            
            Log.d(TAG, "✓ 세션 옵션: threads=1/1, memPattern=off, cpuArena=off (메모리 최적화)")
            
            Log.i(TAG, "✅ LLM 모델 로드 완료!")
            Log.d(TAG, "입력: ${session?.inputNames}")
            Log.d(TAG, "출력: ${session?.outputNames}")
            
            // 출력 상세 정보 덤프
            Log.e(TAG, "=== ONNX OUTPUTS 상세 정보 ===")
            session?.outputInfo?.forEach { (name, info) ->
                val ti = info as? TensorInfo
                val si = info as? SequenceInfo
                when {
                    ti != null -> Log.e(TAG, " - $name : Tensor ${ti.type} shape=${ti.shape.contentToString()}")
                    si != null -> Log.e(TAG, " - $name : Sequence elem=${si.sequenceOfMaps}")
                    else -> Log.e(TAG, " - $name : ${info.javaClass.simpleName}")
                }
            }
            Log.e(TAG, "=== END OUTPUTS ===")
            
            // 입력 상세 정보 덤프
            Log.e(TAG, "=== ONNX INPUTS 상세 정보 ===")
            session?.inputInfo?.forEach { (name, info) ->
                val ti = info as? TensorInfo
                when {
                    ti != null -> Log.e(TAG, " - $name : Tensor ${ti.type} shape=${ti.shape.contentToString()}")
                    else -> Log.e(TAG, " - $name : ${info.javaClass.simpleName}")
                }
            }
            Log.e(TAG, "=== END INPUTS ===")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ LLM 모델 로드 실패: ${e.message}", e)
            throw RuntimeException("LLM 모델 로드 실패", e)
        }
    }
    
    /**
     * Assets 파일을 내부 저장소로 스트리밍 복사
     * 
     * 메모리에 전체 로드하지 않고 버퍼링 방식으로 복사
     */
    private fun copyAssetToFile(context: Context, assetPath: String, destFile: File) {
        destFile.parentFile?.mkdirs()
        
        context.assets.open(assetPath).use { input ->
            destFile.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)  // 64KB 버퍼
                var bytesRead: Int
                var totalBytes = 0L
                
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                    totalBytes += bytesRead
                    
                    // 진행 상황 로깅 (매 10MB마다)
                    if (totalBytes % (10 * 1024 * 1024) == 0L) {
                        Log.d(TAG, "복사 중: ${totalBytes / 1024 / 1024}MB...")
                    }
                }
                
                output.flush()
                Log.d(TAG, "총 복사 완료: ${totalBytes / 1024 / 1024}MB")
            }
        }
    }
    
    /**
     * HfTokenizer 페어링 검증
     * 
     * ✅ Vocab 크기 일치 확인
     * ✅ Round-trip 테스트
     */
    private suspend fun verifyTokenizer(context: Context) {
        try {
            val cfg = config ?: throw IllegalStateException("Config must be loaded first")
            
            // 1. BpeTokenizer 초기화
            BpeTokenizer.initialize(context)
            
            // 2. Vocab 크기 확인
            val tokenizerVocabSize = BpeTokenizer.getVocabSize(context)
            if (tokenizerVocabSize != cfg.vocabSize) {
                Log.w(TAG, "⚠️ Vocab 크기 불일치: model=${cfg.vocabSize}, tokenizer=$tokenizerVocabSize")
                // 경고만 출력하고 계속 진행 (added_tokens 때문에 차이날 수 있음)
            }
            
            // 3. Round-trip 테스트
            val sanityOk = BpeTokenizer.sanityCheck(context)
            if (!sanityOk) {
                throw RuntimeException("BPE Tokenizer sanity check failed")
            }
            
            Log.i(TAG, "✅ BPE Tokenizer 검증 완료 (vocab=$tokenizerVocabSize)")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Tokenizer 검증 실패: ${e.message}", e)
            throw e
        }
    }
    
    /**
     * 프롬프트 템플릿 로드
     */
    private fun loadPromptTemplate(context: Context) {
        try {
            promptTemplate = context.assets.open(PROMPT_TEMPLATE)
                .bufferedReader().use { it.readText() }
            
            Log.d(TAG, "✓ 프롬프트 템플릿 로드 완료")
        } catch (e: Exception) {
            Log.w(TAG, "프롬프트 템플릿 로드 실패: ${e.message}")
            Log.i(TAG, "기본 템플릿 사용")
            
            // 기본 템플릿 사용 (파일 없어도 동작)
            promptTemplate = """
[1단계 분석 결과]
- 피싱 확률: {stage1_prob}%
- 의심 단어: {attention_words}

[메시지 내용]
{input_text}

위 정보를 바탕으로 피싱 여부를 판단하고, 결과를 다음 형식으로 답변해주세요:
판정: [피싱 또는 정상]
신뢰도: [0-100 숫자]
이유: [상세한 이유]
            """.trimIndent()
        }
    }
    
    /**
     * 2단계 예측 실행
     * 
     * ✅ Stage1 결과를 받아서 LLM으로 정교하게 분석
     * ✅ HfTokenizer 사용으로 context 필요
     * 
     * @param context Android Context (HfTokenizer에 필요)
     * @param text 입력 텍스트
     * @param attentionWords Stage1에서 추출한 의심 단어 ← 중요!
     * @param stage1Prob Stage1 피싱 확률 ← 중요!
     * @return Stage2Result
     */
    suspend fun predict(
        context: Context,
        text: String,
        attentionWords: List<String>,
        stage1Prob: Float
    ): Stage2Result = withContext(Dispatchers.Default) {
        if (!isInitialized) {
            throw IllegalStateException("Stage2Model이 초기화되지 않았습니다.")
        }
        
        val startTime = System.currentTimeMillis()
        
        try {
            // ONNX LLM으로 추론 시도
            if (session != null) {
                Log.i(TAG, "========================================")
                Log.i(TAG, "🤖 2단계: ONNX LLM 추론 시작!")
                Log.i(TAG, "  - Stage1 확률: ${stage1Prob.toInt()}%")
                Log.i(TAG, "  - 의심 단어: ${attentionWords.take(3).joinToString(", ")}")
                Log.i(TAG, "========================================")
                return@withContext performONNXInference(context, text, attentionWords, stage1Prob, startTime)
            }
            
            // 폴백: 규칙 기반
            Log.w(TAG, "========================================")
            Log.w(TAG, "⚠️ 2단계: ONNX 모델 미로드!")
            Log.w(TAG, "  - Session: ${if (session == null) "NULL" else "OK"}")
            Log.w(TAG, "  → 규칙 기반으로 폴백 실행")
            Log.w(TAG, "========================================")
            
            val result = performRuleBasedAnalysis(text, attentionWords, stage1Prob)
            val processingTime = System.currentTimeMillis() - startTime
            
            Log.d(TAG, "2단계 완료 (규칙 기반): ${result.result} (${processingTime}ms)")
            result.copy(processingTimeMs = processingTime)
            
        } catch (e: Exception) {
            Log.e(TAG, "========================================")
            Log.e(TAG, "❌ 2단계 예측 실패!")
            Log.e(TAG, "  - 오류: ${e.message}")
            Log.e(TAG, "========================================", e)
            Stage2Result(
                result = "오류",
                confidence = 0,
                reason = "분석 중 오류 발생: ${e.message}",
                processingTimeMs = System.currentTimeMillis() - startTime
            )
        }
    }
    
    /**
     * ONNX LLM 추론 수행
     * 
     * ✅ Stage1의 attentionWords와 stage1Prob를 프롬프트에 포함
     * ✅ HfTokenizer 사용으로 suspend 필요
     */
    private suspend fun performONNXInference(
        context: Context,
        text: String,
        attentionWords: List<String>,
        stage1Prob: Float,
        startTime: Long
    ): Stage2Result {
        return try {
            // 1. Stage1 정보를 포함한 프롬프트 생성
            val wordsStr = attentionWords.joinToString(", ").ifEmpty { "(없음)" }
            
            val prompt = """
다음 메시지를 분석해주세요.

[1단계 분석 결과]
- 피싱 확률: ${stage1Prob.toInt()}%
- 의심 단어: $wordsStr

[메시지 내용]
${text.take(800)}

위 정보를 바탕으로 피싱 여부를 판단하고, 결과를 다음 형식으로 답변해주세요:
판정: [피싱 또는 정상]
신뢰도: [0-100 숫자]
이유: [상세한 이유]
""".trimIndent()
            
            Log.d(TAG, "프롬프트 생성 완료 (Stage1 정보 포함)")
            
            // 2. 토큰화 (BpeTokenizer)
            val inputIds = BpeTokenizer.encode(context, prompt, addSpecialTokens = true)
            Log.d(TAG, "토큰 수: ${inputIds.size}")
            
            // 3. ONNX 추론
            val generatedText = runONNXGeneration(context, inputIds)
            
            // 4. 결과 파싱
            val parsedResult = parseLLMResponse(generatedText, stage1Prob)
            
            val processingTime = System.currentTimeMillis() - startTime
            
            // LLM 응답 파싱 실패 or 의미없는 응답 → 규칙 기반으로 폴백
            if (parsedResult == null || generatedText.length < 10) {
                Log.w(TAG, "⚠️ LLM 응답 불충분 → 규칙 기반으로 전환")
                Log.w(TAG, "  생성된 텍스트: '$generatedText'")
                
                val fallbackResult = performRuleBasedAnalysis(text, attentionWords, stage1Prob)
                return fallbackResult.copy(processingTimeMs = processingTime)
            }
            
            Log.i(TAG, "========================================")
            Log.i(TAG, "✅ 2단계: ONNX LLM 추론 완료!")
            Log.i(TAG, "  - 판정: ${parsedResult.result}")
            Log.i(TAG, "  - 신뢰도: ${parsedResult.confidence}%")
            Log.i(TAG, "  - 처리시간: ${processingTime}ms")
            Log.i(TAG, "  - 이유: ${parsedResult.reason.take(50)}...")
            Log.i(TAG, "========================================")
            
            parsedResult.copy(processingTimeMs = processingTime)
            
        } catch (e: Exception) {
            Log.e(TAG, "========================================")
            Log.e(TAG, "❌ ONNX 추론 실패 → 규칙 기반 폴백")
            Log.e(TAG, "  - 오류: ${e.message}")
            Log.e(TAG, "========================================", e)
            
            // 폴백
            val fallbackStart = System.currentTimeMillis()
            val result = performRuleBasedAnalysis(text, attentionWords, stage1Prob)
            val fallbackTime = System.currentTimeMillis() - fallbackStart
            result.copy(processingTimeMs = fallbackTime)
        }
    }
    
    /**
     * ONNX 모델로 텍스트 생성 (Auto-regressive)
     * 
     * ✅ Prefill → Decode 루프로 완전한 문장 생성
     * ✅ KV cache present → past 전달
     * ✅ EOS 토큰까지 생성
     * ✅ HfTokenizer 사용으로 suspend 필요
     */
    private suspend fun runONNXGeneration(context: Context, inputIds: LongArray): String {
        return try {
            val env = environment ?: throw IllegalStateException("Environment not initialized")
            val sess = session ?: throw IllegalStateException("Session not initialized")
            val cfg = config ?: throw IllegalStateException("Config not loaded")
            
            Log.i(TAG, "🚀 Auto-regressive 생성 시작 (Prefill + Decode 루프)")
            
            // ========================================
            // 위치 한계 적용 (Gather OOB 방지!)
            // ========================================
            val maxPos = (cfg.maxPositionEmbeddings - 1).coerceAtLeast(0)
            val reserveForGen = 1
            val maxPrefillLen = (maxPos - reserveForGen).coerceAtLeast(1)
            
            // 프롬프트가 너무 길면 왼쪽(앞)을 자름
            val cappedInput: LongArray = if (inputIds.size > maxPrefillLen) {
                Log.w(TAG, "⚠️ 프롬프트 길이 초과 (${inputIds.size} > $maxPrefillLen) - 앞부분 자름")
                inputIds.takeLast(maxPrefillLen).toLongArray()
            } else {
                inputIds
            }
            
            Log.d(TAG, "  프롬프트 길이: ${cappedInput.size} / 최대: $maxPrefillLen (maxPos=$maxPos)")
            
            // 동적 차원(-1) 정규화 함수
            fun normalizeDim(dim: Long): Long = if (dim <= 0) 1L else dim
            
            // 배치는 항상 1로 고정 (동적 차원 -1 방지)
            val batch = 1L
            
            // 레이어 수 계산 (present.*.key 개수로 자동 계산)
            val presentKeys = sess.outputNames.filter { it.startsWith("present.") && it.endsWith(".key") }
            val numLayers = presentKeys.size
            
            // KV 메타 정보 추출
            val past0Ti = (sess.inputInfo["past_key_values.0.key"]?.info as? TensorInfo)
                ?: throw IllegalStateException("past_key_values.0.key 메타를 찾을 수 없습니다")
            val present0Ti = (sess.outputInfo["present.0.key"]?.info as? TensorInfo)
                ?: throw IllegalStateException("present.0.key 출력 메타를 찾을 수 없습니다")
            
            val numKvHeads = normalizeDim(present0Ti.shape.getOrNull(1) ?: 8L)
            val headDim = normalizeDim(present0Ti.shape.getOrNull(3) ?: 128L)
            val kvDtypeFromInput = past0Ti.type
            
            Log.d(TAG, "KV Cache 메타: dtype=$kvDtypeFromInput, batch=$batch (고정), heads=$numKvHeads, dim=$headDim, layers=$numLayers")
            Log.d(TAG, "  원본 shape - past: ${past0Ti.shape.contentToString()}, present: ${present0Ti.shape.contentToString()}")
            
            // ========================================
            // 1단계: Prefill (전체 프롬프트 처리)
            // ========================================
            val tokenList = cappedInput.toMutableList()
            
            Log.i(TAG, "📝 Prefill 시작 - 프롬프트 토큰 수: ${cappedInput.size}")
            
            val (firstToken, prefillPresent) = runPrefill(
                env, sess, cappedInput, 
                batch, numKvHeads, headDim, numLayers, kvDtypeFromInput
            )
            
            tokenList.add(firstToken)
            Log.d(TAG, "✓ Prefill 완료 - 첫 생성 토큰: $firstToken")
            
            // ========================================
            // 2단계: Decode 루프 (토큰 하나씩 생성)
            // ========================================
            var prevResultHolder: ResultHolder? = prefillPresent  // 이미 ResultHolder 타입
            var pastLen = tokenList.size.toLong()  // ★ 수정: 실제 생성된 토큰 수 (프롬프트 + firstToken)
            val eosId = (config?.eosTokenId ?: 2).toLong()  // Config에서 EOS ID 가져오기 (Long 변환)
            val maxNewTokens = MAX_NEW_TOKENS.coerceAtMost(50)  // 메모리 보호: 최대 50토큰
            var steps = 1
            
            Log.i(TAG, "🔄 Decode 루프 시작 - EOS: $eosId, MAX: $maxNewTokens, maxPos: $maxPos")
            
            try {
                while (steps < maxNewTokens) {
                    // 위치 한계 체크 (Gather OOB 방지!)
                    if (pastLen >= maxPos) {
                        Log.d(TAG, "⏹️ position 한계 도달 (pastLen=$pastLen, maxPos=$maxPos) - 생성 종료")
                        break
                    }
                    
                    // EOS 체크
                    if (eosId >= 0 && tokenList.last() == eosId) {
                        Log.d(TAG, "⏹️ EOS 토큰 감지 - 생성 종료")
                        break
                    }
                    
                    val (newToken, newResultHolder) = runDecodeStepSafe(
                        env, sess,
                        lastToken = tokenList.last(),
                        pastLen = pastLen,
                        prevHolder = prevResultHolder!!,
                        batch, numKvHeads, headDim, numLayers
                    )
                    
                    // 이전 Result 정리 (메모리 누수 방지!)
                    prevResultHolder?.close()
                    prevResultHolder = newResultHolder
                    
                    tokenList.add(newToken)
                    pastLen += 1
                    steps += 1
                    
                    if (steps % 10 == 0) {
                        Log.d(TAG, "  생성 중... $steps 토큰 (최근: $newToken) - 메모리 안전")
                    }
                }
            } finally {
                // 마지막 Result도 반드시 정리
                prevResultHolder?.close()
                Log.d(TAG, "Decode 루프 종료 - Result 정리 완료")
            }
            
            Log.i(TAG, "✅ 생성 완료 - 총 ${steps}개 토큰 생성")
            
            // ========================================
            // 3단계: 디코딩 (생성된 부분만)
            // ========================================
            val generatedTokens = tokenList.drop(cappedInput.size).toLongArray()
            val generatedText = BpeTokenizer.decode(context, generatedTokens, skipSpecialTokens = true)
            
            Log.i(TAG, "📄 생성된 텍스트 (${generatedTokens.size}토큰): ${generatedText.take(100)}${if (generatedText.length > 100) "..." else ""}")
            
            generatedText
            
        } catch (e: Exception) {
            Log.e(TAG, "ONNX 생성 실패: ${e.message}", e)
            throw e
        }
    }
    
    /**
     * Prefill 단계: 전체 프롬프트를 한 번에 처리
     * 
     * @return Pair<첫 생성 토큰, ResultHolder>
     */
    /**
     * Prefill 단계: 전체 프롬프트 처리 (메모리 안전)
     * 
     * ✅ 입력 텐서는 명시적으로 close
     * ✅ 출력은 ResultHolder에 보관 (Result.close()로 일괄 관리)
     */
    private fun runPrefill(
        env: OrtEnvironment,
        sess: OrtSession,
        inputIds: LongArray,
        batch: Long,
        numKvHeads: Long,
        headDim: Long,
        numLayers: Int,
        kvDtype: OnnxJavaType
    ): Pair<Long, ResultHolder> {
        // 입력 텐서들을 명시적으로 관리
        var inputIdsTensor: OnnxTensor? = null
        var attentionMaskTensor: OnnxTensor? = null
        var positionIdsTensor: OnnxTensor? = null
        val emptyKvTensors = mutableListOf<OnnxTensor>()
        
        try {
            val seqLen = inputIds.size.toLong()
            val feeds: MutableMap<String, OnnxTensorLike> = mutableMapOf()
            
            // input_ids
            inputIdsTensor = OnnxTensor.createTensor(
                env,
                java.nio.LongBuffer.wrap(inputIds),
                longArrayOf(1L, seqLen)
            )
            feeds["input_ids"] = inputIdsTensor
            
            // attention_mask (모두 1)
            attentionMaskTensor = OnnxTensor.createTensor(
                env,
                java.nio.LongBuffer.wrap(LongArray(inputIds.size) { 1L }),
                longArrayOf(1L, seqLen)
            )
            feeds["attention_mask"] = attentionMaskTensor
            
            // position_ids (0, 1, 2, ...)
            positionIdsTensor = OnnxTensor.createTensor(
                env,
                java.nio.LongBuffer.wrap(LongArray(inputIds.size) { it.toLong() }),
                longArrayOf(1L, seqLen)
            )
            feeds["position_ids"] = positionIdsTensor
            
            // 빈 KV cache (batch=1 고정)
            val emptyKvShape = longArrayOf(1L, numKvHeads, 0L, headDim)
            for (i in 0 until numLayers) {
                val emptyTensor = createEmptyKvTensor(env, emptyKvShape, kvDtype)
                emptyKvTensors.add(emptyTensor)
                feeds["past_key_values.$i.key"] = emptyTensor
                feeds["past_key_values.$i.value"] = emptyTensor
            }
            
            // ========================================
            // Prefill: present.* 만 요청 (logits 제외로 OOM 방지!)
            // ========================================
            val prefillOutputs: Set<String> = (0 until numLayers).flatMap { i ->
                listOf("present.$i.key", "present.$i.value")
            }.toSet()
            
            val prefillResult: OrtSession.Result = sess.run(feeds, prefillOutputs)
            
            // present KV cache 추출
            val presentKv = mutableMapOf<String, OnnxValue>()
            for (i in 0 until numLayers) {
                presentKv["present.$i.key"] = prefillResult.get("present.$i.key").get()
                presentKv["present.$i.value"] = prefillResult.get("present.$i.value").get()
            }
            
            Log.d(TAG, "✓ Prefill KV 캐시 생성 완료 (logits 미요청으로 메모리 절약)")
            
            // ========================================
            // Decode 1스텝: 첫 토큰 생성 (작은 logits [1,1,V]만)
            // ========================================
            val lastTokenId = inputIds.last()
            val (firstToken, firstDecodeResult) = runDecodeStepSafe(
                env, sess,
                lastToken = lastTokenId,
                pastLen = seqLen,
                prevHolder = ResultHolder(prefillResult, presentKv),
                batch, numKvHeads, headDim, numLayers
            )
            
            // Prefill Result는 이제 필요 없음 (firstDecodeResult로 교체)
            prefillResult.close()
            
            return Pair(firstToken, firstDecodeResult)
            
        } finally {
            // ✅ 입력 텐서만 명시적으로 close (출력은 Result가 관리)
            inputIdsTensor?.close()
            attentionMaskTensor?.close()
            positionIdsTensor?.close()
            emptyKvTensors.forEach { it.close() }
        }
    }
    
    /**
     * Decode 단계: 토큰 1개씩 생성 (메모리 안전)
     * 
     * @return Pair<새 토큰, 새 ResultHolder>
     */
    /**
     * Decode 단계: 토큰 1개씩 생성 (메모리 안전)
     * 
     * ✅ 입력 텐서는 명시적으로 close
     * ✅ past KV cache는 prevHolder가 관리 (우리는 참조만)
     * ✅ 출력은 새 ResultHolder에 보관
     */
    private fun runDecodeStepSafe(
        env: OrtEnvironment,
        sess: OrtSession,
        lastToken: Long,
        pastLen: Long,
        prevHolder: ResultHolder,
        batch: Long,
        numKvHeads: Long,
        headDim: Long,
        numLayers: Int
    ): Pair<Long, ResultHolder> {
        // 입력 텐서들을 명시적으로 관리
        var inputIdsTensor: OnnxTensor? = null
        var attentionMaskTensor: OnnxTensor? = null
        var positionIdsTensor: OnnxTensor? = null
        
        try {
            val totalLen = pastLen + 1L  // 과거 토큰 + 현재 토큰 = 누적 길이
            val feeds = mutableMapOf<String, OnnxTensorLike>()
            
            // input_ids (1개 토큰)
            inputIdsTensor = OnnxTensor.createTensor(
                env,
                java.nio.LongBuffer.wrap(longArrayOf(lastToken)),
                longArrayOf(1L, 1L)
            )
            feeds["input_ids"] = inputIdsTensor
            
            // attention_mask (누적 길이!) ★핵심★
            // 디코드 단계에서는 [1, pastLen+1] 길이로 모두 1로 채움
            val attentionMask = LongArray(totalLen.toInt()) { 1L }
            attentionMaskTensor = OnnxTensor.createTensor(
                env,
                java.nio.LongBuffer.wrap(attentionMask),
                longArrayOf(1L, totalLen)
            )
            feeds["attention_mask"] = attentionMaskTensor
            
            // position_ids (현재 토큰의 위치) - 클램프 적용!
            val cfg = config ?: throw IllegalStateException("Config not loaded")
            val maxPos = (cfg.maxPositionEmbeddings - 1).coerceAtLeast(0).toLong()
            val posId = pastLen.coerceAtMost(maxPos)
            
            positionIdsTensor = OnnxTensor.createTensor(
                env,
                java.nio.LongBuffer.wrap(longArrayOf(posId)),
                longArrayOf(1L, 1L)
            )
            feeds["position_ids"] = positionIdsTensor
            
            // past KV cache (prevHolder에서 참조만, close하지 않음)
            for (i in 0 until numLayers) {
                feeds["past_key_values.$i.key"] = prevHolder.kvCache["present.$i.key"] as OnnxTensor
                feeds["past_key_values.$i.value"] = prevHolder.kvCache["present.$i.value"] as OnnxTensor
            }
            
            // 추론 실행 (logits + present.* 만 요청)
            val decodeOutputs: Set<String> = (listOf("logits") + 
                (0 until numLayers).flatMap { i -> 
                    listOf("present.$i.key", "present.$i.value")
                }).toSet()
            
            val result: OrtSession.Result = sess.run(feeds, decodeOutputs)
            
            // logits에서 새 토큰 추출 (즉시 처리)
            val logitsTensor = result.get("logits").get() as OnnxTensor
            val lastLogits = extractLastLogits(logitsTensor, batchIndex = 0)
            val newToken = argmax(lastLogits)
            
            // 새 present KV cache 추출 (Result와 함께 보관)
            val newKvCache = mutableMapOf<String, OnnxValue>()
            for (i in 0 until numLayers) {
                newKvCache["present.$i.key"] = result.get("present.$i.key").get()
                newKvCache["present.$i.value"] = result.get("present.$i.value").get()
            }
            
            // Result 객체를 ResultHolder에 보관 (present.* 유효성 유지)
            return Pair(newToken, ResultHolder(result, newKvCache))
            
        } finally {
            // ✅ 내가 만든 입력 텐서만 명시적으로 close
            // (past KV는 prevHolder가 관리, present는 새 ResultHolder가 관리)
            inputIdsTensor?.close()
            attentionMaskTensor?.close()
            positionIdsTensor?.close()
        }
    }
    
    /**
     * 빈 KV cache 텐서 생성
     * 
     * @param env ONNX Runtime 환경
     * @param shape 텐서 shape [batch, num_kv_heads, past_len, head_dim]
     * @param dtype 데이터 타입 (FLOAT 또는 FLOAT16)
     */
    private fun createEmptyKvTensor(
        env: OrtEnvironment,
        shape: LongArray,
        dtype: OnnxJavaType
    ): OnnxTensor {
        return when (dtype) {
            OnnxJavaType.FLOAT16 -> {
                // FLOAT16용 빈 텐서
                OnnxTensor.createTensor(
                    env,
                    java.nio.ShortBuffer.wrap(ShortArray(0)),
                    shape,
                    OnnxJavaType.FLOAT16
                )
            }
            OnnxJavaType.FLOAT -> {
                // FLOAT용 빈 텐서
                OnnxTensor.createTensor(
                    env,
                    java.nio.FloatBuffer.wrap(FloatArray(0)),
                    shape
                )
            }
            else -> {
                Log.e(TAG, "지원하지 않는 KV dtype: $dtype, FLOAT로 폴백")
                OnnxTensor.createTensor(
                    env,
                    java.nio.FloatBuffer.wrap(FloatArray(0)),
                    shape
                )
            }
        }
    }
    
    /**
     * Argmax (가장 높은 확률의 토큰 선택)
     */
    private fun argmax(logits: FloatArray): Long {
        if (logits.isEmpty()) return 0L
        return logits.indices.maxByOrNull { logits[it] }?.toLong() ?: 0L
    }
    
    /**
     * logits 텐서에서 마지막 토큰의 확률 분포 추출
     * 
     * ✅ Rank-agnostic: 2D/3D 모두 처리
     * ✅ FLOAT/FLOAT16 지원
     * 
     * @param logitsTensor ONNX 출력 텐서 (shape: [B,S,V] or [B,V])
     * @param batchIndex 배치 인덱스 (기본값: 0)
     * @return 마지막 토큰의 logits (vocab_size 길이)
     */
    private fun extractLastLogits(logitsTensor: OnnxTensor, batchIndex: Int = 0): FloatArray {
        val info = logitsTensor.info as TensorInfo
        val type = info.type
        val shape = info.shape
        
        Log.d(TAG, "Logits shape: ${shape.contentToString()}, type: $type")
        
        // FLOAT만 지원 (FLOAT16은 양자화 모델에서 드물음)
        if (type != OnnxJavaType.FLOAT) {
            throw UnsupportedOperationException("Only FLOAT logits supported, got: $type")
        }
        
        val V = shape[shape.size - 1].toInt()  // vocab_size
        
        // 재사용 버퍼 확보 (메모리 절약!)
        var buffer = logitsScratch
        if (buffer == null || buffer.size != V) {
            buffer = FloatArray(V)
            logitsScratch = buffer
            Log.d(TAG, "  재사용 버퍼 생성: ${V}개 (${V * 4 / 1024}KB)")
        }
        
        // FloatBuffer로 직접 읽기 (자바 배열 복사 방지!)
        val fb = logitsTensor.floatBuffer
        
        val offset = when (shape.size) {
            3 -> {
                // [B, S, V] → 마지막 토큰 위치
                val S = shape[1].toInt()
                val lastSeq = S - 1
                (batchIndex * S * V) + (lastSeq * V)
            }
            2 -> {
                // [B, V] → 해당 배치
                batchIndex * V
            }
            else -> {
                throw UnsupportedOperationException("Unsupported logits rank: ${shape.size}")
            }
        }
        
        fb.position(offset)
        fb.get(buffer, 0, V)
        
        return buffer
    }
    
    /**
     * FLOAT16 → FLOAT 변환
     */
    private fun halfToFloat(h: Short): Float {
        val bits = h.toInt() and 0xFFFF
        val s = (bits ushr 15) and 0x00000001
        var e = (bits ushr 10) and 0x0000001F
        var f = bits and 0x000003FF
        
        if (e == 0) {
            if (f == 0) return java.lang.Float.intBitsToFloat(s shl 31) // ±0
            while ((f and 0x00000400) == 0) { f = f shl 1; e -= 1 }
            e += 1
            f = f and 0xFFFFFBFF.toInt()
        } else if (e == 31) {
            if (f == 0) return java.lang.Float.intBitsToFloat((s shl 31) or 0x7F800000) // inf
            return java.lang.Float.intBitsToFloat((s shl 31) or 0x7F800000 or (f shl 13)) // NaN
        }
        
        e = e + (127 - 15)
        f = f shl 13
        return java.lang.Float.intBitsToFloat((s shl 31) or (e shl 23) or f)
    }
    
    /**
     * LLM 응답 파싱
     */
    /**
     * LLM 응답 파싱 (JSON 우선, 텍스트 폴백)
     * 
     * ✅ 1순위: JSON 파싱
     * ✅ 2순위: 키-값 패턴 파싱
     * ✅ 3순위: 실패 시 null 반환 (규칙 기반으로 폴백)
     */
    private fun parseLLMResponse(text: String, stage1Prob: Float): Stage2Result? {
        return try {
            Log.d(TAG, "📄 LLM 응답 파싱 시작 - 길이: ${text.length}")
            Log.d(TAG, "   원본: ${text.take(200)}${if (text.length > 200) "..." else ""}")
            
            // ========================================
            // 1단계: JSON 파싱 시도 (가장 견고)
            // ========================================
            val jsonMatch = Regex("""\{[\s\S]*?"verdict"[\s\S]*?\}""").find(text)
            if (jsonMatch != null) {
                try {
                    val json = JSONObject(jsonMatch.value)
                    val verdict = json.optString("verdict", "정상")
                    val confidence = json.optInt("confidence", 50)
                    val reasons = json.optJSONArray("reasons")?.let { arr ->
                        (0 until arr.length()).map { arr.getString(it) }
                    } ?: emptyList()
                    
                    val result = when {
                        verdict.contains("피싱", ignoreCase = true) -> "피싱"
                        verdict.contains("의심", ignoreCase = true) -> "의심"
                        else -> "정상"
                    }
                    
                    val finalConfidence = if (stage1Prob >= PHISHING_THRESHOLD) {
                        (confidence * 0.7f + stage1Prob * 0.3f).toInt()
                    } else {
                        confidence
                    }
                    
                    Log.i(TAG, "✅ JSON 파싱 성공 - $result ($finalConfidence%)")
                    return Stage2Result(
                        result = result,
                        confidence = finalConfidence.coerceIn(0, 100),
                        reason = reasons.joinToString("; ").take(100),
                        processingTimeMs = 0
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "JSON 파싱 실패, 텍스트 파싱으로 폴백: ${e.message}")
                }
            }
            
            // ========================================
            // 2단계: 키-값 패턴 파싱 (텍스트 폴백)
            // ========================================
            var result = "정상"
            var confidence = 50
            var reason = ""
            var foundAny = false
            
            val lines = text.split('\n').map { it.trim() }
            
            for (line in lines) {
                val lowerLine = line.lowercase()
                when {
                    lowerLine.contains("판정") || lowerLine.contains("결과") || lowerLine.contains("verdict") -> {
                        result = when {
                            lowerLine.contains("피싱") -> "피싱"
                            lowerLine.contains("의심") -> "의심"
                            else -> "정상"
                        }
                        foundAny = true
                        Log.d(TAG, "  판정 파싱: $result (from: $line)")
                    }
                    lowerLine.contains("신뢰도") || lowerLine.contains("confidence") -> {
                        val numbers = Regex("\\d+").findAll(line).toList()
                        if (numbers.isNotEmpty()) {
                            confidence = numbers.first().value.toIntOrNull() ?: 50
                            foundAny = true
                            Log.d(TAG, "  신뢰도 파싱: $confidence% (from: $line)")
                        }
                    }
                    lowerLine.contains("이유") || lowerLine.contains("reason") -> {
                        val extracted = line.substringAfter("이유", "")
                            .substringAfter("reason", "")
                            .trim(':', ' ', '[', ']', '"')
                        if (extracted.isNotEmpty()) {
                            reason = extracted.take(100)
                            foundAny = true
                            Log.d(TAG, "  이유 파싱: ${reason.take(30)}...")
                        }
                    }
                }
            }
            
            // ========================================
            // 3단계: 파싱 실패 → null 반환 (규칙 기반으로 폴백)
            // ========================================
            if (!foundAny) {
                Log.w(TAG, "⚠️ 파싱 실패: 응답에서 판정/신뢰도/이유를 찾지 못함 → 규칙 기반 폴백")
                return null
            }
            
            // Stage1 정보를 고려하여 신뢰도 조정
            val finalConfidence = if (stage1Prob >= PHISHING_THRESHOLD) {
                (confidence * 0.7f + stage1Prob * 0.3f).toInt()
            } else {
                confidence
            }
            
            Log.i(TAG, "✅ 텍스트 파싱 성공 - $result ($finalConfidence%)")
            Stage2Result(
                result = result,
                confidence = finalConfidence.coerceIn(0, 100),
                reason = if (reason.isNotEmpty()) reason else "LLM 분석 완료",
                processingTimeMs = 0
            )
            
        } catch (e: Exception) {
            Log.e(TAG, "응답 파싱 실패: ${e.message}", e)
            null
        }
    }
    
    /**
     * 규칙 기반 분석 수행
     * 
     * ✅ Stage1 정보를 충실히 활용한 똑똑한 분석
     */
    private fun performRuleBasedAnalysis(
        text: String,
        attentionWords: List<String>,
        stage1Prob: Float
    ): Stage2Result {
        Log.d(TAG, "규칙 기반 분석 시작 - Stage1: ${stage1Prob.toInt()}%, 의심단어: ${attentionWords.size}개")
        
        // 피싱 키워드 패턴 (카테고리별)
        val institutionKeywords = listOf("경찰청", "검찰청", "금융감독원", "국세청", "은행", "카드사")
        val actionKeywords = listOf("계좌", "이체", "환불", "입금", "출금", "송금", "비밀번호")
        val urgencyKeywords = listOf("긴급", "즉시", "신속", "바로", "지금", "당장")
        val threatKeywords = listOf("명의", "도용", "사건", "피해", "범죄", "수사", "체포")
        
        // 카테고리별 매칭
        val matchedInstitution = institutionKeywords.filter { text.contains(it, ignoreCase = true) }
        val matchedAction = actionKeywords.filter { text.contains(it, ignoreCase = true) }
        val matchedUrgency = urgencyKeywords.filter { text.contains(it, ignoreCase = true) }
        val matchedThreat = threatKeywords.filter { text.contains(it, ignoreCase = true) }
        
        // 피싱 패턴 점수 계산
        var patternScore = 0f
        val reasons = mutableListOf<String>()
        
        // 기관 사칭 + 금융 행위 (고위험)
        if (matchedInstitution.isNotEmpty() && matchedAction.isNotEmpty()) {
            patternScore += 40f
            reasons.add("기관 사칭 + 금융 행위 요구 패턴 (${matchedInstitution.first()}, ${matchedAction.first()})")
        }
        
        // 긴급성 강조 (중위험)
        if (matchedUrgency.isNotEmpty()) {
            patternScore += 15f
            reasons.add("긴급 조치 유도 (${matchedUrgency.joinToString(", ")})")
        }
        
        // 협박/위협 (고위험)
        if (matchedThreat.isNotEmpty()) {
            patternScore += 25f
            reasons.add("협박/위협성 단어 (${matchedThreat.joinToString(", ")})")
        }
        
        // Stage1 어텐션 단어 (중요!)
        if (attentionWords.isNotEmpty()) {
            patternScore += 20f
            reasons.add("1단계 분석 의심 단어: ${attentionWords.take(3).joinToString(", ")}")
        }
        
        // Stage1 확률 반영
        val finalConfidence = ((stage1Prob * 0.6f) + (patternScore * 0.4f)).toInt()
        
        // 결과 판정
        val result = if (finalConfidence >= PHISHING_THRESHOLD) "피싱" else "정상"
        
        // 상세 이유 생성
        val detailedReason = buildString {
            if (reasons.isNotEmpty()) {
                append("⚠️ 의심 패턴:\n")
                reasons.forEachIndexed { idx, reason ->
                    append("${idx + 1}. $reason\n")
                }
            }
            
            if (stage1Prob >= PHISHING_THRESHOLD) {
                append("\n📊 1단계 모델 피싱 확률: ${stage1Prob.toInt()}%")
            }
            
            if (reasons.isEmpty() && stage1Prob < PHISHING_THRESHOLD) {
                append("✅ 위험 요소가 발견되지 않았습니다.\n")
                append("정상적인 메시지로 판단됩니다.")
            }
        }.trim()
        
        Log.d(TAG, "규칙 기반 분석 완료 - 판정: $result, 신뢰도: $finalConfidence%")
        
        return Stage2Result(
            result = result,
            confidence = finalConfidence.coerceIn(0, 100),
            reason = detailedReason,
            processingTimeMs = 0 // 호출한 곳에서 설정
        )
    }
    
    /**
     * 리소스 정리
     */
    fun release() {
        try {
            session?.close()
            environment?.close()
            session = null
            environment = null
            isInitialized = false
            Log.d(TAG, "✓ 2단계 모델 리소스 정리 완료")
        } catch (e: Exception) {
            Log.e(TAG, "리소스 정리 실패: ${e.message}", e)
        }
    }
    
    /**
     * 준비 상태 확인
     */
    fun isReady(): Boolean = isInitialized && session != null
}

/**
 * 모델 설정 데이터 클래스
 */
private data class ModelConfig(
    val vocabSize: Int,
    val maxPositionEmbeddings: Int,
    val hiddenSize: Int,
    val eosTokenId: Int = 2,  // 기본값
    val bosTokenId: Int = 1,  // 기본값
    val padTokenId: Int = 0   // 기본값
)
