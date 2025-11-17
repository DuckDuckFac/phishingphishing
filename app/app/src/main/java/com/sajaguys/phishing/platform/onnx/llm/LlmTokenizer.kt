package com.sajaguys.phishing.platform.onnx.llm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * 최소 동작 보장을 위한 BPE 토크나이저 골격.
 * - tokenizer.json / vocab.json / merges.txt를 로드
 * - 특수 토큰 매핑만 우선 지원 (프롬프트 템플릿용)
 * - 본문 BPE 인코딩은 후속 구현에서 채움
 */
class LlmTokenizer(
    private val appContext: Context,
    private val assetDir: String
) {
    private lateinit var vocab: Map<String, Int>
    private lateinit var specialTokens: Map<String, Int>
    private var eosTokenId: Int? = null

    fun init() {
        // tokenizer.json에서 특수 토큰 우선 파싱
        val tokenizerJson = appContext.assets.open("$assetDir/tokenizer.json")
            .bufferedReader().use { it.readText() }
        val root = JSONObject(tokenizerJson)

        val specials = HashMap<String, Int>()
        // added_tokens가 배열 형태일 수 있음 → 방어적 파싱
        root.optJSONArray("added_tokens")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                if (obj.optBoolean("special", false)) {
                    val content = obj.getString("content")
                    val id = obj.getInt("id")
                    specials[content] = id
                }
            }
        }
        specialTokens = specials

        // eos 토큰 식별
        root.optJSONObject("model")?.opt("eos_token_id")?.let {
            when (it) {
                is Int -> eosTokenId = it
                is Number -> eosTokenId = it.toInt()
            }
        }

        // vocab.json 로드
        val vocabText = appContext.assets.open("$assetDir/vocab.json")
            .bufferedReader().use { it.readText() }
        val vocabJson = JSONObject(vocabText)
        val map = HashMap<String, Int>(vocabJson.length())
        val keys: Iterator<String> = vocabJson.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = vocabJson.getInt(k)
        }
        vocab = map
    }

    fun eosId(): Int? = eosTokenId

    /**
     * 간이 토크나이즈:
     * - 프롬프트 특수 토큰은 정확 매칭
     * - 나머지는 공백 기준 분리 후 vocab에 존재하는 토큰만 매핑
     *   (추후 BPE 인코딩으로 교체 권장)
     */
    fun encode(text: String): IntArray {
        val ids = ArrayList<Int>(text.length / 2)
        // 특수 토큰 경계는 보존
        val specialsSorted = specialTokens.keys.sortedByDescending { it.length }
        var remaining = text
        while (remaining.isNotEmpty()) {
            val matched = specialsSorted.firstOrNull { remaining.startsWith(it) }
            if (matched != null) {
                ids += specialTokens[matched]!!
                remaining = remaining.substring(matched.length)
                continue
            }
            // 공백까지 잘라내기
            val idx = remaining.indexOfFirst { it.isWhitespace() }
            val token = if (idx == -1) remaining else remaining.substring(0, idx)
            if (token.isNotEmpty()) {
                // 완전 매칭 시에만 추가
                vocab[token]?.let { ids += it }
            }
            remaining = if (idx == -1) "" else remaining.substring(idx).dropWhile { it.isWhitespace() }
        }
        return ids.toIntArray()
    }

    fun decode(ids: IntArray): String {
        // 임시: 특수 토큰 역매핑 + vocab 역매핑(존재 시)
        val reverseSpecial = specialTokens.entries.associate { (k, v) -> v to k }
        val reverseVocab = vocab.entries.associate { (k, v) -> v to k }
        return buildString {
            ids.forEach { id ->
                append(reverseSpecial[id] ?: reverseVocab[id] ?: "")
            }
        }
    }
}


