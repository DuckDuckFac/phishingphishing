package com.sajaguys.phishing.platform.onnx

import android.content.Context
import com.sajaguys.phishing.core.domain.phishing.EvaluatePhishingUseCase
import com.sajaguys.phishing.core.domain.phishing.PhishingResult
import com.sajaguys.phishing.platform.onnx.llm.Float32LlmRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 텍스트 기반 피싱 분류 ONNX 모델 호출 구현.
 * 현재 코드베이스의 문자열 입력 분류 모델(voice_phishing_model.onnx)을 사용합니다.
 * float32 LLM 연동은 후속 확장 포인트로 분리합니다.
 */
class OnnxEvaluatePhishingUseCase(
    private val appContext: Context
) : EvaluatePhishingUseCase {
    // LLM 우선, 실패 시 기존 분류기 fallback
    private val llmRunner by lazy { Float32LlmRunner(appContext) }

    override suspend fun invoke(transcript: String): PhishingResult = withContext(Dispatchers.IO) {
        require(transcript.isNotBlank()) { "분석할 텍스트가 필요합니다." }
        runCatching {
            if (!llmRunner.isReady()) llmRunner.init()
            // 실제 생성 루프 기반 판정
            val prompt = buildString {
                append("<|user|>\n")
                append("다음 통화 내용을 분석하고 피싱 여부를 판정하세요.\n")
                append(transcript)
                append("<|endofturn|>\n<|assistant|>\n판정: ")
            }
            val generated = llmRunner.generate(prompt, maxTokens = 48)
            // 간단 파서: "피싱" 또는 "정상" 키워드 탐지
            val lower = generated.lowercase()
            val label = when {
                "피싱" in generated -> PhishingResult.Label.PHISHING
                "정상" in generated -> PhishingResult.Label.NORMAL
                else -> PhishingResult.Label.PHISHING // 보수적 기본값
            }
            val confidence: Float? = null
            PhishingResult(
                label = label,
                reason = generated.ifBlank { if (label == PhishingResult.Label.PHISHING) "피싱 관련 키워드 탐지" else "정상 관련 키워드 탐지" },
                confidence = confidence
            )
        }.getOrElse { e ->
            // 현재는 float32 LLM만 사용하고, 다른 ONNX 분류기(voice_phishing_model.onnx)는 자산에 없으므로 폴백을 제거한다.
            // 대신 오류를 감싸서 UI에 전달.
            PhishingResult(
                label = PhishingResult.Label.PHISHING,
                reason = "LLM 초기화/추론 실패: ${e.message ?: "알 수 없는 오류"}. " +
                    "모델 파일 세트(model.onnx 및 model.onnx_data)가 완전한지 확인이 필요합니다.",
                confidence = null
            )
        }
    }
}


