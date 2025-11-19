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
            Log.i(TAG, "========== API-1: 서버 전송 시작 ==========")
            Log.i(TAG, "API-1: 파일명: ${snapshotFile.name}")
            Log.i(TAG, "API-1: 파일 크기: ${snapshotFile.length()} bytes")
            Log.i(TAG, "API-1: 파일 경로: ${snapshotFile.absolutePath}")
            Log.i(TAG, "API-1: 파일 존재: ${snapshotFile.exists()}")
            Log.i(TAG, "API-1: callId: $callId")
            
            if (!snapshotFile.exists()) {
                Log.e(TAG, "API-1: ❌ 스냅샷 파일이 존재하지 않습니다!")
                return Result.failure(Exception("스냅샷 파일이 존재하지 않습니다: ${snapshotFile.absolutePath}"))
            }
            
            if (snapshotFile.length() == 0L) {
                Log.e(TAG, "API-1: ❌ 스냅샷 파일이 비어있습니다!")
                return Result.failure(Exception("스냅샷 파일이 비어있습니다: ${snapshotFile.absolutePath}"))
            }
            
            // 파일을 MultipartBody.Part로 변환
            Log.i(TAG, "API-2: MultipartBody 생성 중...")
            val requestFile = snapshotFile.asRequestBody("audio/m4a".toMediaTypeOrNull())
            val filePart = MultipartBody.Part.createFormData("file", snapshotFile.name, requestFile)
            Log.i(TAG, "API-2: MultipartBody 생성 완료")
            
            // API 호출
            Log.i(TAG, "API-3: 서버 API 호출 중... (apiKey 길이: ${BuildConfig.API_KEY.length})")
            val response = apiService.analyzeCall(
                apiKey = BuildConfig.API_KEY,
                file = filePart
            )
            Log.i(TAG, "API-3: 서버 응답 수신 - 상태 코드: ${response.code()}, 성공: ${response.isSuccessful}")
            
            if (!response.isSuccessful) {
                val errorBody = response.errorBody()?.string()
                Log.e(TAG, "API-4: ❌ API 호출 실패")
                Log.e(TAG, "API-4: 상태 코드: ${response.code()}")
                Log.e(TAG, "API-4: 에러 본문: $errorBody")
                return Result.failure(
                    HttpException(response)
                )
            }
            
            val apiResponse = response.body()
            if (apiResponse == null) {
                Log.e(TAG, "API-4: ❌ 응답 본문이 비어있습니다")
                return Result.failure(Exception("응답 본문이 비어있습니다"))
            }
            
            Log.i(TAG, "API-4: ✅ 서버 응답 수신 완료")
            Log.i(TAG, "API-4: 피싱 여부: ${apiResponse.phishingDetection.isPhishing}")
            Log.i(TAG, "API-4: 신뢰도: ${(apiResponse.phishingDetection.confidence * 100).toInt()}%")
            Log.i(TAG, "API-4: 위험도: ${apiResponse.phishingDetection.riskLevel}")
            Log.i(TAG, "API-4: 이유: ${apiResponse.phishingDetection.reason}")
            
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
            Log.e(TAG, "========== API-ERROR: 분석 실패 ==========")
            Log.e(TAG, "API-ERROR: 예외 타입: ${e.javaClass.simpleName}")
            Log.e(TAG, "API-ERROR: 예외 메시지: ${e.message}")
            Log.e(TAG, "API-ERROR: 스택 트레이스:")
            e.printStackTrace()
            Result.failure(e)
        }
    }
}

