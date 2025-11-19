package com.sajaguys.phishing.platform.call

import android.content.Context
import android.util.Log
import com.sajaguys.phishing.core.data.mapper.toEntity
import com.sajaguys.phishing.core.domain.model.CallAnalysisResult
import com.sajaguys.phishing.core.domain.repository.CallAnalysisRepository
import com.sajaguys.phishing.core.domain.repository.CallRecordRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.isActive
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 통화 분석기
 * 실시간으로 스냅샷을 생성하여 서버에 보내고 분석 결과를 받아옴
 * 
 * 동작 방식:
 * 1. 전화 시작 후 초기 15초 대기 후 첫 번째 스냅샷 전송
 * 2. 서버 응답이 오면 바로 다음 스냅샷 전송 (응답 기반)
 * 3. 서버로부터 분석 결과(STT + 피싱 탐지) 수신
 * 4. 통화가 끝날 때까지 계속 전송 (위험도와 무관)
 * 5. 전화 종료 시 스냅샷 파일 삭제
 * 6. 통화 종료 시 최종 분석 결과를 데이터베이스에 저장
 */
@Singleton
class CallAnalyzer @Inject constructor(
    private val callAnalysisRepository: CallAnalysisRepository,
    private val callRecordRepository: CallRecordRepository,
    @ApplicationContext private val context: Context
) {
    // 코루틴 예외 핸들러 추가
    private val exceptionHandler = CoroutineExceptionHandler { context, exception ->
        Log.e(TAG, "========== 코루틴 예외 발생 ==========")
        Log.e(TAG, "예외 타입: ${exception.javaClass.simpleName}")
        Log.e(TAG, "예외 메시지: ${exception.message}")
        Log.e(TAG, "예외 컨텍스트: $context")
        exception.printStackTrace()
        
        // StateFlow 업데이트
        _analysisResult.value = Result.failure(exception)
        
        // 콜백 호출
        onResultCallback?.invoke(Result.failure(exception))
    }
    
    private val analyzerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private var analysisJob: Job? = null
    
    private var currentCallId: String? = null
    private var sourceFile: File? = null
    private var snapshotCount = 0
    private var shouldStop = false
    private var onResultCallback: ((Result<CallAnalysisResult>) -> Unit)? = null
    private var currentCallMetadata: CallMetadata? = null
    
    // 스냅샷 파일 경로
    private var snapshotFile: File? = null
    private val workDir = File(context.cacheDir, "snapshot_work")
    private val outDir = File(context.cacheDir, "snapshot_out")
    
    // ViewModel과 공유할 결과 StateFlow
    private val _analysisResult = MutableStateFlow<Result<CallAnalysisResult>?>(null)
    val analysisResult: StateFlow<Result<CallAnalysisResult>?> = _analysisResult.asStateFlow()
    
    // 마지막 분석 결과 저장 (통화 종료 시 DB에 저장)
    private var lastAnalysisResult: CallAnalysisResult? = null
    
    companion object {
        private const val TAG = "CallAnalyzer"
        private const val SNAPSHOT_INTERVAL_MS = 15_000L // 스냅샷 전송 주기: 15초
    }
    
    /**
     * 통화 분석 시작
     * @param sourceFile 원본 녹음 파일
     * @param callId 통화 ID
     * @param onResult 서버 응답 결과를 받을 콜백
     */
    fun startAnalysis(
        sourceFile: File,
        callId: String,
        onResult: (Result<CallAnalysisResult>) -> Unit
    ) {
        if (currentCallId != null) {
            Log.w(TAG, "⚠️ 이미 분석 중인 통화가 있습니다: $currentCallId")
            return
        }
        
        Log.i(TAG, "")
        Log.i(TAG, "╔═══════════════════════════════════════════════════════════════════")
        Log.i(TAG, "║ 🎬 통화 분석 시작")
        Log.i(TAG, "╠═══════════════════════════════════════════════════════════════════")
        Log.i(TAG, "║ 📞 통화 ID: $callId")
        Log.i(TAG, "║ 📂 녹음 파일: ${sourceFile.name}")
        Log.i(TAG, "║ 📊 파일 크기: ${sourceFile.length()} bytes")
        Log.i(TAG, "║ 📁 파일 경로: ${sourceFile.absolutePath}")
        Log.i(TAG, "║ ⏰ 전송 방식: 초기 15초 대기 후 응답 기반 전송")
        Log.i(TAG, "║ 🔄 중단 조건: 통화 종료 시까지 계속")
        Log.i(TAG, "╚═══════════════════════════════════════════════════════════════════")
        Log.i(TAG, "")
        
        this.currentCallId = callId
        this.sourceFile = sourceFile
        this.snapshotCount = 0
        this.shouldStop = false
        this.onResultCallback = onResult
        this.currentCallMetadata = extractCallMetadata(sourceFile)
        
        // 스냅샷 디렉토리 초기화
        if (workDir.exists()) {
            workDir.deleteRecursively()
        }
        if (outDir.exists()) {
            outDir.deleteRecursively()
        }
        workDir.mkdirs()
        outDir.mkdirs()
        
        Log.i(TAG, "📁 작업 디렉토리 초기화 완료")
        Log.i(TAG, "   └─ workDir: ${workDir.absolutePath}")
        Log.i(TAG, "   └─ outDir: ${outDir.absolutePath}")
        
        analysisJob = analyzerScope.launch {
            try {
                Log.i(TAG, "")
                Log.i(TAG, "🔄 스냅샷 전송 시작 (초기 15초 대기 후 응답 기반 전송)")
                Log.i(TAG, "")
                
                // 초기 15초 대기
                Log.i(TAG, "⏰ 첫 번째 스냅샷 전송까지 대기 중... (15초)")
                val startTime = System.currentTimeMillis()
                try {
                    delay(SNAPSHOT_INTERVAL_MS)
                    val elapsed = System.currentTimeMillis() - startTime
                    Log.i(TAG, "✅ 대기 완료 (경과 시간: ${elapsed}ms)")
                } catch (e: CancellationException) {
                    val elapsed = System.currentTimeMillis() - startTime
                    Log.w(TAG, "⚠️ 대기 중 취소됨 (경과 시간: ${elapsed}ms)")
                    return@launch
                }
                
                if (shouldStop || currentCallId != callId) {
                    Log.w(TAG, "⚠️ 분석 중단됨 - shouldStop=$shouldStop, currentCallId=${currentCallId}")
                    return@launch
                }
                
                // 첫 번째 스냅샷 전송 시작
                try {
                    sendSnapshot(callId)
                } catch (e: Exception) {
                    Log.e(TAG, "❌ sendSnapshot 호출 중 예외 발생", e)
                    e.printStackTrace()
                    onResultCallback?.invoke(Result.failure(e))
                }
                
                Log.i(TAG, "")
                Log.i(TAG, "🏁 스냅샷 전송 종료")
                Log.i(TAG, "")
                
            } catch (e: CancellationException) {
                Log.w(TAG, "⚠️ 분석 작업 취소됨 (정상 종료일 수 있음)")
                return@launch
            } catch (e: Exception) {
                Log.e(TAG, "❌ 분석 작업 실패", e)
                e.printStackTrace()
                onResultCallback?.invoke(Result.failure(e))
            }
        }
    }
    
    /**
     * 스냅샷 생성 및 서버 전송
     */
    private suspend fun sendSnapshot(callId: String) {
        Log.d(TAG, "sendSnapshot 호출됨 - callId=$callId, currentCallId=$currentCallId, shouldStop=$shouldStop")
        if (shouldStop) {
            Log.w(TAG, "sendSnapshot: 중단됨 - shouldStop=true")
            return
        }
        if (currentCallId != callId) {
            Log.w(TAG, "sendSnapshot: 중단됨 - currentCallId 불일치 (기대: $callId, 실제: $currentCallId)")
            return
        }
        
        val source = sourceFile ?: run {
            Log.e(TAG, "원본 파일이 없습니다")
            return
        }
        
        snapshotCount++
        
        Log.i(TAG, "")
        Log.i(TAG, "┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.i(TAG, "┃ 📸 스냅샷 #$snapshotCount 생성 시작")
        Log.i(TAG, "┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.i(TAG, "┃ 📞 통화 ID: $callId")
        Log.i(TAG, "┃ 📂 원본 파일: ${source.name}")
        Log.i(TAG, "┃ 📊 원본 크기: ${source.length()} bytes")
        Log.i(TAG, "┃ 📁 파일 경로: ${source.absolutePath}")
        Log.i(TAG, "┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        
        try {
            // 1. 스냅샷 생성 (M4A 형식)
            Log.i(TAG, "🔨 스냅샷 파일 생성 중...")
            val startTime = System.currentTimeMillis()
            
            val m4aSnapshot = RecordingSnapshotter.snapshotAndFinalize(
                source = source,
                workDir = workDir,
                outDir = outDir,
                context = this@CallAnalyzer.context
            )
            
            val elapsedTime = System.currentTimeMillis() - startTime
            snapshotFile = m4aSnapshot
            
            Log.i(TAG, "✅ 스냅샷 생성 완료!")
            Log.i(TAG, "   └─ 파일명: ${m4aSnapshot.name}")
            Log.i(TAG, "   └─ 크기: ${m4aSnapshot.length()} bytes")
            Log.i(TAG, "   └─ 소요 시간: ${elapsedTime}ms")
            
            // 2. 서버에 전송
            Log.i(TAG, "")
            Log.i(TAG, "┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            Log.i(TAG, "┃ 🚀 서버로 전송 시작 (스냅샷 #$snapshotCount)")
            Log.i(TAG, "┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            Log.i(TAG, "┃ 📞 통화 ID: $callId")
            Log.i(TAG, "┃ 🌐 API: /ai/stt/repair-transcribe-detect")
            Log.i(TAG, "┃ 📁 파일명: ${m4aSnapshot.name}")
            Log.i(TAG, "┃ 📊 파일 크기: ${m4aSnapshot.length()} bytes (${m4aSnapshot.length() / 1024}KB)")
            Log.i(TAG, "┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            
            val uploadStartTime = System.currentTimeMillis()
            val result = callAnalysisRepository.analyzeSnapshot(
                snapshotFile = m4aSnapshot,
                callId = callId
            )
            val uploadElapsedTime = System.currentTimeMillis() - uploadStartTime
            
            Log.i(TAG, "")
            Log.i(TAG, "┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            Log.i(TAG, "┃ ✅ 서버 전송 완료 (스냅샷 #$snapshotCount)")
            Log.i(TAG, "┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            Log.i(TAG, "┃ ⏱️  총 소요 시간: ${uploadElapsedTime}ms (${String.format("%.2f", uploadElapsedTime / 1000.0)}초)")
            Log.i(TAG, "┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
            Log.i(TAG, "")
            
            // 3. 결과 처리 및 다음 스냅샷 전송
            result.onSuccess { analysisResult ->
                val metadata = currentCallMetadata
                val resultWithCount = analysisResult.copy(
                    snapshotCount = snapshotCount,
                    phoneNumber = metadata?.formattedPhoneNumber
                        ?.takeIf { it.isNotBlank() }
                        ?: analysisResult.phoneNumber.takeIf { it.isNotBlank() }
                        ?: metadata?.rawPhoneNumber
                        ?: analysisResult.phoneNumber,
                    callDate = metadata?.dateLabel
                        ?.takeIf { it.isNotBlank() }
                        ?: analysisResult.callDate,
                    callTime = metadata?.timeLabel
                        ?.takeIf { it.isNotBlank() }
                        ?: analysisResult.callTime
                )
                
                // 📊 상세 로그 출력
                Log.i(TAG, "╔════════════════════════════════════════════════════════════════")
                Log.i(TAG, "║ 🎯 서버 분석 결과 수신 완료 (스냅샷 #$snapshotCount)")
                Log.i(TAG, "╠════════════════════════════════════════════════════════════════")
                Log.i(TAG, "║ 📞 통화 ID: $callId")
                Log.i(TAG, "║ ⚠️  피싱 여부: ${if (resultWithCount.isPhishing) "⛔ 피싱 의심" else "✅ 안전"}")
                Log.i(TAG, "║ 📈 신뢰도: ${String.format("%.1f", resultWithCount.confidence * 100)}% (${resultWithCount.confidence})")
                Log.i(TAG, "║ 🔴 위험 등급: ${resultWithCount.riskLevel}")
                Log.i(TAG, "║ 💬 STT 텍스트: ${resultWithCount.transcriptionText.take(100)}${if (resultWithCount.transcriptionText.length > 100) "..." else ""}")
                Log.i(TAG, "║ 📝 판단 근거: ${resultWithCount.reason}")
                Log.i(TAG, "║ 🔍 탐지된 패턴: ${resultWithCount.detectedPatterns.joinToString(", ")}")
                Log.i(TAG, "║ 🔧 파일 복구: ${if (resultWithCount.repaired) "✅ 복구됨" else "❌ 원본 사용"}")
                Log.i(TAG, "╚════════════════════════════════════════════════════════════════")
                
                // 마지막 분석 결과 저장 (통화 종료 시 DB에 저장)
                lastAnalysisResult = resultWithCount
                Log.i(TAG, "📝 lastAnalysisResult 업데이트 완료")
                Log.i(TAG, "   └─ 전화번호: ${resultWithCount.phoneNumber}")
                Log.i(TAG, "   └─ 날짜: ${resultWithCount.callDate}")
                Log.i(TAG, "   └─ 시간: ${resultWithCount.callTime}")
                
                // StateFlow 업데이트 (ViewModel에서 observe 가능)
                _analysisResult.value = Result.success(resultWithCount)
                
                // 콜백 호출
                onResultCallback?.invoke(Result.success(resultWithCount))
                
                // 응답이 오면 바로 다음 스냅샷 전송
                if (!shouldStop && currentCallId == callId) {
                    Log.i(TAG, "🔄 응답 수신 완료 - 다음 스냅샷 전송 시작")
                    analyzerScope.launch {
                        try {
                            sendSnapshot(callId)
                        } catch (e: Exception) {
                            Log.e(TAG, "❌ 다음 스냅샷 전송 중 예외 발생", e)
                            e.printStackTrace()
                        }
                    }
                } else {
                    Log.i(TAG, "⏹️  다음 스냅샷 전송 중단 - shouldStop=$shouldStop, currentCallId=$currentCallId")
                }
            }.onFailure { error ->
                Log.e(TAG, "╔════════════════════════════════════════════════════════════════")
                Log.e(TAG, "║ ❌ 서버 분석 실패 (스냅샷 #$snapshotCount)")
                Log.e(TAG, "╠════════════════════════════════════════════════════════════════")
                Log.e(TAG, "║ 📞 통화 ID: $callId")
                Log.e(TAG, "║ ⚠️  오류 메시지: ${error.message}")
                Log.e(TAG, "║ 🔍 오류 타입: ${error.javaClass.simpleName}")
                Log.e(TAG, "╚════════════════════════════════════════════════════════════════")
                error.printStackTrace()
                
                // StateFlow 업데이트
                _analysisResult.value = Result.failure(error)
                
                // 콜백 호출
                onResultCallback?.invoke(Result.failure(error))
                
                // 실패해도 응답이 오면 다음 스냅샷 전송 시도
                if (!shouldStop && currentCallId == callId) {
                    Log.w(TAG, "🔄 응답 수신 완료 (실패) - 다음 스냅샷 전송 시작")
                    analyzerScope.launch {
                        try {
                            sendSnapshot(callId)
                        } catch (e: Exception) {
                            Log.e(TAG, "❌ 다음 스냅샷 전송 중 예외 발생", e)
                            e.printStackTrace()
                        }
                    }
                } else {
                    Log.i(TAG, "⏹️  다음 스냅샷 전송 중단 - shouldStop=$shouldStop, currentCallId=$currentCallId")
                }
            }
            
        } catch (e: CancellationException) {
            Log.w(TAG, "⚠️ 스냅샷 처리 취소됨 (정상 종료일 수 있음)")
            // CancellationException은 정상적인 취소이므로 다시 throw하지 않음
            return
        } catch (e: Exception) {
            Log.e(TAG, "")
            Log.e(TAG, "╔════════════════════════════════════════════════════════════════")
            Log.e(TAG, "║ ❌ 스냅샷 생성/전송 중 예외 발생")
            Log.e(TAG, "╠════════════════════════════════════════════════════════════════")
            Log.e(TAG, "║ 📞 통화 ID: $callId")
            Log.e(TAG, "║ 📸 스냅샷 번호: #$snapshotCount")
            Log.e(TAG, "║ 🔍 예외 타입: ${e.javaClass.simpleName}")
            Log.e(TAG, "║ ⚠️  예외 메시지: ${e.message}")
            if (e.cause != null) {
                Log.e(TAG, "║ 🔗 원인 타입: ${e.cause?.javaClass?.simpleName}")
                Log.e(TAG, "║ 🔗 원인 메시지: ${e.cause?.message}")
            }
            Log.e(TAG, "╚════════════════════════════════════════════════════════════════")
            e.printStackTrace()
            onResultCallback?.invoke(Result.failure(e))
        }
    }
    
    /**
     * 통화 분석 종료
     * 스냅샷 파일 삭제 및 리소스 정리
     */
    fun stopAnalysis() {
        Log.i(TAG, "")
        Log.i(TAG, "╔═══════════════════════════════════════════════════════════════════")
        Log.i(TAG, "║ 🛑 통화 분석 종료")
        Log.i(TAG, "╠═══════════════════════════════════════════════════════════════════")
        Log.i(TAG, "║ 📞 통화 ID: $currentCallId")
        Log.i(TAG, "║ 📊 총 스냅샷 수: $snapshotCount")
        Log.i(TAG, "║ 📊 마지막 분석 결과: ${if (lastAnalysisResult != null) "있음" else "없음"}")
        Log.i(TAG, "╚═══════════════════════════════════════════════════════════════════")
        
        shouldStop = true
        analysisJob?.cancel()
        analysisJob = null
        
        // 마지막 분석 결과를 데이터베이스에 저장 (동기적으로 처리)
        val resultToSave = lastAnalysisResult
        if (resultToSave != null) {
            Log.i(TAG, "💾 통화 기록을 데이터베이스에 저장 시작...")
            Log.i(TAG, "   └─ 전화번호: ${resultToSave.phoneNumber}")
            Log.i(TAG, "   └─ 날짜: ${resultToSave.callDate}")
            Log.i(TAG, "   └─ 시간: ${resultToSave.callTime}")
            Log.i(TAG, "   └─ STT 길이: ${resultToSave.transcriptionText.length}자")
            
            analyzerScope.launch {
                try {
                    val entity = resultToSave.toEntity()
                    Log.i(TAG, "   └─ Entity 생성 완료")
                    
                    val recordId = callRecordRepository.insertCallRecord(entity)
                    
                    Log.i(TAG, "✅ 통화 기록 저장 완료 (ID: $recordId)")
                    Log.i(TAG, "   └─ 전화번호: ${resultToSave.phoneNumber}")
                    Log.i(TAG, "   └─ 날짜: ${resultToSave.callDate}")
                    Log.i(TAG, "   └─ 시간: ${resultToSave.callTime}")
                    Log.i(TAG, "   └─ 피싱 여부: ${if (resultToSave.isPhishing) "⛔ 피싱 의심" else "✅ 안전"}")
                    Log.i(TAG, "   └─ STT 텍스트 길이: ${resultToSave.transcriptionText.length}자")
                } catch (e: Exception) {
                    Log.e(TAG, "❌ 통화 기록 저장 실패", e)
                    Log.e(TAG, "   └─ 예외 타입: ${e.javaClass.simpleName}")
                    Log.e(TAG, "   └─ 예외 메시지: ${e.message}")
                    e.printStackTrace()
                }
            }
        } else {
            Log.w(TAG, "⚠️ 저장할 분석 결과가 없습니다 (lastAnalysisResult == null)")
            Log.w(TAG, "   └─ 서버에서 분석 결과를 받지 못했거나 통화가 너무 짧았을 수 있습니다")
        }
        
        // 스냅샷 파일 삭제
        try {
            var deletedCount = 0
            
            if (snapshotFile?.exists() == true) {
                snapshotFile?.delete()
                deletedCount++
            }
            
            if (workDir.exists()) {
                val workFiles = workDir.listFiles()?.size ?: 0
                workDir.deleteRecursively()
                deletedCount += workFiles
            }
            
            if (outDir.exists()) {
                val outFiles = outDir.listFiles()?.size ?: 0
                outDir.deleteRecursively()
                deletedCount += outFiles
            }
            
            Log.i(TAG, "🗑️  스냅샷 파일 정리 완료 (삭제된 파일: ${deletedCount}개)")
        } catch (e: Exception) {
            Log.e(TAG, "❌ 스냅샷 파일 삭제 실패", e)
        }
        
        // StateFlow 초기화하여 UI가 callId 없음을 감지하도록 함
        _analysisResult.value = null
        
        currentCallId = null
        sourceFile = null
        snapshotCount = 0
        currentCallMetadata = null
        onResultCallback = null
        snapshotFile = null
        // lastAnalysisResult는 나중에 초기화 (DB 저장이 완료될 때까지 유지)
        // lastAnalysisResult = null
        
        Log.i(TAG, "✅ 통화 분석 종료 완료 (DB 저장은 비동기로 진행 중)")
        Log.i(TAG, "")
    }
    
    /**
     * 현재 분석 중인지 확인
     */
    fun isAnalyzing(): Boolean {
        return currentCallId != null && !shouldStop
    }

    /**
     * 현재 통화에서 추출된 전화번호 반환
     * (녹음 파일명에서 파싱한 정보를 우선 사용)
     */
    fun currentPhoneNumber(): String? {
        val metadata = currentCallMetadata
        return metadata?.formattedPhoneNumber
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.rawPhoneNumber
    }
}


private data class CallMetadata(
    val rawPhoneNumber: String,
    val formattedPhoneNumber: String,
    val rawDate: String,
    val rawTime: String,
    val dateLabel: String,
    val timeLabel: String
)

private fun extractCallMetadata(file: File): CallMetadata? {
    val baseName = file.nameWithoutExtension
    val regex = Regex("(\\d{11})_(\\d{6})_(\\d{6})")
    val match = regex.find(baseName) ?: return null
    
    val rawNumber = match.groupValues[1]
    val rawDate = match.groupValues[2]
    val rawTime = match.groupValues[3]
    
    return CallMetadata(
        rawPhoneNumber = rawNumber,
        formattedPhoneNumber = formatPhoneNumber(rawNumber),
        rawDate = rawDate,
        rawTime = rawTime,
        dateLabel = formatDate(rawDate),
        timeLabel = formatTime(rawTime)
    )
}

private fun formatPhoneNumber(raw: String): String {
    if (raw.length != 11) return raw
    return "${raw.substring(0, 3)}-${raw.substring(3, 7)}-${raw.substring(7)}"
}

private fun formatDate(raw: String): String {
    return try {
        val inputFormatter = DateTimeFormatter.ofPattern("yyMMdd", Locale.getDefault())
        val outputFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.getDefault())
        val date = LocalDate.parse(raw, inputFormatter)
        date.format(outputFormatter)
    } catch (e: DateTimeParseException) {
        raw
    }
}

private fun formatTime(raw: String): String {
    return try {
        val inputFormatter = DateTimeFormatter.ofPattern("HHmmss", Locale.getDefault())
        val outputFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
        val time = LocalTime.parse(raw, inputFormatter)
        time.format(outputFormatter)
    } catch (e: DateTimeParseException) {
        raw
    }
}
