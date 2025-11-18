package com.sajaguys.phishing.platform.call

import android.content.Context
import android.util.Log
import com.sajaguys.phishing.core.domain.model.CallAnalysisResult
import com.sajaguys.phishing.core.domain.repository.CallAnalysisRepository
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
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 통화 분석기
 * 실시간으로 스냅샷을 생성하여 서버에 보내고 분석 결과를 받아옴
 * 
 * 동작 방식:
 * 1. 전화 시작 후 15초 뒤 첫 번째 스냅샷 전송
 * 2. 서버 응답이 오면 그동안 쌓인 전체 스냅샷을 다시 전송
 * 3. confidence >= 0.7이면 전송 중단
 * 4. 전화 종료 시 스냅샷 파일 삭제
 */
@Singleton
class CallAnalyzer @Inject constructor(
    private val callAnalysisRepository: CallAnalysisRepository,
    @ApplicationContext private val context: Context
) {
    private val analyzerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var analysisJob: Job? = null
    
    private var currentCallId: String? = null
    private var sourceFile: File? = null
    private var snapshotCount = 0
    private var shouldStop = false
    private var onResultCallback: ((Result<CallAnalysisResult>) -> Unit)? = null
    
    // 스냅샷 파일 경로
    private var snapshotFile: File? = null
    private val workDir = File(context.cacheDir, "snapshot_work")
    private val outDir = File(context.cacheDir, "snapshot_out")
    
    // ViewModel과 공유할 결과 StateFlow
    private val _analysisResult = MutableStateFlow<Result<CallAnalysisResult>?>(null)
    val analysisResult: StateFlow<Result<CallAnalysisResult>?> = _analysisResult.asStateFlow()
    
    companion object {
        private const val TAG = "CallAnalyzer"
        private const val FIRST_SNAPSHOT_DELAY_MS = 15_000L // 첫 전송: 15초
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
            Log.w(TAG, "이미 분석 중인 통화가 있습니다: $currentCallId")
            return
        }
        
        Log.i(TAG, "========== 통화 분석 시작 ==========")
        Log.i(TAG, "callId: $callId, 파일: ${sourceFile.name} (${sourceFile.length()} bytes)")
        
        this.currentCallId = callId
        this.sourceFile = sourceFile
        this.snapshotCount = 0
        this.shouldStop = false
        this.onResultCallback = onResult
        
        // 스냅샷 디렉토리 초기화
        if (workDir.exists()) {
            workDir.deleteRecursively()
        }
        if (outDir.exists()) {
            outDir.deleteRecursively()
        }
        workDir.mkdirs()
        outDir.mkdirs()
        
        // 분석 작업 시작
        analysisJob = analyzerScope.launch {
            try {
                Log.i(TAG, "Step 1: 첫 스냅샷 대기 중... (15초)")
                // 첫 번째 스냅샷: 15초 후 전송
                delay(FIRST_SNAPSHOT_DELAY_MS)
                
                if (shouldStop || currentCallId != callId) {
                    Log.w(TAG, "분석 중단됨")
                    return@launch
                }
                
                Log.i(TAG, "Step 2: 스냅샷 생성 및 전송 시작")
                sendSnapshot(callId)
                
                // 이후: 서버 응답이 올 때마다 재전송
                // (sendSnapshot 내부에서 다음 전송을 트리거)
                
            } catch (e: Exception) {
                Log.e(TAG, "분석 작업 실패", e)
                onResultCallback?.invoke(Result.failure(e))
            }
        }
    }
    
    /**
     * 스냅샷 생성 및 서버 전송
     */
    private suspend fun sendSnapshot(callId: String) {
        if (shouldStop || currentCallId != callId) {
            return
        }
        
        val source = sourceFile ?: run {
            Log.e(TAG, "원본 파일이 없습니다")
            return
        }
        
        snapshotCount++
        Log.i(TAG, "Step 2: 스냅샷 생성 중... (#$snapshotCount)")
        Log.i(TAG, "Step 2: 원본 파일 - 경로: ${source.absolutePath}, 크기: ${source.length()} bytes, 존재: ${source.exists()}")
        
        try {
            // 1. 스냅샷 생성 (M4A 형식)
            Log.i(TAG, "Step 2: RecordingSnapshotter.snapshotAndFinalize 호출 시작")
            val m4aSnapshot = RecordingSnapshotter.snapshotAndFinalize(
                source = source,
                workDir = workDir,
                outDir = outDir
            )
            
            Log.i(TAG, "Step 2: RecordingSnapshotter.snapshotAndFinalize 호출 완료")
            snapshotFile = m4aSnapshot
            Log.i(TAG, "Step 2: ✅ 스냅샷 생성 완료 (${m4aSnapshot.length()} bytes, 경로: ${m4aSnapshot.absolutePath})")
            
            // 2. 서버에 전송
            Log.i(TAG, "Step 3: 서버 전송 중...")
            val result = callAnalysisRepository.analyzeSnapshot(
                snapshotFile = m4aSnapshot,
                callId = callId
            )
            
            Log.i(TAG, "Step 3: 서버 API 호출 완료, 결과 처리 중...")
            
            // 3. 결과 처리
            result.onSuccess { analysisResult ->
                val resultWithCount = analysisResult.copy(snapshotCount = snapshotCount)
                Log.i(TAG, "Step 4: ✅ 분석 완료 - 피싱: ${resultWithCount.isPhishing}, 신뢰도: ${(resultWithCount.confidence * 100).toInt()}%")
                
                // StateFlow 업데이트 (ViewModel에서 observe 가능)
                _analysisResult.value = Result.success(resultWithCount)
                
                // 콜백 호출
                onResultCallback?.invoke(Result.success(resultWithCount))
                
                // confidence >= 0.7이면 전송 중단
                if (resultWithCount.confidence >= 0.7f) {
                    Log.w(TAG, "⚠️ 신뢰도 ${(resultWithCount.confidence * 100).toInt()}% >= 70% → 전송 중단")
                    shouldStop = true
                    return@onSuccess
                }
                
                // 다음 전송: 서버 응답이 왔으므로 즉시 재전송
                if (!shouldStop && currentCallId == callId) {
                    sendSnapshot(callId)
                }
            }.onFailure { error ->
                Log.e(TAG, "Step 4: ❌ 분석 실패: ${error.message}")
                
                // StateFlow 업데이트
                _analysisResult.value = Result.failure(error)
                
                // 콜백 호출
                onResultCallback?.invoke(Result.failure(error))
                
                // 실패해도 재시도 (선택적)
                // 필요시 재시도 로직 추가 가능
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Step 2: ❌ 스냅샷 생성/전송 실패", e)
            Log.e(TAG, "Step 2: 예외 타입: ${e.javaClass.simpleName}, 메시지: ${e.message}")
            e.printStackTrace()
            onResultCallback?.invoke(Result.failure(e))
        }
    }
    
    /**
     * 통화 분석 종료
     * 스냅샷 파일 삭제 및 리소스 정리
     */
    fun stopAnalysis() {
        Log.d(TAG, "통화 분석 종료: callId=$currentCallId")
        
        shouldStop = true
        analysisJob?.cancel()
        analysisJob = null
        
        // 스냅샷 파일 삭제
        try {
            snapshotFile?.delete()
            if (workDir.exists()) {
                workDir.deleteRecursively()
            }
            if (outDir.exists()) {
                outDir.deleteRecursively()
            }
            Log.d(TAG, "스냅샷 파일 삭제 완료")
        } catch (e: Exception) {
            Log.e(TAG, "스냅샷 파일 삭제 실패", e)
        }
        
        currentCallId = null
        sourceFile = null
        snapshotCount = 0
        onResultCallback = null
        snapshotFile = null
        
        // StateFlow 초기화
        _analysisResult.value = null
    }
    
    /**
     * 현재 분석 중인지 확인
     */
    fun isAnalyzing(): Boolean {
        return currentCallId != null && !shouldStop
    }
}

