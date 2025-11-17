package com.sajaguys.phishing.platform.onnx.llm

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import java.io.File
import java.io.FileOutputStream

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
        if (initialized) return
        env = OrtEnvironment.getEnvironment()
        // 외부 가중치(model.onnx_data) 참조를 위해 파일 기반 로드로 변경
        val modelDir = File(appContext.filesDir, "float32")
        if (!modelDir.exists()) modelDir.mkdirs()
        val modelPath = copyAsset("$assetDir/model.onnx", File(modelDir, "model.onnx"))
        // 존재한다면 onnx_data도 복사
        val dataAsset = "$assetDir/model.onnx_data"
        runCatching {
            copyAsset(dataAsset, File(modelDir, "model.onnx_data"))
        }
        session = env!!.createSession(modelPath.absolutePath, OrtSession.SessionOptions())
        tokenizer = LlmTokenizer(appContext, assetDir).also { it.init() }
        initialized = true
    }

    fun isReady(): Boolean = initialized && session != null && tokenizer != null

    /**
     * 간단 실행: 프롬프트를 받아 단일 패스로 logits만 얻어오는 골격.
     * 실제 오토리그레시브 루프/ KV 캐시는 후속 구현에서 처리.
     */
    fun evaluatePromptOnce(prompt: String): FloatArray {
        check(isReady()) { "Float32LlmRunner is not initialized" }
        val inputIds = tokenizer!!.encode(prompt)
        require(inputIds.isNotEmpty()) { "토크나이저가 유효한 input_ids를 생성하지 못했습니다(임시 골격)." }

        val inputIdsTensor = OnnxTensor.createTensor(
            env,
            arrayOf(inputIds.map { it.toLong() }.toLongArray())
        )
        val attentionMaskTensor = OnnxTensor.createTensor(
            env,
            arrayOf(LongArray(inputIds.size) { 1L })
        )
        val positionIdsTensor = OnnxTensor.createTensor(
            env,
            arrayOf(LongArray(inputIds.size) { it.toLong() })
        )

        val inputs = hashMapOf<String, OnnxTensor>(
            "input_ids" to inputIdsTensor,
            "attention_mask" to attentionMaskTensor,
            "position_ids" to positionIdsTensor
        )
        // KV cache 빈 텐서 준비 (레이어 수 24 가정)
        val pastShape = longArrayOf(1, 8, 0, 128)
        for (i in 0 until 24) {
            inputs["past_key_values.$i.key"] = OnnxTensor.createTensor(env, FloatBuffer.wrap(FloatArray(0)), pastShape)
            inputs["past_key_values.$i.value"] = OnnxTensor.createTensor(env, FloatBuffer.wrap(FloatArray(0)), pastShape)
        }

        val outs = session!!.run(inputs as Map<String, OnnxTensor>)
        // outs[0] = logits [1, seq_len, vocab_size] → 마지막 토큰 로짓만 간단 추출
        val logits = outs[0].value as Array<Array<FloatArray>>
        val last = logits[0].last()
        // 리소스 정리
        inputIdsTensor.close()
        attentionMaskTensor.close()
        positionIdsTensor.close()
        outs.close()
        return last
    }

    /**
     * 오토리그레시브 생성(간이 구현):
     * - 초기 프롬프트 전체 토큰으로 1패스 실행
     * - 이후 1 토큰씩 입력하며 KV 캐시 업데이트
     * - eos 또는 maxTokens 도달 시 중단
     */
    fun generate(prompt: String, maxTokens: Int = 64): String {
        check(isReady()) { "Float32LlmRunner is not initialized" }
        val tok = tokenizer!!
        var inputIds = tok.encode(prompt).map { it.toLong() }.toLongArray()
        require(inputIds.isNotEmpty()) { "토크나이저 인코딩 결과가 비어있습니다." }
        var seqLen = inputIds.size
        var attention = LongArray(seqLen) { 1L }
        var position = LongArray(seqLen) { it.toLong() }

        // 초기 입력 텐서
        fun createInputs(ids: LongArray, attn: LongArray, pos: LongArray, past: Array<OnnxTensor>?): HashMap<String, OnnxTensor> {
            val map = HashMap<String, OnnxTensor>()
            map["input_ids"] = OnnxTensor.createTensor(env, arrayOf(ids))
            map["attention_mask"] = OnnxTensor.createTensor(env, arrayOf(attn))
            map["position_ids"] = OnnxTensor.createTensor(env, arrayOf(pos))
            if (past == null) {
                val pastShape = longArrayOf(1, 8, 0, 128)
                for (i in 0 until 24) {
                    map["past_key_values.$i.key"] = OnnxTensor.createTensor(env, FloatBuffer.wrap(FloatArray(0)), pastShape)
                    map["past_key_values.$i.value"] = OnnxTensor.createTensor(env, FloatBuffer.wrap(FloatArray(0)), pastShape)
                }
            } else {
                for (i in 0 until 24) {
                    map["past_key_values.$i.key"] = past[i * 2]
                    map["past_key_values.$i.value"] = past[i * 2 + 1]
                }
            }
            return map
        }

        var past: Array<OnnxTensor>? = null
        val generated = ArrayList<Long>()

        // 첫 패스
        run {
            val inputs = createInputs(inputIds, attention, position, past)
            val outs = session!!.run(inputs as Map<String, OnnxTensor>)
            // logits
            val logits = outs[0].value as Array<Array<FloatArray>>
            var nextId = argmax(logits[0].last())
            generated += nextId.toLong()
            // present -> past
            past = Array(48) { idx -> outs[idx + 1] as OnnxTensor }
            // inputs의 텐서는 닫되, past로 재사용되는 출력 텐서는 유지
            inputs["input_ids"]?.close()
            inputs["attention_mask"]?.close()
            inputs["position_ids"]?.close()
            // Nav: outs는 past 텐서 생존을 위해 닫지 않음 (다음 스텝에서 교체 후 정리)
            seqLen += 1
            // 다음 스텝부터는 단일 토큰 입력
            position = longArrayOf((seqLen - 1).toLong())
            inputIds = longArrayOf(nextId.toLong())
        }

        // 반복
        for (t in 1 until maxTokens) {
            val inputs = createInputs(inputIds, longArrayOf(1L), position, past)
            val outs = session!!.run(inputs as Map<String, OnnxTensor>)
            val logits = outs[0].value as Array<Array<FloatArray>>
            val nextId = argmax(logits[0].last())
            generated += nextId.toLong()
            // eos 처리
            val eos = tokenizer?.eosId()
            if (eos != null && nextId == eos) {
                // 입력 텐서 정리
                inputs["input_ids"]?.close()
                inputs["attention_mask"]?.close()
                inputs["position_ids"]?.close()
                // 기존 past 닫기
                past?.forEach { try { it.close() } catch (_: Exception) {} }
                // 새 outs 닫기
                outs.close()
                break
            }
            // KV cache 업데이트
            // 이전 past 닫기
            past?.forEach { try { it.close() } catch (_: Exception) {} }
            past = Array(48) { idx -> outs[idx + 1] as OnnxTensor }
            // 다음 step 준비
            seqLen += 1
            inputIds = longArrayOf(nextId.toLong())
            position = longArrayOf((seqLen - 1).toLong())
            // 입력 텐서 정리
            inputs["input_ids"]?.close()
            inputs["attention_mask"]?.close()
            inputs["position_ids"]?.close()
            // outs는 past 텐서 생존을 위해 닫지 않음 (다음 루프 시작 시 교체 후 정리)
        }

        val genArray = generated.map { it.toInt() }.toIntArray()
        return tokenizer!!.decode(genArray)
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


