package com.sajaguys.phishing.feature.call

import android.app.Service
import android.content.Intent
import android.os.FileObserver
import android.os.IBinder
import android.telephony.TelephonyManager
import android.util.Log
import com.sajaguys.phishing.core.domain.usecase.StartRealtimeAnalysisUseCase
import com.sajaguys.phishing.core.domain.usecase.StopRealtimeAnalysisUseCase
import com.sajaguys.phishing.platform.call.CallAnalyzer
import com.sajaguys.phishing.platform.call.CallStateObserver
import com.sajaguys.phishing.platform.call.CallStateObserverImpl
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    lateinit var callAnalyzer: CallAnalyzer
    
    private var callStateObserver: CallStateObserver? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    
    private var currentCallId: String? = null
    private var isMonitoring = false
    private var directoryObserver: FileObserver? = null
    private val observedFiles = mutableSetOf<String>() // 이미 처리한 파일 추적
    private var fileFound = false // 파일을 찾았는지 여부 (폴링 중단용)
    
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "CallMonitoringService 생성")
        
        try {
            // 통화 상태 감지 시작
            callStateObserver = CallStateObserverImpl(
                context = applicationContext,
                onCallStateChanged = { state, phoneNumber ->
                    try {
                        handleCallStateChanged(state, phoneNumber)
                    } catch (e: Exception) {
                        Log.e(TAG, "통화 상태 변경 처리 중 예외 발생", e)
                    }
                }
            )
            
            callStateObserver?.start()
            Log.d(TAG, "CallStateObserver 시작 완료")
        } catch (e: Exception) {
            Log.e(TAG, "CallMonitoringService 초기화 실패", e)
        }
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "서비스 시작")
        
        // Foreground Service 필수: 5초 이내에 startForeground() 호출 필요
        try {
            val notification = createNotification()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                // Android 10+ (API 29+): foregroundServiceType 지정
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            Log.d(TAG, "Foreground Service 시작 완료")
        } catch (e: Exception) {
            Log.e(TAG, "Foreground Service 시작 실패", e)
        }
        
        return START_STICKY
    }
    
    private fun createNotification(): android.app.Notification {
        val channelId = "call_monitoring_channel"
        
        // Android 8.0+ Notification Channel 생성
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                channelId,
                "통화 모니터링",
                android.app.NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "통화 중 피싱 감지 서비스"
                setShowBadge(false)
            }
            
            val notificationManager = getSystemService(android.app.NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
        
        return android.app.Notification.Builder(this, channelId)
            .setContentTitle("통화 모니터링 중")
            .setContentText("피싱 감지 서비스가 실행 중입니다")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()
    }
    
    companion object {
        private const val TAG = "CallMonitoringService"
        private const val NOTIFICATION_ID = 1001
    }
    
    /**
     * 통화 상태 변경 처리
     */
    private fun handleCallStateChanged(state: Int, phoneNumber: String?) {
        try {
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
        } catch (e: Exception) {
            Log.e(TAG, "통화 상태 변경 처리 실패", e)
        }
    }
    
    /**
     * 통화 시작 시
     */
    private fun onCallStarted(phoneNumber: String?) {
        try {
            if (isMonitoring) {
                Log.w(TAG, "이미 모니터링 중")
                return
            }
            
            // CallAnalyzer 초기화 확인
            if (!::callAnalyzer.isInitialized) {
                Log.e(TAG, "CallAnalyzer가 초기화되지 않음")
                return
            }
            
            currentCallId = "call_${System.currentTimeMillis()}"
            
            // 전화 시작 시점의 타임스탬프 저장 (이 이후에 생성된 파일만 찾음)
            val callStartTime = System.currentTimeMillis()
            observedFiles.clear() // 새 통화 시작 시 추적 리스트 초기화
            fileFound = false // 파일 찾기 플래그 초기화
            
            serviceScope.launch {
                try {
                    isMonitoring = true
                    
                    // 먼저 기존 파일이 있는지 확인
                    var recordingFile = findRecordingFile(phoneNumber, callStartTime)
                    
                    if (recordingFile == null) {
                        // 기존 파일이 없으면 FileObserver로 디렉토리 감시 시작
                        startDirectoryWatcher(callStartTime)
                        
                        // 동시에 폴링도 계속 (최대 15초)
                        val maxWaitTime = 15_000L
                        val pollInterval = 500L
                        var elapsed = 0L
                        
                        while (elapsed < maxWaitTime && recordingFile == null && !fileFound) {
                            delay(pollInterval)
                            elapsed += pollInterval
                            
                            // FileObserver가 파일을 찾았으면 폴링 중단
                            if (fileFound) {
                                break
                            }
                            
                            recordingFile = findRecordingFile(phoneNumber, callStartTime)
                            
                            // 통화가 종료되었으면 중단
                            if (!isMonitoring || currentCallId == null) {
                                stopDirectoryWatcher()
                                return@launch
                            }
                        }
                        
                        stopDirectoryWatcher()
                    }
                    
                    // FileObserver가 파일을 찾아서 분석을 시작했다면 여기서는 아무것도 하지 않음
                    if (fileFound) {
                        return@launch
                    }
                    
                    if (recordingFile == null) {
                        Log.w(TAG, "========== 녹음 파일을 찾을 수 없음 - 분석을 시작하지 않음 ==========")
                        isMonitoring = false
                        return@launch
                    }
                    
                    // 파일 존재 확인
                    if (!recordingFile.exists()) {
                        Log.w(TAG, "========== 녹음 파일이 존재하지 않음: ${recordingFile.absolutePath} ==========")
                        isMonitoring = false
                        return@launch
                    }
                    
                    Log.i(TAG, "========== 통화 시작 → 분석 시작: ${recordingFile.name} (${recordingFile.length()} bytes) ==========")
                    
                    // CallAnalyzer 시작 (서버에 스냅샷 전송)
                    // RecordingSnapshotter가 이 파일을 실시간으로 추적하며 복사함
                    callAnalyzer.startAnalysis(
                        sourceFile = recordingFile,
                        callId = currentCallId!!,
                        onResult = { result ->
                            try {
                                result.onSuccess { analysisResult ->
                                    // 피싱 의심 시 알림
                                    if (analysisResult.isPhishing) {
                                        try {
                                            showPhishingNotification(analysisResult.confidence)
                                        } catch (e: Exception) {
                                            Log.e(TAG, "알림 표시 실패", e)
                                        }
                                    }
                                }.onFailure { error ->
                                    Log.e(TAG, "분석 실패", error)
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "결과 처리 중 예외 발생", e)
                            }
                        }
                    )
                        
                } catch (e: Exception) {
                    Log.e(TAG, "통화 분석 시작 실패", e)
                    isMonitoring = false
                    stopDirectoryWatcher()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "onCallStarted 실패", e)
        }
    }
    
    /**
     * 통화 종료 시
     */
    private fun onCallEnded() {
        try {
            stopDirectoryWatcher()
            
            if (!isMonitoring) {
                Log.i(TAG, "⚠️ onCallEnded: 이미 모니터링 중이 아님")
                return
            }
            
            serviceScope.launch {
                try {
                    Log.i(TAG, "")
                    Log.i(TAG, "═══════════════════════════════════════════")
                    Log.i(TAG, "📞 통화 종료 감지 → 분석 종료 시작")
                    Log.i(TAG, "═══════════════════════════════════════════")
                    
                    // CallAnalyzer 초기화 확인
                    if (::callAnalyzer.isInitialized) {
                        Log.i(TAG, "✅ CallAnalyzer 초기화됨 → stopAnalysis() 호출")
                        callAnalyzer.stopAnalysis()
                        Log.i(TAG, "✅ stopAnalysis() 호출 완료")
                    } else {
                        Log.w(TAG, "⚠️ CallAnalyzer가 초기화되지 않음")
                    }
                    
                    isMonitoring = false
                    currentCallId = null
                    observedFiles.clear()
                    fileFound = false
                    
                    Log.i(TAG, "✅ onCallEnded 처리 완료")
                    Log.i(TAG, "")
                } catch (e: Exception) {
                    Log.e(TAG, "❌ 통화 분석 종료 실패", e)
                    e.printStackTrace()
                    isMonitoring = false
                    currentCallId = null
                    observedFiles.clear()
                    fileFound = false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ onCallEnded 실패", e)
            e.printStackTrace()
        }
    }
    
    /**
     * 디렉토리 감시 시작 (FileObserver 사용)
     */
    private fun startDirectoryWatcher(callStartTime: Long) {
        try {
            val recordingDir = File("/storage/emulated/0/Recordings/Call")
            if (!recordingDir.exists() || !recordingDir.isDirectory) {
                return
            }
            
            stopDirectoryWatcher() // 기존 감시 중단
            
            directoryObserver = object : FileObserver(recordingDir, CREATE or MOVED_TO) {
                override fun onEvent(event: Int, path: String?) {
                    if (path == null || fileFound) return
                    
                    when (event and ALL_EVENTS) {
                        CREATE, MOVED_TO -> {
                            val file = File(recordingDir, path)
                            
                            // 이미 처리한 파일이면 스킵
                            if (observedFiles.contains(file.absolutePath)) {
                                return
                            }
                            
                            // 오디오 파일 확장자 확인
                            val isAudioFile = path.endsWith(".wav", ignoreCase = true) ||
                                    path.endsWith(".m4a", ignoreCase = true) ||
                                    path.endsWith(".mp3", ignoreCase = true) ||
                                    path.endsWith(".amr", ignoreCase = true) ||
                                    path.endsWith(".3gp", ignoreCase = true)
                            
                            if (isAudioFile && file.exists()) {
                                // 파일 생성 시간 확인 (전화 시작 이후인지)
                                val fileTime = file.lastModified()
                                val timeDiff = System.currentTimeMillis() - fileTime
                                
                                if (fileTime >= callStartTime && timeDiff < 15000) {
                                    Log.i(TAG, "========== 새 녹음 파일 감지: ${file.name} (${file.length()} bytes) ==========")
                                    
                                    observedFiles.add(file.absolutePath)
                                    
                                    // 파일이 약간 커질 때까지 대기 후 처리
                                    serviceScope.launch(Dispatchers.IO) {
                                        delay(1000) // 1초 대기하여 파일이 충분히 생성되도록
                                        
                                        if (file.exists() && file.length() > 0 && !fileFound) {
                                            // 파일을 찾았으므로 분석 시작
                                            fileFound = true
                                            startAnalysisWithFile(file)
                                        } else if (fileFound) {
                                            // 이미 다른 파일로 분석이 시작되었으면 스킵
                                            observedFiles.remove(file.absolutePath)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            
            directoryObserver?.startWatching()
            
        } catch (e: Exception) {
            Log.e(TAG, "FileObserver 시작 실패", e)
        }
    }
    
    /**
     * 디렉토리 감시 중단
     */
    private fun stopDirectoryWatcher() {
        try {
            directoryObserver?.stopWatching()
            directoryObserver = null
        } catch (e: Exception) {
            Log.e(TAG, "FileObserver 중단 실패", e)
        }
    }
    
    /**
     * 찾은 파일로 분석 시작
     */
    private fun startAnalysisWithFile(recordingFile: File) {
        if (!isMonitoring || currentCallId == null) {
            return
        }
        
        serviceScope.launch {
            try {
                Log.i(TAG, "========== 통화 시작 → 분석 시작: ${recordingFile.name} (${recordingFile.length()} bytes) ==========")
                
                // CallAnalyzer 시작
                callAnalyzer.startAnalysis(
                    sourceFile = recordingFile,
                    callId = currentCallId!!,
                    onResult = { result ->
                        try {
                            result.onSuccess { analysisResult ->
                                // 피싱 의심 시 알림
                                if (analysisResult.isPhishing) {
                                    try {
                                        showPhishingNotification(analysisResult.confidence)
                                    } catch (e: Exception) {
                                        Log.e(TAG, "알림 표시 실패", e)
                                    }
                                }
                            }.onFailure { error ->
                                Log.e(TAG, "분석 실패", error)
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "결과 처리 중 예외 발생", e)
                        }
                    }
                )
                
            } catch (e: Exception) {
                Log.e(TAG, "파일 분석 시작 실패", e)
            }
        }
    }
    
    /**
     * 녹음 파일 찾기
     * 전화 시작 후 생성된 최신 녹음 파일을 찾는다.
     * @param phoneNumber 전화번호 (현재는 사용하지 않음)
     * @param afterTimestamp 이 타임스탬프 이후에 생성된 파일만 찾음 (전화 시작 시점)
     */
    private fun findRecordingFile(phoneNumber: String?, afterTimestamp: Long? = null): File? {
        return try {
            // 일반적인 녹음 파일 저장 경로들
            val possiblePaths = listOf(
                "/storage/emulated/0/Recordings/Call",  // 실제 경로 추가
                "/storage/emulated/0/Recordings",       // 상위 디렉토리도 확인
                "/sdcard/Recordings/Call",
                "/sdcard/Recordings",
                "/sdcard/CallRecordings",
                "/sdcard/Call",
                "/sdcard/Music/Call recordings",
                "/sdcard/MIUI/sound_recorder/call_rec"  // Xiaomi
            )
            
            for (path in possiblePaths) {
                try {
                    val dir = File(path)
                    
                    if (!dir.exists() || !dir.isDirectory) {
                        continue
                    }
                    
                    // 디렉토리 읽기 권한 확인
                    if (!dir.canRead()) {
                        continue
                    }
                    
                    // 하위 디렉토리 포함하여 모든 오디오 파일 찾기
                    val audioFiles = mutableListOf<File>()
                    
                    // 현재 디렉토리의 파일들 (한글 파일명 포함)
                    val files = dir.listFiles()
                    if (files != null) {
                        audioFiles.addAll(files.filter { it.isFile && 
                            (it.name.endsWith(".wav", ignoreCase = true) || 
                             it.name.endsWith(".m4a", ignoreCase = true) ||
                             it.name.endsWith(".mp3", ignoreCase = true) ||
                             it.name.endsWith(".amr", ignoreCase = true) ||
                             it.name.endsWith(".3gp", ignoreCase = true))
                        })
                        
                        // 하위 디렉토리도 검색 (Call, CallRecordings 등)
                        files.filter { it.isDirectory }.forEach { subDir ->
                            try {
                                val subFiles = subDir.listFiles()
                                if (subFiles != null) {
                                    audioFiles.addAll(subFiles.filter { it.isFile &&
                                        (it.name.endsWith(".wav", ignoreCase = true) || 
                                         it.name.endsWith(".m4a", ignoreCase = true) ||
                                         it.name.endsWith(".mp3", ignoreCase = true) ||
                                         it.name.endsWith(".amr", ignoreCase = true) ||
                                         it.name.endsWith(".3gp", ignoreCase = true))
                                    })
                                }
                            } catch (e: Exception) {
                                // 하위 디렉토리 검색 실패 시 무시
                            }
                        }
                    } else {
                        continue
                    }
                    
                    if (audioFiles.isEmpty()) {
                        continue
                    }
                    
                    // 가장 최근 파일 찾기
                    // afterTimestamp 이후에 생성된 파일만 필터링
                    val recentFiles = if (afterTimestamp != null) {
                        audioFiles.filter { it.lastModified() >= afterTimestamp }
                    } else {
                        audioFiles
                    }
                    
                    val recentFile = recentFiles.maxByOrNull { it.lastModified() }
                    
                    if (recentFile != null) {
                        val timeDiff = System.currentTimeMillis() - recentFile.lastModified()
                        val createdAfterCall = if (afterTimestamp != null) {
                            recentFile.lastModified() >= afterTimestamp
                        } else {
                            true
                        }
                        
                        // 전화 시작 이후 생성되었고, 10초 이내의 파일이면 선택
                        if (createdAfterCall && timeDiff < 10000) {
                            return recentFile
                        }
                    }
                } catch (e: SecurityException) {
                    Log.w(TAG, "파일 접근 권한 없음: $path", e)
                    continue
                } catch (e: Exception) {
                    Log.w(TAG, "경로 확인 실패: $path", e)
                    continue
                }
            }
            
            null
        } catch (e: Exception) {
            Log.e(TAG, "findRecordingFile 실패", e)
            null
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
        
        try {
            stopDirectoryWatcher()
            callStateObserver?.stop()
            callStateObserver = null
            
            // 분석 중이면 종료
            if (isMonitoring) {
                try {
                    if (::callAnalyzer.isInitialized) {
                        callAnalyzer.stopAnalysis()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "CallAnalyzer 종료 실패", e)
                }
                
                try {
                    serviceScope.launch {
                        if (::stopRealtimeAnalysis.isInitialized) {
                            stopRealtimeAnalysis()
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "stopRealtimeAnalysis 호출 실패", e)
                }
            }
            
            serviceScope.cancel()
        } catch (e: Exception) {
            Log.e(TAG, "onDestroy 처리 중 예외 발생", e)
        }
    }
}












