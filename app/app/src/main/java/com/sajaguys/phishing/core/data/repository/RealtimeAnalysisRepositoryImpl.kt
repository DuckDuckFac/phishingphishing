package com.sajaguys.phishing.core.data.repository

import android.content.Context
import android.util.Log
import com.sajaguys.phishing.core.domain.model.RealtimeAnalysisResult
import com.sajaguys.phishing.core.domain.repository.PhishingDetectionRepository
import com.sajaguys.phishing.core.domain.repository.RealtimeAnalysisRepository
import com.sajaguys.phishing.core.domain.repository.SttRepository
import com.sajaguys.phishing.platform.audio.AudioSegmentProcessor
import com.sajaguys.phishing.platform.call.RecordingFileMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 실시간 분석 Repository 구현체
 * 녹음 파일을 모니터링하며 실시간 STT + 피싱 감지 수행
 */
@Singleton
class RealtimeAnalysisRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sttRepository: SttRepository,
    private val phishingDetectionRepository: PhishingDetectionRepository,
    private val transcriptionRepository: com.sajaguys.phishing.core.domain.repository.TranscriptionRepository
) : RealtimeAnalysisRepository {
    
    private var analysisJob: Job? = null
    private var analysisScope: CoroutineScope? = null
    private var fileMonitor: RecordingFileMonitor? = null
    private val audioProcessor = AudioSegmentProcessor(context)
    
    // 누적 데이터
    private var accumulatedText = StringBuilder()
    private var segmentCount = 0
    private var currentCallId = ""
    
    // 설정값
    private val minSegmentSizeBytes = 32000 // 최소 세그먼트 크기 (약 1초 분량, 16kHz 모노)
    private val analysisIntervalMs = 2000L // 분석 간격 (2초)
    
    override fun startRealtimeAnalysis(
        recordingFile: File,
        callId: String
    ): Flow<Result<RealtimeAnalysisResult>> = flow {
        Log.d(TAG, "실시간 분석 시작: callId=$callId, file=${recordingFile.absolutePath}")
        
        // 초기화
        currentCallId = callId
        accumulatedText.clear()
        segmentCount = 0
        
        // STT 모델이 로드되지 않았으면 초기화
        if (!sttRepository.isModelLoaded()) {
            Log.d(TAG, "STT 모델 초기화 중...")
            // 초기화는 SttRepository에서 자동으로 처리됨
        }
        
        // 분석 스코프 생성
        analysisScope = CoroutineScope(Dispatchers.IO)
        
        // 파일 모니터 생성
        fileMonitor = RecordingFileMonitor(recordingFile)
        
        // 버퍼에 데이터 누적
        val audioBuffer = mutableListOf<Byte>()
        
        // 파일 변경 감지 및 처리
        fileMonitor?.observeFileChanges()
            ?.collect { newData ->
                // 새 데이터를 버퍼에 추가
                audioBuffer.addAll(newData.toList())
                
                // 버퍼가 최소 세그먼트 크기를 넘으면 분석
                if (audioBuffer.size >= minSegmentSizeBytes) {
                    val segmentData = audioBuffer.toByteArray()
                    audioBuffer.clear()
                    
                    Log.d(TAG, "세그먼트 분석 시작: ${segmentData.size} bytes")
                    
                    // 세그먼트 분석 및 결과 방출
                    val result = analyzeSegment(segmentData)
                    emit(result)
                    
                    // 분석 간격 대기
                    delay(analysisIntervalMs)
                }
            }
    }.catch { e ->
        Log.e(TAG, "실시간 분석 중 오류 발생", e)
        emit(Result.failure(e))
    }.flowOn(Dispatchers.IO)
    
    /**
     * 오디오 세그먼트 분석
     */
    private suspend fun analyzeSegment(audioData: ByteArray): Result<RealtimeAnalysisResult> {
        return try {
            // 1. WAV 파일 생성
            val wavFile = audioProcessor.createWavFile(audioData)
                ?: return Result.failure(Exception("WAV 파일 생성 실패"))
            
            Log.d(TAG, "WAV 파일 생성됨: ${wavFile.absolutePath}")
            
            // 2. STT 처리
            val sttResult = sttRepository.transcribeAudio(wavFile)
            
            // WAV 파일 삭제
            wavFile.delete()
            
            if (sttResult.isFailure) {
                Log.e(TAG, "STT 처리 실패: ${sttResult.exceptionOrNull()?.message}")
                return Result.failure(sttResult.exceptionOrNull() ?: Exception("STT 처리 실패"))
            }
            
            val transcribedText = sttResult.getOrNull()?.text ?: ""
            Log.d(TAG, "STT 결과: $transcribedText")
            
            // 빈 텍스트는 무시
            if (transcribedText.isBlank()) {
                Log.d(TAG, "빈 텍스트, 분석 스킵")
                return Result.success(
                    RealtimeAnalysisResult.initial(currentCallId).copy(
                        accumulatedText = accumulatedText.toString(),
                        segmentCount = segmentCount
                    )
                )
            }
            
            // 3. 텍스트 누적
            if (accumulatedText.isNotEmpty()) {
                accumulatedText.append(" ")
            }
            accumulatedText.append(transcribedText)
            segmentCount++
            
            Log.d(TAG, "누적 텍스트 길이: ${accumulatedText.length}, 세그먼트 수: $segmentCount")
            
            // 4. 피싱 감지 (빠른 탐지 사용 - 실시간 분석에 적합)
            val accumulatedTextStr = accumulatedText.toString()
            val riskScore = if (accumulatedTextStr.length >= MIN_TEXT_LENGTH_FOR_ANALYSIS) {
                phishingDetectionRepository.detectQuick(accumulatedTextStr)
            } else {
                0f
            }
            
            Log.d(TAG, "위험도: $riskScore")
            
            // 5. 결과 생성
            val analysisResult = RealtimeAnalysisResult(
                callId = currentCallId,
                accumulatedText = accumulatedTextStr,
                latestSegmentText = transcribedText,
                currentRiskScore = riskScore,
                isPhishingSuspected = riskScore >= RealtimeAnalysisResult.RISK_THRESHOLD,
                analysisTimestamp = System.currentTimeMillis(),
                segmentCount = segmentCount
            )
            
            Result.success(analysisResult)
            
        } catch (e: Exception) {
            Log.e(TAG, "세그먼트 분석 실패", e)
            Result.failure(e)
        }
    }
    
    override suspend fun stopRealtimeAnalysis() {
        Log.d(TAG, "실시간 분석 종료")
        
        // 통화 종료 시 최종 결과 저장
        val finalText = accumulatedText.toString()
        if (finalText.isNotEmpty() && currentCallId.isNotEmpty()) {
            try {
                // 최종 위험도 계산
                val finalRiskScore = if (finalText.length >= MIN_TEXT_LENGTH_FOR_ANALYSIS) {
                    phishingDetectionRepository.detectQuick(finalText)
                } else {
                    0f
                }
                
                // DB에 저장
                transcriptionRepository.save(currentCallId, finalText, finalRiskScore)
                Log.d(TAG, "통화 결과 저장 완료: callId=$currentCallId, 위험도=$finalRiskScore, 텍스트 길이=${finalText.length}")
            } catch (e: Exception) {
                Log.e(TAG, "통화 결과 저장 실패", e)
            }
        } else {
            Log.d(TAG, "저장할 데이터가 없음: 텍스트 길이=${finalText.length}, callId=$currentCallId")
        }
        
        fileMonitor = null
        analysisScope?.cancel()
        analysisScope = null
        analysisJob?.cancel()
        analysisJob = null
        
        // 임시 파일 정리
        audioProcessor.cleanupTempFiles()
        
        // 상태 초기화
        accumulatedText.clear()
        segmentCount = 0
        currentCallId = ""
    }
    
    override fun isAnalyzing(): Boolean {
        return analysisScope?.isActive == true
    }
    
    companion object {
        private const val TAG = "RealtimeAnalysisRepo"
        private const val MIN_TEXT_LENGTH_FOR_ANALYSIS = 10 // 최소 분석 텍스트 길이
    }
}

