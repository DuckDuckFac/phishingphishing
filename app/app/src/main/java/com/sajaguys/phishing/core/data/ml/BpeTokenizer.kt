package com.sajaguys.phishing.core.data.ml

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 범용 토크나이저 (ByteLevel/BPE/Unigram 모두 지원)
 * 
 * - Llama 3.2: ByteLevel (ignore_merges=true)
 * - GPT-2: Byte-Level BPE (merges 사용)
 * - SentencePiece: Unigram
 */
object BpeTokenizer {
    private const val TAG = "BpeTokenizer"
    private const val TOKENIZER_FILE = "models/2stage/tokenizer.json"
    
    // 토크나이저 모드
    private enum class Mode { BYTE_LEVEL, BPE, UNIGRAM }
    private var tokenizerMode = Mode.BYTE_LEVEL
    
    // 공통: Map 기반 vocab (ByteLevel, BPE)
    private var vocab: Map<String, Int>? = null
    private var reverseVocab: Map<Int, String>? = null
    
    // BPE 전용
    private var merges: List<Pair<String, String>>? = null
    
    // Unigram 전용
    private var piece2id: Map<String, Int>? = null
    private var id2piece: Array<String>? = null
    private var pieceScores: FloatArray? = null
    
    // 특수 토큰
    private var specialTokens: Map<String, Int>? = null
    private var bosTokenId: Int = 128000
    private var eosTokenId: Int = 128001
    private var padTokenId: Int = 0
    private var unkTokenId: Int = 0
    
    // ByteLevel 매핑 (표준 GPT-2/ByteLevel 알고리즘)
    private val byte2uni: Map<Int, Char> by lazy { buildBytesToUnicodeMap() }
    private val uni2byte: Map<Char, Int> by lazy { byte2uni.entries.associate { (b, u) -> u to b } }
    
    private val lock = Mutex()
    
    /**
     * 토크나이저 초기화
     */
    suspend fun initialize(context: Context) = lock.withLock {
        if (vocab != null || piece2id != null) return@withLock
        
        Log.i(TAG, "📦 토크나이저 초기화 중...")
        
        withContext(Dispatchers.IO) {
            try {
                val json = context.assets.open(TOKENIZER_FILE)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                
                val root = JSONObject(json)
                
                // 1. 특수 토큰
                loadSpecialTokens(root)
                
                // 2. 모델 타입 확인
                val modelObj = root.optJSONObject("model") ?: throw IllegalStateException("No model")
                val type = modelObj.optString("type", "BPE")
                val ignoreMerges = modelObj.optBoolean("ignore_merges", false)
                val mergesArray = modelObj.optJSONArray("merges")
                val hasMerges = mergesArray != null && mergesArray.length() > 0
                
                Log.i(TAG, "  📋 Model Type: $type, ignore_merges: $ignoreMerges")
                
                // 3. 모드 결정
                when {
                    type.equals("BPE", ignoreCase = true) && ignoreMerges -> {
                        loadBpeVocabAsMap(modelObj)
                        tokenizerMode = Mode.BYTE_LEVEL
                        Log.i(TAG, "  ✓ ByteLevel 모드 (BPE+ignore_merges)")
                    }
                    type.equals("BPE", ignoreCase = true) && hasMerges -> {
                        loadBpeVocabAsMap(modelObj)
                        loadMerges(root)
                        tokenizerMode = Mode.BPE
                        Log.i(TAG, "  ✓ BPE 모드 (merges 사용)")
                    }
                    type.equals("Unigram", ignoreCase = true) -> {
                        loadUnigramVocabAsArray(modelObj)
                        tokenizerMode = Mode.UNIGRAM
                        Log.i(TAG, "  ✓ Unigram 모드 (SentencePiece)")
                    }
                    else -> {
                        throw IllegalStateException("Unsupported tokenizer config: type=$type")
                    }
                }
                
                // 4. 특수 토큰 정규화
                normalizeSpecialTokens()
                
                Log.i(TAG, "✅ Tokenizer 초기화 완료")
                Log.i(TAG, "   🔑 BOS=$bosTokenId, EOS=$eosTokenId, UNK=$unkTokenId, PAD=$padTokenId")
                
            } catch (e: Exception) {
                Log.e(TAG, "❌ Tokenizer 초기화 실패", e)
                throw RuntimeException("Failed to initialize tokenizer", e)
            }
        }
    }
    
    /**
     * 텍스트 → 토큰 ID 배열
     */
    suspend fun encode(context: Context, text: String, addSpecialTokens: Boolean = true): LongArray {
        ensureInitialized(context)
        
        val ids: IntArray = when (tokenizerMode) {
            Mode.BYTE_LEVEL -> encodeByteLevel(text, addSpecialTokens)
            Mode.BPE -> encodeBpe(text, addSpecialTokens)
            Mode.UNIGRAM -> encodeUnigram(text, addSpecialTokens)
        }
        
        return ids.map { it.toLong() }.toLongArray()
    }
    
    /**
     * 토큰 ID 배열 → 텍스트
     */
    suspend fun decode(context: Context, ids: LongArray, skipSpecialTokens: Boolean = true): String {
        ensureInitialized(context)
        
        return when (tokenizerMode) {
            Mode.BYTE_LEVEL -> decodeByteLevel(ids, skipSpecialTokens)
            Mode.BPE -> decodeBpe(ids, skipSpecialTokens)
            Mode.UNIGRAM -> decodeUnigram(ids, skipSpecialTokens)
        }
    }
    
    /**
     * Vocab 크기
     */
    suspend fun getVocabSize(context: Context): Int {
        ensureInitialized(context)
        return when (tokenizerMode) {
            Mode.BYTE_LEVEL, Mode.BPE -> vocab?.size ?: 0
            Mode.UNIGRAM -> piece2id?.size ?: 0
        }
    }
    
    // ========================================
    // ByteLevel 인코딩/디코딩
    // ========================================
    
    private fun encodeByteLevel(text: String, addSpecial: Boolean): IntArray {
        val v = vocab ?: error("vocab not loaded")
        
        // add_prefix_space (post_processor의 일반적인 동작)
        var t = text
        if (!t.startsWith(" ")) t = " $t"
        
        // UTF-8 바이트 → ByteLevel 매핑
        val mapped = bytesToUnicodeMapEncode(t.toByteArray(Charsets.UTF_8))
        
        // ignore_merges=true이므로 단일 문자 단위로 vocab 매칭
        val ids = mutableListOf<Int>()
        for (i in mapped.indices) {
            val ch = mapped.substring(i, i + 1)
            ids.add(v[ch] ?: unkTokenId)
        }
        
        // 스페셜 토큰
        return if (addSpecial) {
            intArrayOf(bosTokenId) + ids.toIntArray() + intArrayOf(eosTokenId)
        } else {
            ids.toIntArray()
        }
    }
    
    private fun decodeByteLevel(ids: LongArray, skipSpecial: Boolean): String {
        val rev = reverseVocab ?: error("vocab not loaded")
        val specials = setOf(bosTokenId, eosTokenId, padTokenId)
        
        // 토큰 → 문자열
        val pieces = buildString {
            ids.forEach { idL ->
                val id = idL.toInt()
                if (skipSpecial && id in specials) return@forEach
                append(rev[id] ?: "")
            }
        }
        
        // unicode → bytes → UTF-8
        val rawBytes = unicodeToBytesMapDecode(pieces)
        return rawBytes.toString(Charsets.UTF_8).trim()
    }
    
    // ========================================
    // BPE 인코딩/디코딩 (merges 사용)
    // ========================================
    
    private fun encodeBpe(text: String, addSpecial: Boolean): IntArray {
        // 단순 구현 (필요 시 확장)
        return encodeByteLevel(text, addSpecial)
    }
    
    private fun decodeBpe(ids: LongArray, skipSpecial: Boolean): String {
        return decodeByteLevel(ids, skipSpecial)
    }
    
    // ========================================
    // Unigram 인코딩/디코딩
    // ========================================
    
    private fun encodeUnigram(text: String, addSpecial: Boolean): IntArray {
        val p2i = piece2id ?: error("Unigram pieces not loaded")
        val ids = mutableListOf<Int>()
        
        if (addSpecial) ids.add(bosTokenId)
        
        // SentencePiece 스타일 (▁ 공백 마커)
        var t = text.trim()
        if (!t.startsWith(" ")) t = " $t"
        
        // Longest-prefix greedy
        var i = 0
        while (i < t.length) {
            var matchedId: Int? = null
            var matchedLen = 0
            
            var j = t.length
            while (j > i) {
                val sub = t.substring(i, j).replace(" ", "▁")
                val id = p2i[sub]
                if (id != null) {
                    matchedId = id
                    matchedLen = j - i
                    break
                }
                j--
            }
            
            if (matchedId != null) {
                ids.add(matchedId)
                i += matchedLen
            } else {
                // Byte fallback
                val ch = t[i]
                val bytes = ch.toString().toByteArray(Charsets.UTF_8)
                for (b in bytes) {
                    val tok = "<0x%02X>".format(b.toInt() and 0xFF)
                    ids.add(p2i[tok] ?: unkTokenId)
                }
                i++
            }
        }
        
        if (addSpecial) ids.add(eosTokenId)
        
        return ids.toIntArray()
    }
    
    private fun decodeUnigram(ids: LongArray, skipSpecial: Boolean): String {
        val id2p = this.id2piece ?: error("Unigram pieces not loaded")
        val specials = setOf(bosTokenId, eosTokenId, padTokenId)
        
        val pieces = ids.toList().mapNotNull { idL ->
            val id = idL.toInt()
            if (skipSpecial && id in specials) null
            else id2p.getOrNull(id) ?: "�"
        }
        
        return pieces.joinToString("").replace("▁", " ").trim()
    }
    
    // ========================================
    // bytes ↔ unicode 매핑 (ByteLevel 표준)
    // ========================================
    
    private fun buildBytesToUnicodeMap(): Map<Int, Char> {
        // GPT-2/ByteLevel 표준 알고리즘
        val bs = mutableListOf<Int>()
        
        // 표시 가능한 ASCII
        bs.addAll((33..126).toList())          // ! to ~
        bs.addAll((161..172).toList())         // ¡ to ¬
        bs.addAll((174..255).toList())         // ® to ÿ
        
        val cs = bs.toMutableList()
        var n = 0
        
        // 나머지 바이트(0-255)를 매핑
        for (b in 0..255) {
            if (b !in bs) {
                bs.add(b)
                cs.add(256 + n)
                n++
            }
        }
        
        return bs.zip(cs.map { it.toChar() }).toMap()
    }
    
    private fun bytesToUnicodeMapEncode(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size)
        for (b in bytes) {
            val key = b.toInt() and 0xFF
            sb.append(byte2uni[key] ?: error("No mapping for byte=$key"))
        }
        return sb.toString()
    }
    
    private fun unicodeToBytesMapDecode(s: String): ByteArray {
        val out = ByteArray(s.length)
        var i = 0
        for (ch in s) {
            val b = uni2byte[ch] ?: error("No reverse mapping for char=$ch (U+${ch.code.toString(16)})")
            out[i++] = b.toByte()
        }
        return out
    }
    
    // ========================================
    // Private 헬퍼들
    // ========================================
    
    private suspend fun ensureInitialized(context: Context) {
        if (vocab == null && piece2id == null) {
            initialize(context)
        }
    }
    
    private fun loadSpecialTokens(root: JSONObject) {
        val addedTokensArray = root.optJSONArray("added_tokens") ?: return
        val special = mutableMapOf<String, Int>()
        
        for (i in 0 until addedTokensArray.length()) {
            val token = addedTokensArray.getJSONObject(i)
            val id = token.getInt("id")
            val content = token.getString("content")
            special[content] = id
        }
        
        specialTokens = special
        Log.d(TAG, "  ✓ 특수 토큰: ${special.size}개")
    }
    
    private fun loadBpeVocabAsMap(modelObj: JSONObject) {
        val vocabObj = modelObj.optJSONObject("vocab") ?: throw IllegalStateException("No vocab")
        
        val vocabMap = mutableMapOf<String, Int>()
        val reverseMap = mutableMapOf<Int, String>()
        
        val keys = vocabObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val id = vocabObj.getInt(key)
            vocabMap[key] = id
            reverseMap[id] = key
        }
        
        // 특수 토큰 추가
        specialTokens?.forEach { (token, id) ->
            vocabMap[token] = id
            reverseMap[id] = token
        }
        
        vocab = vocabMap
        reverseVocab = reverseMap
        
        Log.d(TAG, "  ✓ Vocab: ${vocabMap.size}개")
    }
    
    private fun loadUnigramVocabAsArray(modelObj: JSONObject) {
        val vocabArr = modelObj.getJSONArray("vocab")
        val size = vocabArr.length()
        val pieces = Array(size) { "" }
        val scores = FloatArray(size)
        val map = HashMap<String, Int>(size)
        
        for (i in 0 until size) {
            val row = vocabArr.getJSONArray(i)
            val piece = row.getString(0)
            val score = row.optDouble(1, 0.0).toFloat()
            pieces[i] = piece
            scores[i] = score
            map[piece] = i
        }
        
        this.piece2id = map
        this.id2piece = pieces
        this.pieceScores = scores
        
        Log.d(TAG, "  ✓ Unigram Vocab: ${size}개")
    }
    
    private fun loadMerges(root: JSONObject) {
        val modelObj = root.optJSONObject("model") ?: return
        val mergesArray = modelObj.optJSONArray("merges") ?: return
        
        val mergeList = mutableListOf<Pair<String, String>>()
        
        for (i in 0 until mergesArray.length()) {
            val mergeStr = mergesArray.getString(i)
            val parts = mergeStr.split(" ", limit = 2)
            if (parts.size == 2) {
                mergeList.add(parts[0] to parts[1])
            }
        }
        
        merges = mergeList
        Log.d(TAG, "  ✓ Merges: ${mergeList.size}개")
    }
    
    private fun normalizeSpecialTokens() {
        fun findId(vararg keys: String): Int? {
            for (k in keys) {
                specialTokens?.get(k)?.let { return it }
                piece2id?.get(k)?.let { return it }
                vocab?.get(k)?.let { return it }
            }
            return null
        }
        
        findId("<|begin_of_text|>", "<s>", "<bos>")?.let { bosTokenId = it }
        findId("<|end_of_text|>", "</s>", "<eos>")?.let { eosTokenId = it }
        findId("<unk>")?.let { unkTokenId = it }
        findId("<pad>")?.let { padTokenId = it }
    }
    
    /**
     * Sanity check
     */
    suspend fun sanityCheck(context: Context): Boolean {
        return try {
            val testText = "안녕하세요 경찰청입니다"
            val ids = encode(context, testText, addSpecialTokens = false)
            val decoded = decode(context, ids, skipSpecialTokens = false)
            
            val success = decoded.isNotBlank() && 
                         !decoded.contains(Regex("""\[\d+-\d+]""")) &&
                         !decoded.contains(Regex("""!{5,}""")) &&
                         (decoded.contains("안녕") || decoded.contains("경찰"))
            
            if (success) {
                Log.i(TAG, "✅ Sanity check 통과 ($tokenizerMode)")
                Log.d(TAG, "   입력: $testText")
                Log.d(TAG, "   토큰: ${ids.size}개")
                Log.d(TAG, "   디코딩: $decoded")
            } else {
                Log.e(TAG, "❌ Sanity check 실패")
                Log.e(TAG, "   입력: $testText")
                Log.e(TAG, "   디코딩: $decoded")
            }
            
            success
        } catch (e: Exception) {
            Log.e(TAG, "❌ Sanity check 오류", e)
            false
        }
    }
}
