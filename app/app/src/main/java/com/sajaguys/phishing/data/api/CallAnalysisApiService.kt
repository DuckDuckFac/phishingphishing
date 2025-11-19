package com.sajaguys.phishing.data.api

import com.sajaguys.phishing.data.model.CallAnalysisResponse
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

/**
 * 통화 분석 API 서비스
 * 스냅샷 파일을 서버에 업로드하여 STT + 피싱 탐지 수행
 */
interface CallAnalysisApiService {
    
    /**
     * 오디오 파일을 서버에 업로드하여 분석
     * - .wav: 바로 STT 수행
     * - .m4a: untrunc로 복원 시도 후 STT 수행 (실패 시 원본으로 STT)
     * 
     * @param apiKey API 인증 키
     * @param file 오디오 파일 (.m4a 또는 .wav)
     * @return STT 결과 및 피싱 탐지 결과
     */
    @Multipart
    @POST("/ai/stt/repair-transcribe-detect")
    suspend fun analyzeCall(
        @Header("x-api-key") apiKey: String,
        @Part file: MultipartBody.Part
    ): Response<CallAnalysisResponse>
}





