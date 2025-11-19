package com.sajaguys.phishing.core.data.repository

import android.util.Log
import com.sajaguys.phishing.BuildConfig
import com.sajaguys.phishing.core.domain.model.CallAnalysisResult
import com.sajaguys.phishing.core.domain.repository.CallAnalysisRepository
import com.sajaguys.phishing.data.api.CallAnalysisApiService
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.HttpException
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallAnalysisRepositoryImpl @Inject constructor(
    private val apiService: CallAnalysisApiService
) : CallAnalysisRepository {
    
    companion object {
        private const val TAG = "CallAnalysisRepo"
    }
    
    override suspend fun analyzeSnapshot(
        snapshotFile: File,
        callId: String
    ): Result<CallAnalysisResult> {
        return try {
            Log.i(TAG, "")
            Log.i(TAG, "╔══════════════════════════════════════════════════════════════════════")
            Log.i(TAG, "║ 📤 서버 전송 시작")
            Log.i(TAG, "╠══════════════════════════════════════════════════════════════════════")
            Log.i(TAG, "║ 📁 파일명: ${snapshotFile.name}")
            Log.i(TAG, "║ 📊 파일 크기: ${snapshotFile.length()} bytes (${snapshotFile.length() / 1024}KB)")
            Log.i(TAG, "║ 🌐 API 엔드포인트: /stt/repair-transcribe-detect")
            Log.i(TAG, "║ 📞 통화 ID: $callId")
            Log.i(TAG, "╚══════════════════════════════════════════════════════════════════════")
            
            // 파일을 MultipartBody.Part로 변환
            Log.i(TAG, "📦 Multipart 요청 생성 중...")
            val requestFile = snapshotFile.asRequestBody("audio/m4a".toMediaTypeOrNull())
            val filePart = MultipartBody.Part.createFormData("file", snapshotFile.name, requestFile)
            Log.i(TAG, "✅ Multipart 요청 생성 완료")
            
            // API 호출 시작 시간
            val apiStartTime = System.currentTimeMillis()
            Log.i(TAG, "")
            Log.i(TAG, "⏱️  서버 API 호출 시작... (네트워크 전송)")
            Log.i(TAG, "   └─ 엔드포인트: POST /ai/stt/repair-transcribe-detect")
            Log.i(TAG, "   └─ Content-Type: multipart/form-data")
            
            val response = apiService.analyzeCall(
                apiKey = BuildConfig.API_KEY,
                file = filePart
            )
            
            Log.i(TAG, "📡 서버 응답 수신 완료")
            
            val apiElapsedTime = System.currentTimeMillis() - apiStartTime
            
            // HTTP 응답 상태 확인
            Log.i(TAG, "")
            Log.i(TAG, "╔══════════════════════════════════════════════════════════════════════")
            Log.i(TAG, "║ 📡 HTTP 응답 수신")
            Log.i(TAG, "╠══════════════════════════════════════════════════════════════════════")
            Log.i(TAG, "║ 🌐 상태 코드: ${response.code()} ${response.message()}")
            Log.i(TAG, "║ ⏱️  응답 시간: ${apiElapsedTime}ms (${apiElapsedTime / 1000.0}초)")
            
            if (!response.isSuccessful) {
                val errorBody = response.errorBody()?.string()
                Log.e(TAG, "║ ❌ 에러 본문: $errorBody")
                Log.e(TAG, "╚══════════════════════════════════════════════════════════════════════")
                return Result.failure(
                    HttpException(response)
                )
            }
            
            val apiResponse = response.body() 
            if (apiResponse == null) {
                Log.e(TAG, "║ ❌ 응답 본문이 비어있습니다")
                Log.e(TAG, "╚══════════════════════════════════════════════════════════════════════")
                return Result.failure(Exception("응답 본문이 비어있습니다"))
            }
            
            Log.i(TAG, "║ ✅ 응답 본문 파싱 성공")
            Log.i(TAG, "╚══════════════════════════════════════════════════════════════════════")
            
            // 상세 응답 로깅
            Log.i(TAG, "")
            Log.i(TAG, "╔══════════════════════════════════════════════════════════════════════")
            Log.i(TAG, "║ 🎯 서버 분석 결과 상세")
            Log.i(TAG, "╠══════════════════════════════════════════════════════════════════════")
            Log.i(TAG, "║ [STT 결과]")
            val sttText = apiResponse.transcription.text
            if (sttText.length <= 200) {
                Log.i(TAG, "║   💬 전체 텍스트: \"$sttText\"")
            } else {
                Log.i(TAG, "║   💬 텍스트 (처음 200자): \"${sttText.take(200)}...\"")
                Log.i(TAG, "║   💬 텍스트 길이: ${sttText.length}자")
            }
            Log.i(TAG, "║")
            Log.i(TAG, "║ [피싱 탐지 결과]")
            Log.i(TAG, "║   ⚠️  피싱 여부: ${if (apiResponse.phishingDetection.isPhishing) "⛔ 피싱 의심" else "✅ 안전"}")
            Log.i(TAG, "║   📈 신뢰도: ${String.format("%.1f", apiResponse.phishingDetection.confidence * 100)}%")
            Log.i(TAG, "║   🔴 위험 등급: ${apiResponse.phishingDetection.riskLevel}")
            Log.i(TAG, "║   📝 판단 근거: ${apiResponse.phishingDetection.reason}")
            if (apiResponse.phishingDetection.detectedPatterns.isNotEmpty()) {
                Log.i(TAG, "║   🔍 탐지된 패턴:")
                apiResponse.phishingDetection.detectedPatterns.forEach { pattern ->
                    Log.i(TAG, "║      - $pattern")
                }
            } else {
                Log.i(TAG, "║   🔍 탐지된 패턴: 없음")
            }
            Log.i(TAG, "║")
            Log.i(TAG, "║ [파일 복구 정보]")
            Log.i(TAG, "║   🔧 파일 복구: ${if (apiResponse.repaired) "✅ 복구됨" else "❌ 원본 사용"}")
            Log.i(TAG, "╚══════════════════════════════════════════════════════════════════════")
            Log.i(TAG, "")
            
            // 도메인 모델로 변환
            val result = CallAnalysisResult(
                callId = callId,
                timestamp = System.currentTimeMillis(),
                transcriptionText = apiResponse.transcription.text,
                isPhishing = apiResponse.phishingDetection.isPhishing,
                confidence = apiResponse.phishingDetection.confidence,
                riskLevel = apiResponse.phishingDetection.riskLevel,
                reason = apiResponse.phishingDetection.reason,
                detectedPatterns = apiResponse.phishingDetection.detectedPatterns,
                repaired = apiResponse.repaired
            )
            
            Result.success(result)
            
        } catch (e: Exception) {
            Log.e(TAG, "")
            Log.e(TAG, "╔══════════════════════════════════════════════════════════════════════")
            Log.e(TAG, "║ ❌ 서버 전송 중 예외 발생")
            Log.e(TAG, "╠══════════════════════════════════════════════════════════════════════")
            Log.e(TAG, "║ 🔍 예외 타입: ${e.javaClass.simpleName}")
            Log.e(TAG, "║ ⚠️  예외 메시지: ${e.message}")
            Log.e(TAG, "╚══════════════════════════════════════════════════════════════════════")
            e.printStackTrace()
            Result.failure(e)
        }
    }
}

