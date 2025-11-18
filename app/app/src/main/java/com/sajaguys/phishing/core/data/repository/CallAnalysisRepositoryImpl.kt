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
            Log.i(TAG, "API-1: 서버 전송 시작: ${snapshotFile.name} (${snapshotFile.length()} bytes)")
            
            // 파일을 MultipartBody.Part로 변환
            val requestFile = snapshotFile.asRequestBody("audio/m4a".toMediaTypeOrNull())
            val filePart = MultipartBody.Part.createFormData("file", snapshotFile.name, requestFile)
            
            // API 호출
            Log.i(TAG, "API-2: 서버 API 호출 중...")
            val response = apiService.analyzeCall(
                apiKey = BuildConfig.API_KEY,
                file = filePart
            )
            
            if (!response.isSuccessful) {
                val errorBody = response.errorBody()?.string()
                Log.e(TAG, "API-3: ❌ API 호출 실패: ${response.code()} - $errorBody")
                return Result.failure(
                    HttpException(response)
                )
            }
            
            val apiResponse = response.body() 
                ?: return Result.failure(Exception("응답 본문이 비어있습니다"))
            
            Log.i(TAG, "API-3: ✅ 서버 응답: 피싱=${apiResponse.phishingDetection.isPhishing}, 신뢰도=${(apiResponse.phishingDetection.confidence * 100).toInt()}%")
            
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
            Log.e(TAG, "분석 실패", e)
            Result.failure(e)
        }
    }
}

