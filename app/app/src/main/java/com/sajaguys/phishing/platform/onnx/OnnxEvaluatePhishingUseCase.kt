package com.sajaguys.phishing.platform.onnx

import android.content.Context
import android.util.Log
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
    private val llmRunner by lazy { 
        Log.d("OnnxEvaluatePhishingUseCase", "Float32LlmRunner lazy 초기화")
        Float32LlmRunner(appContext) 
    }

    override suspend fun invoke(transcript: String): PhishingResult = withContext(Dispatchers.IO) {
        Log.d("OnnxEvaluatePhishingUseCase", "=== 피싱 평가 시작 ===")
        Log.d("OnnxEvaluatePhishingUseCase", "입력 텍스트: '$transcript'")
        Log.d("OnnxEvaluatePhishingUseCase", "입력 텍스트 길이: ${transcript.length}")
        
        require(transcript.isNotBlank()) { "분석할 텍스트가 필요합니다." }
        
        runCatching {
            Log.d("OnnxEvaluatePhishingUseCase", "LLM Runner 준비 상태 확인...")
            if (!llmRunner.isReady()) {
                Log.d("OnnxEvaluatePhishingUseCase", "LLM Runner 초기화 필요, 초기화 시작...")
                llmRunner.init()
                Log.d("OnnxEvaluatePhishingUseCase", "LLM Runner 초기화 완료")
            } else {
                Log.d("OnnxEvaluatePhishingUseCase", "LLM Runner 이미 준비됨")
            }
            
            // 실제 생성 루프 기반 판정
            // 역할 토큰(<|user|>, <|assistant|>, <|endofturn|>) 제거하고 자연어 프롬프트만 사용
            val prompt = """
다음 통화 내용을 분석하고 피싱 여부를 판정하세요.

$transcript

판정:
""".trimIndent()
            Log.d("OnnxEvaluatePhishingUseCase", "프롬프트 생성 완료, 길이: ${prompt.length}")
            Log.d("OnnxEvaluatePhishingUseCase", "프롬프트 (처음 200자): ${prompt.take(200)}...")
            
            Log.d("OnnxEvaluatePhishingUseCase", "LLM 생성 시작...")
            val generated = try {
                llmRunner.generate(prompt, maxTokens = 48)
            } catch (e: Exception) {
                Log.e("OnnxEvaluatePhishingUseCase", "LLM 생성 실패", e)
                throw e
            }
            
            Log.d("OnnxEvaluatePhishingUseCase", "LLM 생성 완료: '$generated'")
            
            // 간단 파서: "피싱" 또는 "정상" 키워드 탐지
            val label = when {
                "피싱" in generated -> {
                    Log.d("OnnxEvaluatePhishingUseCase", "피싱 키워드 탐지")
                    PhishingResult.Label.PHISHING
                }
                "정상" in generated -> {
                    Log.d("OnnxEvaluatePhishingUseCase", "정상 키워드 탐지")
                    PhishingResult.Label.NORMAL
                }
                else -> {
                    Log.w("OnnxEvaluatePhishingUseCase", "키워드 미탐지, 기본값(피싱) 사용")
                    PhishingResult.Label.PHISHING // 보수적 기본값
                }
            }

            // LLM 출력이 의미 없는 토큰(예: '}{')이면 사람이 읽을 수 있는 기본 reason 으로 대체
            val hasKeyword = generated.contains("피싱") || generated.contains("정상")
            val isMeaningful = hasKeyword || generated.length >= 5
            val defaultReason = if (label == PhishingResult.Label.PHISHING) {
                "통화 내용에서 피싱 가능성이 높다고 판단했습니다."
            } else {
                "통화 내용에서 피싱 정황이 보이지 않습니다."
            }
            val finalReason = if (generated.isBlank() || !isMeaningful) defaultReason else generated

            val confidence: Float? = null
            val result = PhishingResult(
                label = label,
                reason = finalReason,
                confidence = confidence
            )
            
            Log.d("OnnxEvaluatePhishingUseCase", "=== 피싱 평가 완료 ===")
            Log.d("OnnxEvaluatePhishingUseCase", "결과: label=${result.label}, reason='${result.reason}'")
            result
            
        }.getOrElse { e ->
            Log.e("OnnxEvaluatePhishingUseCase", "=== 피싱 평가 실패 ===", e)
            Log.e("OnnxEvaluatePhishingUseCase", "오류 타입: ${e.javaClass.simpleName}")
            Log.e("OnnxEvaluatePhishingUseCase", "오류 메시지: ${e.message}")
            e.cause?.let { cause ->
                Log.e("OnnxEvaluatePhishingUseCase", "원인: ${cause.javaClass.simpleName} - ${cause.message}")
            }
            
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


