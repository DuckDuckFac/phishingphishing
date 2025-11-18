package com.sajaguys.phishing.feature.call

import android.app.Service
import android.content.Intent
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
        return START_STICKY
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
            
            // 녹음 파일 경로 추정
            // 실제로는 설정에서 가져오거나 사용자가 지정한 경로 사용
            Log.i(TAG, "========== 녹음 파일 찾기 시작 ==========")
            val recordingFile = try {
                findRecordingFile(phoneNumber)
            } catch (e: Exception) {
                Log.e(TAG, "녹음 파일 찾기 실패", e)
                null
            }
            
            if (recordingFile == null) {
                Log.w(TAG, "========== 녹음 파일을 찾을 수 없음 - 분석을 시작하지 않음 ==========")
                // 파일이 없어도 크래시하지 않도록 그냥 리턴
                return
            }
            
            // 파일 존재 확인
            if (!recordingFile.exists()) {
                Log.w(TAG, "========== 녹음 파일이 존재하지 않음: ${recordingFile.absolutePath} ==========")
                return
            }
            
            currentCallId = "call_${System.currentTimeMillis()}"
            
            Log.i(TAG, "========== 통화 시작 → 분석 시작: ${recordingFile.name} (${recordingFile.length()} bytes) ==========")
            
            serviceScope.launch {
                try {
                    isMonitoring = true
                    Log.i(TAG, "========== CallAnalyzer.startAnalysis 호출 전 ==========")
                    
                    // CallAnalyzer 시작 (서버에 스냅샷 전송)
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
                    Log.e(TAG, "스택 트레이스:", e)
                    isMonitoring = false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "onCallStarted 실패", e)
            Log.e(TAG, "스택 트레이스:", e)
        }
    }
    
    /**
     * 통화 종료 시
     */
    private fun onCallEnded() {
        try {
            if (!isMonitoring) {
                return
            }
            
            serviceScope.launch {
                try {
                    Log.i(TAG, "통화 종료 → 분석 종료")
                    
                    // CallAnalyzer 초기화 확인
                    if (::callAnalyzer.isInitialized) {
                        callAnalyzer.stopAnalysis()
                    }
                    
                    isMonitoring = false
                    currentCallId = null
                } catch (e: Exception) {
                    Log.e(TAG, "통화 분석 종료 실패", e)
                    Log.e(TAG, "스택 트레이스:", e)
                    isMonitoring = false
                    currentCallId = null
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "onCallEnded 실패", e)
            Log.e(TAG, "스택 트레이스:", e)
        }
    }
    
    /**
     * 녹음 파일 찾기
     * TODO: 실제 환경에 맞게 구현 필요
     */
    private fun findRecordingFile(phoneNumber: String?): File? {
        return try {
            // 일반적인 녹음 파일 저장 경로들
            val possiblePaths = listOf(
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
                        Log.w(TAG, "디렉토리 읽기 권한 없음: $path")
                        continue
                    }
                    
                    // 가장 최근 파일 찾기
                    val files = dir.listFiles()
                    if (files == null) {
                        Log.w(TAG, "디렉토리 파일 목록을 가져올 수 없음: $path")
                        continue
                    }
                    
                    val recentFile = files
                        .filter { it.isFile }
                        .filter { 
                            it.name.endsWith(".wav", ignoreCase = true) || 
                            it.name.endsWith(".m4a", ignoreCase = true) ||
                            it.name.endsWith(".mp3", ignoreCase = true)
                        }
                        .maxByOrNull { it.lastModified() }
                    
                    if (recentFile != null) {
                        val timeDiff = System.currentTimeMillis() - recentFile.lastModified()
                        Log.i(TAG, "========== 최근 파일 발견: ${recentFile.absolutePath}, 시간 차이: ${timeDiff}ms ==========")
                        if (timeDiff < 10000) { // 10초 이내로 변경
                            Log.i(TAG, "========== 녹음 파일 선택: ${recentFile.absolutePath} ==========")
                            return recentFile
                        } else {
                            Log.w(TAG, "========== 파일이 너무 오래됨 (${timeDiff}ms > 10000ms) ==========")
                        }
                    } else {
                        Log.w(TAG, "========== 해당 디렉토리에 녹음 파일 없음: $path ==========")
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
    
    companion object {
        private const val TAG = "CallMonitoringService"
    }
}











