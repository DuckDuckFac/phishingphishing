package com.sajaguys.phishing.platform.onnx.llm

import android.content.Context
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxValue
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer

/**
 * float32 LLM 세션 로더 & 추론 루프 골격.
 * - 입력: prompt 텍스트
 * - 처리: 토크나이징 → ORT 실행 → next token 반복 (미구현) → 문자열 디코드
 * - 현재는 초기 로드/자원수명/초기 입력 매핑까지만 구성
 */
class Float32LlmRunner(
    private val appContext: Context,
    private val assetDir: String = "models/float32"
) {
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var tokenizer: LlmTokenizer? = null
    private var initialized: Boolean = false

    fun init() {
        try {
            Log.d("Float32LlmRunner", "=== Float32LlmRunner 초기화 시작 ===")
            Log.d("Float32LlmRunner", "assetDir: $assetDir")
            
            if (initialized) {
                Log.d("Float32LlmRunner", "이미 초기화됨, 건너뜀")
                return
            }
            
            Log.d("Float32LlmRunner", "OrtEnvironment 생성 중...")
            env = OrtEnvironment.getEnvironment()
            Log.d("Float32LlmRunner", "OrtEnvironment 생성 완료")
            
            // 외부 가중치(model.onnx_data) 참조를 위해 파일 기반 로드로 변경
            val modelDir = File(appContext.filesDir, "float32")
            Log.d("Float32LlmRunner", "모델 디렉토리: ${modelDir.absolutePath}")
            
            if (!modelDir.exists()) {
                Log.d("Float32LlmRunner", "모델 디렉토리 생성 중...")
                modelDir.mkdirs()
            }
            
            val modelAssetPath = "$assetDir/model.onnx"
            val modelFile = File(modelDir, "model.onnx")
            Log.d("Float32LlmRunner", "모델 파일 복사 시도: $modelAssetPath -> ${modelFile.absolutePath}")
            
            val modelPath = try {
                copyAsset(modelAssetPath, modelFile)
            } catch (e: Exception) {
                Log.e("Float32LlmRunner", "모델 파일 복사 실패: $modelAssetPath", e)
                throw RuntimeException("모델 파일을 복사할 수 없습니다: $modelAssetPath", e)
            }
            
            Log.d("Float32LlmRunner", "모델 파일 복사 완료: ${modelPath.absolutePath}, 크기: ${modelPath.length()} bytes")
            
            // 존재한다면 onnx_data도 복사
            val dataAsset = "$assetDir/model.onnx_data"
            Log.d("Float32LlmRunner", "모델 데이터 파일 복사 시도: $dataAsset")
            
            runCatching {
                val dataFile = File(modelDir, "model.onnx_data")
                copyAsset(dataAsset, dataFile)
                Log.d("Float32LlmRunner", "모델 데이터 파일 복사 완료: ${dataFile.absolutePath}, 크기: ${dataFile.length()} bytes")
            }.onFailure { e ->
                Log.w("Float32LlmRunner", "모델 데이터 파일 복사 실패 (선택적): $dataAsset", e)
            }
            
            Log.d("Float32LlmRunner", "ONNX 세션 생성 중...")
            session = try {
                env!!.createSession(modelPath.absolutePath, OrtSession.SessionOptions())
            } catch (e: Exception) {
                Log.e("Float32LlmRunner", "ONNX 세션 생성 실패", e)
                throw RuntimeException("ONNX 세션을 생성할 수 없습니다", e)
            }
            
            Log.d("Float32LlmRunner", "ONNX 세션 생성 완료")
            Log.d("Float32LlmRunner", "입력 이름: ${session!!.inputNames.toList()}")
            Log.d("Float32LlmRunner", "출력 이름: ${session!!.outputNames.toList()}")
            
            Log.d("Float32LlmRunner", "토크나이저 초기화 시작...")
            tokenizer = try {
                LlmTokenizer(appContext, assetDir).also { it.init() }
            } catch (e: Exception) {
                Log.e("Float32LlmRunner", "토크나이저 초기화 실패", e)
                throw RuntimeException("토크나이저 초기화 실패", e)
            }
            
            Log.d("Float32LlmRunner", "토크나이저 초기화 완료")
            initialized = true
            Log.d("Float32LlmRunner", "=== Float32LlmRunner 초기화 완료 ===")
            
        } catch (e: Exception) {
            Log.e("Float32LlmRunner", "Float32LlmRunner 초기화 실패", e)
            throw e
        }
    }

    fun isReady(): Boolean {
        val ready = initialized && session != null && tokenizer != null
        Log.d("Float32LlmRunner", "isReady 체크: initialized=$initialized, session=${session != null}, tokenizer=${tokenizer != null}, ready=$ready")
        return ready
    }

    /**
     * 간단 실행: 프롬프트를 받아 단일 패스로 logits만 얻어오는 골격.
     * 실제 오토리그레시브 루프/ KV 캐시는 후속 구현에서 처리.
     */
    fun evaluatePromptOnce(prompt: String): FloatArray {
        Log.d("Float32LlmRunner", "=== evaluatePromptOnce 시작 ===")
        Log.d("Float32LlmRunner", "프롬프트: '$prompt'")
        
        check(isReady()) { "Float32LlmRunner is not initialized" }
        
        Log.d("Float32LlmRunner", "토크나이저 인코딩 시작...")
        val inputIds = try {
            tokenizer!!.encode(prompt)
        } catch (e: Exception) {
            Log.e("Float32LlmRunner", "토크나이저 인코딩 실패", e)
            throw RuntimeException("토크나이저 인코딩 실패", e)
        }
        
        Log.d("Float32LlmRunner", "인코딩된 토큰 개수: ${inputIds.size}")
        require(inputIds.isNotEmpty()) { "토크나이저가 유효한 input_ids를 생성하지 못했습니다(임시 골격)." }

        val envLocal = env ?: throw IllegalStateException("OrtEnvironment is null")
        val sess = session ?: throw IllegalStateException("ONNX session is null")

        val inputs = mutableMapOf<String, OnnxTensor>()

        // 기본 입력 3개: shape [1, seq_len]
        val inputIdsTensor = OnnxTensor.createTensor(envLocal, arrayOf(inputIds.map { it.toLong() }.toLongArray()))
        val attentionMaskTensor = OnnxTensor.createTensor(envLocal, arrayOf(LongArray(inputIds.size) { 1L }))
        val positionIdsTensor = OnnxTensor.createTensor(envLocal, arrayOf(LongArray(inputIds.size) { it.toLong() }))

        inputs["input_ids"] = inputIdsTensor
        inputs["attention_mask"] = attentionMaskTensor
        inputs["position_ids"] = positionIdsTensor

        // CHANGED: past_key_values.* 초기화 (모델이 필수 입력으로 요구)
        val sessionInputs = sess.inputInfo
        Log.d("Float32LlmRunner", "past_key_values.* 초기화 중...") // CHANGED

        val batchSize = 1L // input_ids의 batch size

        sessionInputs.forEach { (name, valueInfo) -> // CHANGED
            if (name.startsWith("past_key_values")) { // CHANGED
                val tInfo = valueInfo.info as? TensorInfo // CHANGED
                    ?: throw RuntimeException("past_key_values 입력 ${name}의 TensorInfo를 가져올 수 없음") // CHANGED

                val originalShape = tInfo.shape // CHANGED
                Log.d( // CHANGED
                    "Float32LlmRunner", // CHANGED
                    "past_key_values 입력: $name, 원본 shape: ${originalShape.contentToString()}" // CHANGED
                ) // CHANGED

                // 일반적으로 [batch, num_heads, past_seq_len, head_dim] // CHANGED
                val numHeads = originalShape.find { it > 0 } ?: 8L // CHANGED
                val headDim = originalShape.findLast { it > 0 } ?: 128L // CHANGED

                val shape = LongArray(originalShape.size) { i -> // CHANGED
                    when { // CHANGED
                        originalShape[i] < 0 -> { // CHANGED
                            when (i) { // CHANGED
                                0 -> batchSize  // batch size = 1 // CHANGED
                                1 -> numHeads   // num_heads // CHANGED
                                2 -> 0L         // past_seq_len = 0 (첫 스텝) // CHANGED
                                3 -> headDim    // head_dim // CHANGED
                                else -> 1L // CHANGED
                            } // CHANGED
                        } // CHANGED
                        else -> originalShape[i] // CHANGED
                    } // CHANGED
                } // CHANGED

                Log.d( // CHANGED
                    "Float32LlmRunner", // CHANGED
                    "past_key_values shape 변환: ${originalShape.contentToString()} -> ${shape.contentToString()}" // CHANGED
                ) // CHANGED

                val elementCount = shape.fold(1L) { acc, d -> // CHANGED
                    require(d >= 0) { "shape에 음수 값이 있습니다: ${shape.contentToString()}" } // CHANGED
                    acc * d // CHANGED
                } // CHANGED

                val data = FloatArray(elementCount.toInt()) // 전부 0으로 초기화 // CHANGED

                try { // CHANGED
                    val tensor = OnnxTensor.createTensor(envLocal, FloatBuffer.wrap(data), shape) // CHANGED
                    inputs[name] = tensor // CHANGED
                    Log.d( // CHANGED
                        "Float32LlmRunner", // CHANGED
                        "past_key_values 초기화: $name, shape: ${shape.contentToString()}, size: $elementCount" // CHANGED
                    ) // CHANGED
                } catch (e: Exception) { // CHANGED
                    Log.e("Float32LlmRunner", "past_key_values $name 초기화 실패", e) // CHANGED
                    throw RuntimeException("past_key_values $name 초기화 실패: ${e.message}", e) // CHANGED
                } // CHANGED
            } // CHANGED
        } // CHANGED

        Log.d("Float32LlmRunner", "past_key_values 초기화 완료") // CHANGED

        val outs = try { // CHANGED
            sess.run(inputs) // CHANGED
        } finally { // CHANGED
            // 입력 텐서 정리 // CHANGED
            inputs.values.forEach { tensor -> // CHANGED
                try { // CHANGED
                    tensor.close() // CHANGED
                } catch (e: Exception) { // CHANGED
                    Log.w("Float32LlmRunner", "입력 텐서 close 실패: ${e.message}") // CHANGED
                } // CHANGED
            } // CHANGED
        } // CHANGED

        // outs[0] = logits [1, seq_len, vocab_size] → 마지막 토큰 로짓만 간단 추출
        val logits = outs[0].value as Array<Array<FloatArray>>
        val last = logits[0].last()
        
        // 리소스 정리
        try { // CHANGED
            outs.close() // CHANGED
        } catch (_: Exception) { // CHANGED
        } // CHANGED
        
        return last
    }

    /**
     * 멀티 스텝 생성 (KV 캐시 사용):
     * - 첫 step: 프롬프트 전체 처리
     * - 이후 step: 생성된 토큰을 입력으로 사용하여 계속 생성
     * - maxTokens 또는 EOS 토큰 도달 시 중단
     */
    fun generate(prompt: String, maxTokens: Int = 64): String { // CHANGED
        Log.d("Float32LlmRunner", "=== generate(멀티 step 모드) 시작 ===")  // CHANGED
        Log.d("Float32LlmRunner", "프롬프트: '$prompt'")                  // CHANGED
        Log.d("Float32LlmRunner", "maxTokens: $maxTokens") // CHANGED

        check(isReady()) { "Float32LlmRunner is not initialized" }       // CHANGED

        val tok = tokenizer!!                                            // CHANGED
        val eosId = tok.eosId() // CHANGED
        Log.d("Float32LlmRunner", "eosId: $eosId") // CHANGED

        // 프롬프트 인코딩 // CHANGED
        Log.d("Float32LlmRunner", "토크나이저 인코딩 시작...") // CHANGED
        val promptIds: LongArray = try { // CHANGED
            tok.encode(prompt).map { it.toLong() }.toLongArray() // CHANGED
        } catch (e: Exception) { // CHANGED
            Log.e("Float32LlmRunner", "토크나이저 인코딩 실패", e) // CHANGED
            throw RuntimeException("토크나이저 인코딩 실패", e) // CHANGED
        } // CHANGED
        Log.d("Float32LlmRunner", "인코딩된 프롬프트 토큰 개수: ${promptIds.size}") // CHANGED
        require(promptIds.isNotEmpty()) { "토크나이저 인코딩 결과가 비어있습니다." } // CHANGED

        val generated = ArrayList<Long>() // CHANGED
        var pastTensors: MutableMap<String, OnnxTensor>? = null // CHANGED
        var positionOffset = 0L // CHANGED

        try { // CHANGED
            // ======================= 첫 step: 프롬프트 전체 ======================= // CHANGED
            Log.d("Float32LlmRunner", "=== 첫 step 실행 ===") // CHANGED
            val seqLen = promptIds.size // CHANGED
            val attentionMask = LongArray(seqLen) { 1L } // CHANGED
            val positionIds = LongArray(seqLen) { (positionOffset + it).toLong() } // CHANGED

            Log.d("Float32LlmRunner", "runStep 호출: step=0, seqLen=${promptIds.size}, pastNull=${true}") // CHANGED
            val result0 = runStep( // CHANGED
                inputIds = promptIds, // CHANGED
                attentionMask = attentionMask, // CHANGED
                positionIds = positionIds, // CHANGED
                pastTensors = null      // 첫 step이므로 null // CHANGED
            ) // CHANGED

            // logits 읽기 // CHANGED
            val logitsTensorRaw = result0.get("logits") // CHANGED
            val logitsTensor: OnnxTensor = when (logitsTensorRaw) { // CHANGED
                is java.util.Optional<*> -> { // CHANGED
                    @Suppress("UNCHECKED_CAST") // CHANGED
                    (logitsTensorRaw as java.util.Optional<OnnxValue>).orElse(null) as? OnnxTensor // CHANGED
                        ?: throw IllegalStateException("logits 텐서를 가져올 수 없습니다(Optional 비어 있음)") // CHANGED
                } // CHANGED
                is OnnxTensor -> logitsTensorRaw // CHANGED
                else -> throw IllegalStateException("logits 출력이 OnnxTensor가 아닙니다: ${logitsTensorRaw?.javaClass}") // CHANGED
            } // CHANGED

            val logits = logitsTensor.value as Array<Array<FloatArray>> // CHANGED
            Log.d("Float32LlmRunner", "logits shape: [${logits.size}, ${logits[0].size}, ${logits[0][0].size}]") // CHANGED

            val nextId0 = argmax(logits[0].last()) // CHANGED
            generated += nextId0.toLong() // CHANGED
            Log.d("Float32LlmRunner", "첫 step 예측 토큰 ID: $nextId0") // CHANGED

            // logits 텐서 정리 // CHANGED
            try { // CHANGED
                logitsTensor.close() // CHANGED
            } catch (e: Exception) { // CHANGED
                Log.w("Float32LlmRunner", "logits 텐서 close 실패(첫 step): ${e.message}") // CHANGED
            } // CHANGED

            // present.* → past_key_values.* 매핑 // CHANGED
            pastTensors = buildPastFromPresent(result0) // CHANGED
            positionOffset += seqLen // CHANGED

            // result0 정리 // CHANGED
            try { // CHANGED
                val outputNames = session!!.outputNames.toList() // CHANGED
                outputNames.forEach { name -> // CHANGED
                    if (name == "logits") return@forEach // CHANGED
                    if (name.startsWith("present.")) { // CHANGED
                        // pastTensors로 가져간 것이라 여기서 닫지 않음 // CHANGED
                        return@forEach // CHANGED
                    } // CHANGED
                    val v = result0.get(name) // CHANGED
                    val t: OnnxTensor? = when (v) { // CHANGED
                        is java.util.Optional<*> -> { // CHANGED
                            @Suppress("UNCHECKED_CAST") // CHANGED
                            (v as java.util.Optional<OnnxValue>).orElse(null) as? OnnxTensor // CHANGED
                        } // CHANGED
                        is OnnxTensor -> v // CHANGED
                        else -> null // CHANGED
                    } // CHANGED
                    t?.let { // CHANGED
                        try { // CHANGED
                            it.close() // CHANGED
                        } catch (e: Exception) { // CHANGED
                            Log.w("Float32LlmRunner", "출력 텐서 close 실패(첫 step): $name, ${e.message}") // CHANGED
                        } // CHANGED
                    } // CHANGED
                } // CHANGED
            } catch (e: Exception) { // CHANGED
                Log.w("Float32LlmRunner", "첫 step 결과 정리 중 예외: ${e.message}") // CHANGED
            } finally { // CHANGED
                try { // CHANGED
                    result0.close() // CHANGED
                } catch (_: Exception) {} // CHANGED
            } // CHANGED

            // 이미 maxTokens 1개만 원하면 여기서 끝 // CHANGED
            if (maxTokens <= 1) { // CHANGED
                val genArray = generated.map { it.toInt() }.toIntArray() // CHANGED
                Log.d("Float32LlmRunner", "생성 완료(1 step): ${generated.size}개 토큰") // CHANGED
                return tok.decode(genArray) // CHANGED
            } // CHANGED

            // ======================= 이후 step: 1토큰씩 생성 ======================= // CHANGED
            var lastId = generated.last().toLong() // CHANGED

            for (step in 1 until maxTokens) { // CHANGED
                if (eosId != null && lastId.toInt() == eosId) { // CHANGED
                    Log.d("Float32LlmRunner", "eos 토큰 감지 → 생성 중단 (step=$step)") // CHANGED
                    break // CHANGED
                } // CHANGED

                val inputIdsStep = longArrayOf(lastId) // CHANGED
                val attentionMask = longArrayOf(1L) // CHANGED
                val positionIds = longArrayOf(positionOffset) // CHANGED
                Log.d( // CHANGED
                    "Float32LlmRunner", // CHANGED
                    "=== step $step 실행 (inputId=$lastId, positionOffset=$positionOffset) ===" // CHANGED
                ) // CHANGED

                val result = runStep( // CHANGED
                    inputIds = inputIdsStep, // CHANGED
                    attentionMask = attentionMask, // CHANGED
                    positionIds = positionIds, // CHANGED
                    pastTensors = pastTensors // CHANGED
                ) // CHANGED

                // 이전 step의 past 텐서들 닫기 // CHANGED
                pastTensors?.forEach { (name, tensor) -> // CHANGED
                    try { // CHANGED
                        tensor.close() // CHANGED
                    } catch (e: Exception) { // CHANGED
                        Log.w("Float32LlmRunner", "past 텐서 close 실패: $name, ${e.message}") // CHANGED
                    } // CHANGED
                } // CHANGED

                // logits // CHANGED
                val logitsTensorRaw2 = result.get("logits") // CHANGED
                val logitsTensor2: OnnxTensor = when (logitsTensorRaw2) { // CHANGED
                    is java.util.Optional<*> -> { // CHANGED
                        @Suppress("UNCHECKED_CAST") // CHANGED
                        (logitsTensorRaw2 as java.util.Optional<OnnxValue>).orElse(null) as? OnnxTensor // CHANGED
                            ?: throw IllegalStateException("logits 텐서를 가져올 수 없습니다(Optional 비어 있음)") // CHANGED
                    } // CHANGED
                    is OnnxTensor -> logitsTensorRaw2 // CHANGED
                    else -> throw IllegalStateException("logits 출력이 OnnxTensor가 아닙니다: ${logitsTensorRaw2?.javaClass}") // CHANGED
                } // CHANGED

                val logits2 = logitsTensor2.value as Array<Array<FloatArray>> // CHANGED
                val nextId = argmax(logits2[0].last()) // CHANGED
                generated += nextId.toLong() // CHANGED
                lastId = nextId.toLong() // CHANGED
                positionOffset += 1L // CHANGED

                Log.d("Float32LlmRunner", "step $step 예측 토큰 ID: $nextId") // CHANGED

                try { // CHANGED
                    logitsTensor2.close() // CHANGED
                } catch (e: Exception) { // CHANGED
                    Log.w("Float32LlmRunner", "logits 텐서 close 실패(step=$step): ${e.message}") // CHANGED
                } // CHANGED

                // 새 past 세팅 // CHANGED
                pastTensors = buildPastFromPresent(result) // CHANGED

                // 나머지 출력 텐서들 정리 // CHANGED
                try { // CHANGED
                    val outputNames = session!!.outputNames.toList() // CHANGED
                    outputNames.forEach { name -> // CHANGED
                        if (name == "logits") return@forEach // CHANGED
                        if (name.startsWith("present.")) { // CHANGED
                            // pastTensors로 가져간 것이라 여기서 닫지 않음 // CHANGED
                            return@forEach // CHANGED
                        } // CHANGED
                        val v = result.get(name) // CHANGED
                        val t: OnnxTensor? = when (v) { // CHANGED
                            is java.util.Optional<*> -> { // CHANGED
                                @Suppress("UNCHECKED_CAST") // CHANGED
                                (v as java.util.Optional<OnnxValue>).orElse(null) as? OnnxTensor // CHANGED
                            } // CHANGED
                            is OnnxTensor -> v // CHANGED
                            else -> null // CHANGED
                        } // CHANGED
                        t?.let { // CHANGED
                            try { // CHANGED
                                it.close() // CHANGED
                            } catch (e: Exception) { // CHANGED
                                Log.w("Float32LlmRunner", "출력 텐서 close 실패(step=$step): $name, ${e.message}") // CHANGED
                            } // CHANGED
                        } // CHANGED
                    } // CHANGED
                } catch (e: Exception) { // CHANGED
                    Log.w("Float32LlmRunner", "step $step 결과 정리 중 예외: ${e.message}") // CHANGED
                } finally { // CHANGED
                    try { // CHANGED
                        result.close() // CHANGED
                    } catch (_: Exception) {} // CHANGED
                } // CHANGED
            } // CHANGED

        } finally { // CHANGED
            // 마지막 pastTensors 정리 // CHANGED
            pastTensors?.forEach { (name, tensor) -> // CHANGED
                try { // CHANGED
                    tensor.close() // CHANGED
                } catch (e: Exception) { // CHANGED
                    Log.w("Float32LlmRunner", "마무리 단계 past 텐서 close 실패: $name, ${e.message}") // CHANGED
                } // CHANGED
            } // CHANGED
        } // CHANGED

        val genArray = generated.map { it.toInt() }.toIntArray() // CHANGED
        Log.d("Float32LlmRunner", "생성 완료: ${generated.size}개 토큰") // CHANGED
        return tok.decode(genArray) // CHANGED
    }

    // ======================= KV 캐시 관련 코드 ======================= // CHANGED

    // CHANGED: KV 캐시 관련 헬퍼 함수 (멀티 스텝 생성에 사용) // CHANGED
    private fun buildPastFromPresent(result: OrtSession.Result): MutableMap<String, OnnxTensor> { // CHANGED
        val past = mutableMapOf<String, OnnxTensor>() // CHANGED
        val envLocal = env ?: throw IllegalStateException("OrtEnvironment is null") // CHANGED

        for (layer in 0..23) { // CHANGED
            for (kind in listOf("key", "value")) { // CHANGED
                val presentName = "present.$layer.$kind" // CHANGED
                val pastName = "past_key_values.$layer.$kind" // CHANGED

                val raw = result.get(presentName) ?: continue // CHANGED

                val presentTensor: OnnxTensor? = when (raw) { // CHANGED
                    is java.util.Optional<*> -> { // CHANGED
                        @Suppress("UNCHECKED_CAST") // CHANGED
                        (raw as java.util.Optional<OnnxValue>).orElse(null) as? OnnxTensor // CHANGED
                    } // CHANGED
                    is OnnxTensor -> raw // CHANGED
                    is OnnxValue -> raw as? OnnxTensor // CHANGED
                    else -> null // CHANGED
                } // CHANGED

                if (presentTensor == null) { // CHANGED
                    Log.w("Float32LlmRunner", "present 출력에서 텐서를 가져오지 못함: $presentName") // CHANGED
                    continue // CHANGED
                } // CHANGED

                val tInfo = presentTensor.info as TensorInfo // CHANGED
                val shape = tInfo.shape // CHANGED

                // value는 보통 float[][][][] 형태 (Kotlin: Array<Array<Array<FloatArray>>>) // CHANGED
                @Suppress("UNCHECKED_CAST") // CHANGED
                val data = presentTensor.value as Array<Array<Array<FloatArray>>> // CHANGED

                // 2) 여기서 "새 텐서"를 만든다. (allocator 인자 X) // CHANGED
                val pastTensor = OnnxTensor.createTensor(envLocal, data as Any) // CHANGED

                // 원래 present 텐서는 바로 닫아도 됨 // CHANGED
                try { // CHANGED
                    presentTensor.close() // CHANGED
                } catch (e: Exception) { // CHANGED
                    Log.w("Float32LlmRunner", "present 텐서 close 실패: $presentName, ${e.message}") // CHANGED
                } // CHANGED

                past[pastName] = pastTensor // CHANGED
                Log.d( // CHANGED
                    "Float32LlmRunner", // CHANGED
                    "present → past 복사: $presentName → $pastName, shape=${shape.contentToString()}" // CHANGED
                ) // CHANGED
            } // CHANGED
        } // CHANGED

        return past // CHANGED
    } // CHANGED

    private fun runStep(
        inputIds: LongArray,
        attentionMask: LongArray,
        positionIds: LongArray,
        pastTensors: Map<String, OnnxTensor>?
    ): OrtSession.Result {
        val sess = session ?: throw IllegalStateException("ONNX session is null")
        val envLocal = env ?: throw IllegalStateException("OrtEnvironment is null")

        val inputs = mutableMapOf<String, OnnxTensor>()

        // 기본 입력 3개: shape [1, seq_len]
        val seqLen = inputIds.size.toLong()
        Log.d("Float32LlmRunner", "입력 shape: [1, $seqLen]")

        inputs["input_ids"] = OnnxTensor.createTensor(envLocal, arrayOf(inputIds))
        inputs["attention_mask"] = OnnxTensor.createTensor(envLocal, arrayOf(attentionMask))
        inputs["position_ids"] = OnnxTensor.createTensor(envLocal, arrayOf(positionIds))

        val sessionInputs = sess.inputInfo

        // KV 캐시 세팅
        if (pastTensors == null) {
            // 🔹 첫 step: past_key_values.*를 길이 0 텐서로 초기화
            Log.d("Float32LlmRunner", "첫 step: past_key_values.* 초기화 중...")

            val batchSize = 1L // input_ids의 batch size

            sessionInputs.forEach { (name, valueInfo) ->
                if (name.startsWith("past_key_values")) {
                    val tInfo = valueInfo.info as? TensorInfo
                        ?: throw RuntimeException("past_key_values 입력 ${name}의 TensorInfo를 가져올 수 없음")

                    val originalShape = tInfo.shape
                    Log.d(
                        "Float32LlmRunner",
                        "past_key_values 입력: $name, 원본 shape: ${originalShape.contentToString()}"
                    )

                    // 일반적으로 [batch, num_heads, past_seq_len, head_dim]
                    val numHeads = originalShape.find { it > 0 } ?: 8L
                    val headDim = originalShape.findLast { it > 0 } ?: 128L

                    val shape = LongArray(originalShape.size) { i ->
                        when {
                            originalShape[i] < 0 -> {
                                when (i) {
                                    0 -> batchSize  // batch size = 1
                                    1 -> numHeads   // num_heads
                                    2 -> 0L         // past_seq_len = 0 (첫 스텝)
                                    3 -> headDim    // head_dim
                                    else -> 1L
                                }
                            }
                            else -> originalShape[i]
                        }
                    }

                    Log.d(
                        "Float32LlmRunner",
                        "past_key_values shape 변환: ${originalShape.contentToString()} -> ${shape.contentToString()}"
                    )

                    val elementCount = shape.fold(1L) { acc, d ->
                        require(d >= 0) { "shape에 음수 값이 있습니다: ${shape.contentToString()}" }
                        acc * d
                    }

                    val data = FloatArray(elementCount.toInt()) // 전부 0으로 초기화

                    try {
                        val tensor = OnnxTensor.createTensor(envLocal, FloatBuffer.wrap(data), shape)
                        inputs[name] = tensor
                        Log.d(
                            "Float32LlmRunner",
                            "past_key_values 초기화: $name, shape: ${shape.contentToString()}, size: $elementCount"
                        )
                    } catch (e: Exception) {
                        Log.e("Float32LlmRunner", "past_key_values $name 초기화 실패", e)
                        throw RuntimeException("past_key_values $name 초기화 실패: ${e.message}", e)
                    }
                }
            }

            Log.d("Float32LlmRunner", "past_key_values 초기화 완료")
        } else {
            // 🔹 이후 step: 이전 present.*를 past_key_values.*로 매핑
            Log.d("Float32LlmRunner", "이후 step: present.* → past_key_values.* 매핑 중...")
            pastTensors.forEach { (name, tensor) ->
                inputs[name] = tensor
            }
            Log.d("Float32LlmRunner", "past_key_values 매핑 완료: ${pastTensors.size}개")
        }

        // 입력 정보 로깅 (디버깅용)
        Log.d("Float32LlmRunner", "ONNX 세션 실행 전 입력 확인:")
        inputs.forEach { (name, tensor) ->
            Log.d("Float32LlmRunner", "  입력: $name, 타입: ${tensor.javaClass.simpleName}")
        }

        Log.d("Float32LlmRunner", "ONNX 세션 실행 중... (입력 개수: ${inputs.size})")

        val result = try {
            sess.run(inputs)
        } finally {
            // 입력 텐서 정리 (past는 재사용되므로 제외)
            inputs.forEach { (name, tensor) ->
                if (pastTensors == null || !name.startsWith("past_key_values")) {
                    try {
                        tensor.close()
                    } catch (e: Exception) {
                        Log.w("Float32LlmRunner", "입력 텐서 close 실패: $name, ${e.message}")
                    }
                }
            }
        }

        val outputCount = result.size()
        Log.d("Float32LlmRunner", "ONNX 세션 실행 완료 (출력 개수: $outputCount)")

        return result
    }



    private fun copyAsset(assetName: String, outFile: File): File {
        if (!outFile.exists()) {
            appContext.assets.open(assetName).use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            }
        }
        return outFile
    }

    private fun argmax(arr: FloatArray): Int {
        var maxIdx = 0
        var maxVal = Float.NEGATIVE_INFINITY
        for (i in arr.indices) {
            val v = arr[i]
            if (v > maxVal) {
                maxVal = v
                maxIdx = i
            }
        }
        return maxIdx
    }

    fun close() {
        session?.close()
        env?.close()
        session = null
        env = null
        tokenizer = null
        initialized = false
    }
}


