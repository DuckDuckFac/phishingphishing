package com.sajaguys.phishing.platform.call

import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.sajaguys.phishing.feature.call.CallMonitoringService
import com.sajaguys.phishing.platform.overlay.OverlayService

/**
 * 통화 상태를 감지하여 OverlayService와 CallMonitoringService를 시작/종료하는 싱글톤 객체
 */
object CallMonitor {
    private var callStateObserver: CallStateObserver? = null

    /**
     * 통화 상태 감지 시작
     */
    fun start(context: Context) {
        if (callStateObserver != null) {
            // 이미 시작되어 있으면 중복 시작 방지
            android.util.Log.d("CallMonitor", "Already started, skipping")
            return
        }

        // CallMonitoringService 시작 (통화 분석용)
        try {
            val monitoringIntent = Intent(context, CallMonitoringService::class.java)
            context.startForegroundService(monitoringIntent)
            android.util.Log.d("CallMonitor", "CallMonitoringService started")
        } catch (e: Exception) {
            android.util.Log.e("CallMonitor", "Failed to start CallMonitoringService", e)
            // Android 8.0+에서는 startForegroundService 사용, 실패 시 일반 startService 시도
            try {
                val monitoringIntent = Intent(context, CallMonitoringService::class.java)
                context.startService(monitoringIntent)
                android.util.Log.d("CallMonitor", "CallMonitoringService started (fallback)")
            } catch (e2: Exception) {
                android.util.Log.e("CallMonitor", "Failed to start CallMonitoringService (fallback)", e2)
            }
        }

        callStateObserver = CallStateObserverImpl(context) { state, _ ->
            when (state) {
                TelephonyManager.CALL_STATE_OFFHOOK -> {
                    // 통화 중 (전화 받았거나 거는 중)
                    val intent = Intent(context, OverlayService::class.java)
                    context.startService(intent)
                    android.util.Log.d("CallMonitor", "CALL_STATE_OFFHOOK: OverlayService started")
                }
                TelephonyManager.CALL_STATE_IDLE -> {
                    // 통화 끊김 / 없음
                    val intent = Intent(context, OverlayService::class.java)
                    context.stopService(intent)
                    android.util.Log.d("CallMonitor", "CALL_STATE_IDLE: OverlayService stopped")
                }
                TelephonyManager.CALL_STATE_RINGING -> {
                    // 벨 울리는 중 (선택적으로 처리 가능)
                    android.util.Log.d("CallMonitor", "CALL_STATE_RINGING: phone ringing")
                }
            }
        }

        callStateObserver?.start()
        android.util.Log.d("CallMonitor", "CallMonitor started")
    }

    /**
     * 통화 상태 감지 중지
     */
    fun stop(context: Context) {
        callStateObserver?.stop()
        callStateObserver = null
        
        // 오버레이 서비스 종료
        val overlayIntent = Intent(context, OverlayService::class.java)
        context.stopService(overlayIntent)
        
        // CallMonitoringService 종료
        val monitoringIntent = Intent(context, CallMonitoringService::class.java)
        context.stopService(monitoringIntent)
        
        android.util.Log.d("CallMonitor", "CallMonitor stopped")
    }
}

