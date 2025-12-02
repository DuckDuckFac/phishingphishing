package com.sajaguys.phishing.platform.onnx.llm

import android.content.Context
import android.util.Log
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
    companion object {
        // 입력 텍스트 최대 길이 (너무 긴 입력으로 인한 OOM 방지용)
        // CHANGED: 분류 용도에 맞게 4000 → 1024로 축소
        private const val MAX_INPUT_CHARS = 1024
        // 토큰 ID 리스트 초기 용량 상한
        private const val MAX_ARRAYLIST_CAP = 4096
        // 전체 토큰 개수 상한 (이 이상은 잘라서 사용)
        // CHANGED: 분류 용도에 맞게 16_384 → 2048로 축소
        private const val MAX_TOKENS = 2048
        // BPE 캐시 최대 엔트리 수
        private const val MAX_BPE_CACHE_SIZE = 50_000
        // BPE word 리스트 최대 크기 (ArrayList.grow() 전에 체크)
        private const val MAX_BPE_WORD_SIZE = 10_000
    }
    private lateinit var vocab: Map<String, Int>
    private lateinit var specialTokens: Map<String, Int>
    private var eosTokenId: Int? = null
    // BPE용 병합 규칙 및 캐시
    private lateinit var bpeRanks: Map<Pair<String, String>, Int>
    // LRU에 가까운 동작을 위해 LinkedHashMap 사용
    private val bpeCache = LinkedHashMap<String, List<String>>(MAX_BPE_CACHE_SIZE / 2, 0.75f, true)
    // GPT-2 byte-level BPE용 바이트 인코더/디코더
    private lateinit var byteEncoder: Map<Int, String>
    private lateinit var byteDecoder: Map<String, Int>

    /**
     * 주어진 토큰(공백으로 나뉜 단어)에 대해 BPE 서브워드 목록을 반환.
     * GPT2-style BPE 알고리즘의 단순 구현.
     */
    private fun bpe(token: String): List<String> {
        if (!::bpeRanks.isInitialized || bpeRanks.isEmpty()) {
            // merges 로드가 안 된 경우에는 토큰 전체를 그대로 사용
            return listOf(token)
        }

        // 캐시 크기 제한 (OOM 방지)
        if (bpeCache.size > MAX_BPE_CACHE_SIZE) {
            Log.w("LlmTokenizer", "bpeCache size=${bpeCache.size} → clear()로 정리")
            bpeCache.clear()
        }

        bpeCache[token]?.let { return it }

        // 안전장치: 지나치게 긴 토큰은 그대로 사용 (OOM 방지)
        if (token.length > 512) {
            Log.w("LlmTokenizer", "BPE 토큰 길이 초과(${token.length}) → 병합 생략")
            return listOf(token)
        }

        // 문자 단위로 분해
        var word = token.map { it.toString() }.toMutableList()
        if (word.size == 1) {
            bpeCache[token] = listOf(token)
            return listOf(token)
        }

        // 초기 word 크기 체크 (너무 크면 BPE 생략)
        if (word.size > MAX_BPE_WORD_SIZE) {
            Log.w("LlmTokenizer", "BPE word 초기 크기 초과(${word.size}) → 병합 생략, token='${token.take(50)}...'")
            bpeCache[token] = listOf(token)
            return listOf(token)
        }

        fun getPairs(symbols: List<String>): Set<Pair<String, String>> {
            val pairs = LinkedHashSet<Pair<String, String>>()
            var prev = symbols[0]
            for (i in 1 until symbols.size) {
                val current = symbols[i]
                pairs.add(prev to current)
                prev = current
            }
            return pairs
        }

        var pairs = getPairs(word)
        if (pairs.isEmpty()) {
            bpeCache[token] = listOf(token)
            return listOf(token)
        }

        var mergeSteps = 0
        while (true) {
            mergeSteps++
            if (mergeSteps > 1024) {
                Log.w("LlmTokenizer", "BPE 병합 단계 초과($mergeSteps) → 조기 종료")
                break
            }
            // word 크기 체크를 루프 시작 시점에 수행 (newWord 생성 전)
            if (word.size > MAX_BPE_WORD_SIZE) {
                Log.e("LlmTokenizer", "word size 이상치: ${word.size}, token='${token.take(50)}...', mergeSteps=$mergeSteps")
                break
            }
            // rank가 가장 낮은(우선순위가 높은) pair 선택
            var bestPair: Pair<String, String>? = null
            var bestRank = Int.MAX_VALUE
            
            for (pair in pairs) {
                val rank = bpeRanks[pair] ?: continue
                if (rank < bestRank) {
                    bestRank = rank
                    bestPair = pair
                }
            }
            
            if (bestPair == null) {
                // 더 이상 병합할 pair가 없는 경우 → 종료
                break
            }
            
            val (bestFirst, bestSecond) = bestPair!!

            // newWord 생성 시 초기 용량을 word.size로 설정 (메모리 재할당 최소화)
            // 단, MAX_BPE_WORD_SIZE를 초과하지 않도록 제한
            val initialCapacity = word.size.coerceAtMost(MAX_BPE_WORD_SIZE)
            val newWord = ArrayList<String>(initialCapacity)
            var i = 0
            while (i < word.size) {
                // newWord 크기 체크 (add 전에)
                if (newWord.size >= MAX_BPE_WORD_SIZE) {
                    Log.e("LlmTokenizer", "newWord 크기 상한 도달(${newWord.size}) → 조기 종료, token='${token.take(50)}...'")
                    break
                }
                if (i < word.size - 1 &&
                    word[i] == bestFirst &&
                    word[i + 1] == bestSecond
                ) {
                    newWord.add(word[i] + word[i + 1])
                    i += 2
                } else {
                    newWord.add(word[i])
                    i += 1
                }
            }
            word = newWord
            if (word.size == 1) break
            pairs = getPairs(word)
            if (pairs.isEmpty()) break
        }

        val result = word.toList()
        bpeCache[token] = result
        return result
    }

    fun init() {
        try {
            Log.d("LlmTokenizer", "=== 토크나이저 초기화 시작 ===")
            Log.d("LlmTokenizer", "assetDir: $assetDir")
            
            // tokenizer.json에서 특수 토큰 우선 파싱
            val tokenizerPath = "$assetDir/tokenizer.json"
            Log.d("LlmTokenizer", "tokenizer.json 로드 시도: $tokenizerPath")
            
            val tokenizerJson = try {
                appContext.assets.open(tokenizerPath)
                    .bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                Log.e("LlmTokenizer", "tokenizer.json 파일 읽기 실패: $tokenizerPath", e)
                throw RuntimeException("tokenizer.json 파일을 읽을 수 없습니다: $tokenizerPath", e)
            }
            
            Log.d("LlmTokenizer", "tokenizer.json 파일 크기: ${tokenizerJson.length} bytes")
            
            val root = try {
                JSONObject(tokenizerJson)
            } catch (e: Exception) {
                Log.e("LlmTokenizer", "tokenizer.json JSON 파싱 실패", e)
                throw RuntimeException("tokenizer.json 파싱 실패", e)
            }
            
            Log.d("LlmTokenizer", "tokenizer.json 파싱 완료")

            val specials = HashMap<String, Int>()
            // added_tokens가 배열 형태일 수 있음 → 방어적 파싱
            val addedTokensArray = root.optJSONArray("added_tokens")
            Log.d("LlmTokenizer", "added_tokens 배열 존재: ${addedTokensArray != null}")
            
            addedTokensArray?.let { arr ->
                Log.d("LlmTokenizer", "added_tokens 배열 길이: ${arr.length()}")
                for (i in 0 until arr.length()) {
                    try {
                        val obj = arr.getJSONObject(i)
                        if (obj.optBoolean("special", false)) {
                            val content = obj.getString("content")
                            val id = obj.getInt("id")
                            specials[content] = id
                            Log.d("LlmTokenizer", "특수 토큰 추가: '$content' -> $id")
                        }
                    } catch (e: Exception) {
                        Log.w("LlmTokenizer", "added_tokens[$i] 파싱 실패", e)
                    }
                }
            }
            specialTokens = specials
            Log.d("LlmTokenizer", "특수 토큰 개수: ${specialTokens.size}")

            // eos 토큰 식별
            val modelObj = root.optJSONObject("model")
            Log.d("LlmTokenizer", "model 객체 존재: ${modelObj != null}")
            
            modelObj?.opt("eos_token_id")?.let {
                when (it) {
                    is Int -> eosTokenId = it
                    is Number -> eosTokenId = it.toInt()
                }
                Log.d("LlmTokenizer", "eos_token_id: $eosTokenId")
            }

            // vocab.json 로드
            val vocabPath = "$assetDir/vocab.json"
            Log.d("LlmTokenizer", "vocab.json 로드 시도: $vocabPath")
            
            val vocabText = try {
                appContext.assets.open(vocabPath)
                    .bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                Log.e("LlmTokenizer", "vocab.json 파일 읽기 실패: $vocabPath", e)
                throw RuntimeException("vocab.json 파일을 읽을 수 없습니다: $vocabPath", e)
            }
            
            Log.d("LlmTokenizer", "vocab.json 파일 크기: ${vocabText.length} bytes")
            
            val vocabJson = try {
                JSONObject(vocabText)
            } catch (e: Exception) {
                Log.e("LlmTokenizer", "vocab.json JSON 파싱 실패", e)
                throw RuntimeException("vocab.json 파싱 실패", e)
            }
            
            Log.d("LlmTokenizer", "vocab.json 파싱 완료, 키 개수: ${vocabJson.length()}")
            
            val map = HashMap<String, Int>(vocabJson.length())
            val keys: Iterator<String> = vocabJson.keys()
            var loadedCount = 0
            while (keys.hasNext()) {
                val k = keys.next()
                try {
                    map[k] = vocabJson.getInt(k)
                    loadedCount++
                    if (loadedCount <= 5) {
                        Log.d("LlmTokenizer", "vocab 샘플: '$k' -> ${map[k]}")
                    }
                } catch (e: Exception) {
                    Log.w("LlmTokenizer", "vocab 키 '$k' 파싱 실패", e)
                }
            }
            vocab = map
            Log.d("LlmTokenizer", "vocab 로드 완료: ${vocab.size}개 토큰")

            // merges.txt 로드 (BPE 병합 규칙)
            val mergesPath = "$assetDir/merges.txt"
            Log.d("LlmTokenizer", "merges.txt 로드 시도: $mergesPath")
            val mergesText = try {
                appContext.assets.open(mergesPath)
                    .bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                Log.e("LlmTokenizer", "merges.txt 파일 읽기 실패: $mergesPath", e)
                throw RuntimeException("merges.txt 파일을 읽을 수 없습니다: $mergesPath", e)
            }

            val ranks = HashMap<Pair<String, String>, Int>()
            var lineIndex = 0
            mergesText.lineSequence().forEach { line ->
                val trimmed = line.trim()
                // 주석 / 빈 줄 / 헤더는 스킵
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    return@forEach
                }
                val parts = trimmed.split(" ")
                if (parts.size >= 2) {
                    val pair = parts[0] to parts[1]
                    // 앞에 나오는 병합일수록 낮은 rank
                    ranks[pair] = lineIndex
                    if (lineIndex < 5) {
                        Log.d("LlmTokenizer", "merges 샘플: '${parts[0]}' '${parts[1]}' (rank=$lineIndex)")
                    }
                    lineIndex++
                }
            }
            bpeRanks = ranks
            Log.d("LlmTokenizer", "merges 로드 완료: ${bpeRanks.size}개 규칙")

            // GPT-2 byte-level BPE용 바이트 인코더/디코더 초기화
            initByteEncoder()
            Log.d("LlmTokenizer", "=== 토크나이저 초기화 완료 ===")
            
        } catch (e: Exception) {
            Log.e("LlmTokenizer", "토크나이저 초기화 실패", e)
            throw e
        }
    }

    fun eosId(): Int? = eosTokenId

    /**
     * UNK 토큰 ID를 찾는 함수
     * vocab에 없는 토큰을 대체할 때 사용
     */
    private fun getUnkId(): Int {
        // 1순위: endoftext
        specialTokens["<|endoftext|>"]?.let { return it }
        // 2순위: stop
        specialTokens["<|stop|>"]?.let { return it }
        // 3순위: vocab의 <unk>
        vocab["<unk>"]?.let { return it }
        // 4순위: eos_token_id
        eosTokenId?.let { return it }
        // 마지막: 0
        return 0
    }

    /**
     * 간이 토크나이즈:
     * - 프롬프트 특수 토큰은 정확 매칭
     * - 나머지는 공백 기준 분리 후 vocab에 존재하는 토큰만 매핑
     * - vocab에 없는 토큰은 UNK로 대체 (0개 방지)
     *   (추후 BPE 인코딩으로 교체 권장)
     */
    fun encode(text: String): IntArray {
        Log.d("LlmTokenizer", "=== 인코딩 시작 ===")
        Log.d("LlmTokenizer", "원본 텍스트: '$text'")
        Log.d("LlmTokenizer", "원본 텍스트 길이: ${text.length}")
        Log.d("LlmTokenizer", "vocab 초기화 여부: ${::vocab.isInitialized}")
        Log.d("LlmTokenizer", "specialTokens 초기화 여부: ${::specialTokens.isInitialized}")
        Log.d("LlmTokenizer", "vocab 크기: ${if (::vocab.isInitialized) vocab.size else 0}")
        Log.d("LlmTokenizer", "specialTokens 크기: ${if (::specialTokens.isInitialized) specialTokens.size else 0}")
        
        // 1) 너무 긴 입력은 먼저 잘라서 사용 (OOM 방지)
        var safeText = text
        if (safeText.length > MAX_INPUT_CHARS) {
            Log.w("LlmTokenizer", "입력 텍스트가 너무 김(${safeText.length}) → ${MAX_INPUT_CHARS}자로 잘라서 사용")
            safeText = safeText.substring(0, MAX_INPUT_CHARS)
        }

        val unkId = getUnkId()
        Log.d("LlmTokenizer", "UNK 토큰 ID: $unkId")

        // 2) ArrayList 초기 용량을 과하게 잡지 않기
        val estimated = (safeText.length / 2).coerceAtMost(MAX_ARRAYLIST_CAP)
        val ids = ArrayList<Int>(estimated.coerceAtLeast(16))
        val specialsSorted = specialTokens.keys.sortedByDescending { it.length }
        Log.d("LlmTokenizer", "특수 토큰 목록: ${specialsSorted.take(5)}...")
        
        // ❶ 모델에 없는 커스텀 마커는 미리 제거
        var remaining = safeText
            .replace("<|user|>", "")
            .replace("<|assistant|>", "")
            .replace("<|system|>", "")
            .replace("<|endofturn|>", "")
            .trim()
        
        Log.d("LlmTokenizer", "커스텀 마커 제거 후 텍스트: '$remaining'")
        
        var iteration = 0
        while (remaining.isNotEmpty()) {
            iteration++
            if (iteration > 2000) {
                Log.w("LlmTokenizer", "인코딩 루프가 너무 많이 반복됨 (${iteration}회), 중단")
                break
            }
            // 토큰 개수 상한 보호
            if (ids.size > MAX_TOKENS) {
                Log.w("LlmTokenizer", "토큰 개수 상한 초과: ${ids.size} → 이후 토큰 무시")
                break
            }
            
            // ❷ 특수 토큰 먼저 매칭
            val matched = specialsSorted.firstOrNull { remaining.startsWith(it) }
            if (matched != null) {
                val tokenId = specialTokens[matched]
                if (tokenId != null) {
                    ids += tokenId
                    Log.d("LlmTokenizer", "특수 토큰 매칭: '$matched' -> $tokenId")
                    remaining = remaining.substring(matched.length).trimStart()
                    continue
                } else {
                    Log.w("LlmTokenizer", "특수 토큰 '$matched'의 ID를 찾을 수 없음")
                }
            }
            
            // ❸ 일반 텍스트는 공백 기준 자르기
            val idx = remaining.indexOfFirst { it.isWhitespace() }
            val token = if (idx == -1) remaining else remaining.substring(0, idx)
            
            if (token.isNotEmpty()) {
                // 바이트 레벨 인코딩 후 BPE 기반 서브워드 분해 (한글 포함 전체에 적용)
                val encodedToken = byteEncode(token)
                val subTokens = bpe(encodedToken)
                // 서브토큰이 비정상적으로 많으면 통째로 UNK로 처리 (메모리 보호)
                if (subTokens.isEmpty() || subTokens.size > MAX_ARRAYLIST_CAP) {
                    ids += unkId
                    if (ids.size <= 10) {
                        Log.w(
                            "LlmTokenizer",
                            "BPE 결과 토큰이 ${subTokens.size}개 → UNK($unkId)로 대체 (token='$token')"
                        )
                    }
                } else {
                    subTokens.forEach { sub ->
                        val vocabId = vocab[sub]
                        if (vocabId != null) {
                            ids += vocabId
                            if (ids.size <= 10) {
                                Log.d("LlmTokenizer", "BPE 매칭: '$sub' -> $vocabId")
                            }
                        } else {
                            ids += unkId
                            if (ids.size <= 10) {
                                Log.w("LlmTokenizer", "vocab에 없는 BPE 토큰: '$sub', UNK($unkId)로 대체")
                            }
                        }
                    }
                }
            }
            
            remaining = if (idx == -1) "" else remaining.substring(idx).dropWhile { it.isWhitespace() }
        }
        
        // ❹ 혹시라도 0개면 UNK 하나 추가
        if (ids.isEmpty()) {
            Log.w("LlmTokenizer", "인코딩 결과 토큰이 0개 → UNK 토큰 하나 추가")
            ids += unkId
        }

        Log.d("LlmTokenizer", "인코딩 완료: ${ids.size}개 토큰 생성")
        Log.d("LlmTokenizer", "생성된 토큰 ID (처음 10개): ${ids.take(10)}")
        Log.d("LlmTokenizer", "encode 종료 직전 ids.size=${ids.size}")
        return ids.toIntArray()
    }

    fun decode(ids: IntArray): String {
        // 특수 토큰 역매핑 + vocab 역매핑(존재 시)
        val reverseSpecial = specialTokens.entries.associate { (k, v) -> v to k }
        val reverseVocab = vocab.entries.associate { (k, v) -> v to k }

        // 1단계: BPE 토큰들을 이어서 "바이트 인코딩된 문자열"로 복원
        val encoded = buildString {
            ids.forEach { id ->
                append(reverseSpecial[id] ?: reverseVocab[id] ?: "")
            }
        }

        // 2단계: 바이트 디코딩을 통해 원래 UTF-8 문자열 복원
        return byteDecode(encoded)
    }

    /**
     * GPT-2 Byte-level BPE용 바이트 인코더/디코더 초기화.
     * HuggingFace의 bytes_to_unicode 알고리즘 포팅.
     */
    private fun initByteEncoder() {
        val bs = mutableListOf<Int>()
        val cs = mutableListOf<Int>()

        // 기본으로 직접 표현 가능한 코드 포인트들
        for (b in 33..126) {
            bs.add(b)
            cs.add(b)
        }
        for (b in 161..172) {
            bs.add(b)
            cs.add(b)
        }
        for (b in 174..255) {
            bs.add(b)
            cs.add(b)
        }

        var n = 0
        for (b in 0..255) {
            if (!bs.contains(b)) {
                bs.add(b)
                cs.add(256 + n)
                n++
            }
        }

        val enc = HashMap<Int, String>(256)
        val dec = HashMap<String, Int>(256)
        for (i in bs.indices) {
            val b = bs[i]
            val c = cs[i]
            val ch = c.toChar().toString()
            enc[b] = ch
            dec[ch] = b
        }

        byteEncoder = enc
        byteDecoder = dec
        Log.d("LlmTokenizer", "byteEncoder/byteDecoder 초기화 완료 (size=${byteEncoder.size})")
    }

    /**
     * UTF-8 문자열을 GPT-2 byte-level BPE용 "바이트 인코딩 문자열"로 변환.
     */
    private fun byteEncode(text: String): String {
        if (!::byteEncoder.isInitialized) return text
        val bytes = text.toByteArray(Charsets.UTF_8)
        val sb = StringBuilder(bytes.size)
        for (b in bytes) {
            val key = b.toInt() and 0xFF
            val mapped = byteEncoder[key] ?: key.toChar().toString()
            sb.append(mapped)
        }
        return sb.toString()
    }

    /**
     * GPT-2 byte-level BPE 문자열을 UTF-8 문자열로 복원.
     */
    private fun byteDecode(encoded: String): String {
        if (!::byteDecoder.isInitialized) return encoded
        val byteList = ArrayList<Byte>(encoded.length)
        for (ch in encoded) {
            val s = ch.toString()
            val b = byteDecoder[s] ?: (ch.code and 0xFF)
            byteList.add(b.toByte())
        }
        return byteList.toByteArray().toString(Charsets.UTF_8)
    }
}


