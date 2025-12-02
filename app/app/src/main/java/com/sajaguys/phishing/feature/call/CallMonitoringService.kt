package com.sajaguys.phishing.feature.call

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import android.util.Log
import com.sajaguys.phishing.core.domain.usecase.StartRealtimeAnalysisUseCase
import com.sajaguys.phishing.core.domain.usecase.StopRealtimeAnalysisUseCase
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
    
    private var callStateObserver: CallStateObserver? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    
    private var currentCallId: String? = null
    private var isMonitoring = false
    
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
        
        // 녹음 파일 경로 추정
        // 실제로는 설정에서 가져오거나 사용자가 지정한 경로 사용
        val recordingFile = findRecordingFile(phoneNumber)
        
        if (recordingFile == null) {
            Log.w(TAG, "녹음 파일을 찾을 수 없음")
            // 파일이 생성될 때까지 대기 로직 필요
            // TODO: 파일 생성 대기 및 재시도
            return
        }
        
        currentCallId = "call_${System.currentTimeMillis()}"
        
        serviceScope.launch {
            try {
                Log.d(TAG, "실시간 분석 시작: $currentCallId")
                isMonitoring = true
                
                startRealtimeAnalysis(recordingFile, currentCallId!!)
                    .collect { result ->
                        result.onSuccess { analysisResult ->
                            Log.d(TAG, "위험도: ${analysisResult.currentRiskScore}")
                            
                            // 피싱 의심 시 알림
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
                isMonitoring = false
            }
        }
    }
    
    /**
     * 통화 종료 시
     */
    private fun onCallEnded() {
        if (!isMonitoring) {
            return
        }
        
        serviceScope.launch {
            try {
                Log.d(TAG, "실시간 분석 종료: $currentCallId")
                stopRealtimeAnalysis()
                isMonitoring = false
                currentCallId = null
            } catch (e: Exception) {
                Log.e(TAG, "실시간 분석 종료 실패", e)
            }
        }
    }
    
    /**
     * 녹음 파일 찾기
     * TODO: 실제 환경에 맞게 구현 필요
     */
    private fun findRecordingFile(phoneNumber: String?): File? {
        // 일반적인 녹음 파일 저장 경로들
        val possiblePaths = listOf(
            "/sdcard/Recordings",
            "/sdcard/CallRecordings",
            "/sdcard/Call",
            "/sdcard/Music/Call recordings",
            "/sdcard/MIUI/sound_recorder/call_rec"  // Xiaomi
        )
        
        for (path in possiblePaths) {
            val dir = File(path)
            if (dir.exists() && dir.isDirectory) {
                // 가장 최근 파일 찾기
                val recentFile = dir.listFiles()
                    ?.filter { it.isFile }
                    ?.filter { 
                        it.name.endsWith(".wav") || 
                        it.name.endsWith(".m4a") ||
                        it.name.endsWith(".mp3")
                    }
                    ?.maxByOrNull { it.lastModified() }
                
                if (recentFile != null && 
                    System.currentTimeMillis() - recentFile.lastModified() < 5000) {
                    Log.d(TAG, "녹음 파일 발견: ${recentFile.absolutePath}")
                    return recentFile
                }
            }
        }
        
        return null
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
        
        serviceScope.cancel()
        
        // 분석 중이면 종료
        if (isMonitoring) {
            serviceScope.launch {
                stopRealtimeAnalysis()
            }
        }
    }
    
    companion object {
        private const val TAG = "CallMonitoringService"
    }
}












