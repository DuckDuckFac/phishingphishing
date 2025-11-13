package com.sajaguys.phishing.feature.call

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import android.util.Log
import com.sajaguys.phishing.core.domain.usecase.StartRealtimeAnalysisUseCase
import com.sajaguys.phishing.core.domain.usecase.StopRealtimeAnalysisUseCase
import com.sajaguys.phishing.feature.callrecording.domain.CallRecordingManager
import com.sajaguys.phishing.platform.call.CallStateObserver
import com.sajaguys.phishing.platform.call.CallStateObserverImpl
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * 통화 모니터링 서비스
 * 통화 상태를 감지하여 자동으로 실시간 분석을 시작/종료
 *
 * 사용법:
 * 1. AndroidManifest.xml에 서비스 등록
 * 2. startService(Intent(context, CallMonitoringService::class.java))
 */
@AndroidEntryPoint
class CallMonitoringService : Service() {

    @Inject
    lateinit var startRealtimeAnalysis: StartRealtimeAnalysisUseCase

    @Inject
    lateinit var stopRealtimeAnalysis: StopRealtimeAnalysisUseCase

    @Inject
    lateinit var callRecordingManager: CallRecordingManager

    private var callStateObserver: CallStateObserver? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var currentCallId: String? = null
    private var isMonitoring = false
    private var callStartTimestamp: Long = 0L

    private var activeRecordingFile: File? = null
    private var directoryWatchJob: Job? = null
    private var analysisJob: Job? = null
    private var snapshotJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "CallMonitoringService 생성")

        // 통화 상태 감지 시작
        callStateObserver = CallStateObserverImpl(
            context = applicationContext,
            onCallStateChanged = { state, phoneNumber ->
                handleCallStateChanged(state, phoneNumber)
            }
        )

        callStateObserver?.start()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "서비스 시작")
        return START_STICKY
    }

    /**
     * 통화 상태 변경 처리
     */
    private fun handleCallStateChanged(state: Int, phoneNumber: String?) {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                Log.d(TAG, "전화 수신 중: $phoneNumber")
            }

            TelephonyManager.CALL_STATE_OFFHOOK -> {
                Log.d(TAG, "통화 시작: $phoneNumber")
                onCallStarted(phoneNumber)
            }

            TelephonyManager.CALL_STATE_IDLE -> {
                Log.d(TAG, "통화 종료")
                onCallEnded()
            }
        }
    }

    /**
     * 통화 시작 시
     */
    private fun onCallStarted(phoneNumber: String?) {
        if (isMonitoring) {
            Log.w(TAG, "이미 모니터링 중")
            return
        }

        callStartTimestamp = System.currentTimeMillis()
        currentCallId = "call_${callStartTimestamp}"
        activeRecordingFile = null

        serviceScope.launch {
            val directory = callRecordingManager.getRecordingDirectory()
            if (directory == null || !directory.exists()) {
                Log.w(TAG, "녹음 디렉터리가 설정되지 않았습니다. 설정 화면에서 폴더를 지정해주세요.")
                return@launch
            }

            directoryWatchJob?.cancel()
            directoryWatchJob = launch(Dispatchers.IO) {
                Log.d(TAG, "녹음 디렉터리 감시 시작: ${directory.absolutePath}")
                val flow = callRecordingManager.watchNewRecordings(callStartTimestamp)
                flow.collect { file ->
                    Log.d(TAG, "녹음 파일 감지됨: ${file.absolutePath}")
                    activeRecordingFile = file
                    callRecordingManager.clearSnapshots()
                    startLiveSnapshots(file)
                    if (!isMonitoring && currentCallId != null) {
                        startRealtimeMonitoring(file, currentCallId!!)
                    }
                }
            }
        }
    }

    /**
     * 실시간 분석 시작
     */
    private fun startRealtimeMonitoring(recordingFile: File, callId: String) {
        if (!ENABLE_REALTIME_ANALYSIS) {
            Log.d(TAG, "실시간 분석 비활성화 상태. 녹음 스냅샷만 수행합니다.")
            return
        }

        analysisJob?.cancel()
        analysisJob = serviceScope.launch {
            try {
                Log.d(TAG, "실시간 분석 시작: $callId, file=${recordingFile.absolutePath}")
                isMonitoring = true
                startRealtimeAnalysis(recordingFile, callId)
                    .collect { result ->
                        result.onSuccess { analysisResult ->
                            Log.d(TAG, "위험도: ${analysisResult.currentRiskScore}")
                            if (analysisResult.isPhishingSuspected) {
                                showPhishingNotification(analysisResult.currentRiskScore)
                            }
                        }

                        result.onFailure { error ->
                            Log.e(TAG, "분석 실패", error)
                        }
                    }
            } catch (e: Exception) {
                Log.e(TAG, "실시간 분석 시작 실패", e)
            }
        }
    }

    private fun startLiveSnapshots(recordingFile: File) {
        snapshotJob?.cancel()
        snapshotJob = serviceScope.launch(Dispatchers.IO) {
            while (isActive) {
                val fileSize = recordingFile.length()
                Log.d(TAG, "스냅샷 루프 - 현재 크기: $fileSize bytes")
                if (fileSize < MIN_SNAPSHOT_BYTES) {
                    Log.d(TAG, "스냅샷 건너뜀 - 최소 크기 미달 (${fileSize} < $MIN_SNAPSHOT_BYTES)")
                    delay(SNAPSHOT_INTERVAL_MS)
                    continue
                }

                try {
                    callRecordingManager.createLiveSnapshot(recordingFile)
                    logLiveDir()
                } catch (e: Exception) {
                    Log.e(TAG, "스냅샷 생성 실패", e)
                }
                delay(SNAPSHOT_INTERVAL_MS)
            }
        }
    }

    /**
     * 통화 종료 시
     */
    private fun onCallEnded() {
        directoryWatchJob?.cancel()
        directoryWatchJob = null

        snapshotJob?.cancel()
        snapshotJob = null

        if (!isMonitoring && activeRecordingFile == null) {
            Log.d(TAG, "모니터링 중이 아니거나 녹음 파일이 감지되지 않음")
            return
        }

        serviceScope.launch {
            try {
                Log.d(TAG, "실시간 분석 종료: $currentCallId")
                if (ENABLE_REALTIME_ANALYSIS) {
                    stopRealtimeAnalysis()
                }
                analysisJob?.cancel()
                analysisJob = null
                isMonitoring = false

                withContext(Dispatchers.IO) {
                    val finalized = callRecordingManager.finalizeRecording(activeRecordingFile)
                    finalized?.let {
                        Log.d(TAG, "녹음 파일 처리 완료: ${it.absolutePath}")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "실시간 분석 종료 실패", e)
            } finally {
                currentCallId = null
                activeRecordingFile = null
            }
        }
    }

    /**
     * 피싱 알림 표시
     */
    private fun showPhishingNotification(riskScore: Float) {
        // TODO: NotificationManager를 사용하여 알림 표시
        Log.w(TAG, "⚠️ 피싱 의심! 위험도: ${(riskScore * 100).toInt()}%")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "CallMonitoringService 종료")

        callStateObserver?.stop()
        callStateObserver = null

        directoryWatchJob?.cancel()
        directoryWatchJob = null

        snapshotJob?.cancel()
        snapshotJob = null

        analysisJob?.cancel()
        analysisJob = null

        serviceScope.cancel()

        if (isMonitoring && ENABLE_REALTIME_ANALYSIS) {
            serviceScope.launch {
                stopRealtimeAnalysis()
            }
        }
    }

    private fun logLiveDir() {
        val liveDir = File(applicationContext.getExternalFilesDir(null), "call_recordings/live")
        val files = liveDir.listFiles()?.joinToString { it.name + " (" + it.length() + " bytes)" }
        Log.d(TAG, "스냅샷 디렉터리 상태: ${liveDir.absolutePath} files=$files")
    }

    companion object {
        private const val TAG = "CallMonitoringService"
        private const val SNAPSHOT_INTERVAL_MS = 28_000L
        private const val MIN_SNAPSHOT_BYTES = 64 * 1024 // 64KB 이상일 때부터 스냅샷 수행
        private const val ENABLE_REALTIME_ANALYSIS = false
    }
}







