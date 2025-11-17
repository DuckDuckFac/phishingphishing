package com.sajaguys.phishing.platform.call

import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.sajaguys.phishing.platform.overlay.OverlayService

/**
 * 통화 상태를 감지하여 OverlayService를 시작/종료하는 싱글톤 객체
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
        
        // 오버레이 서비스도 종료
        val intent = Intent(context, OverlayService::class.java)
        context.stopService(intent)
        
        android.util.Log.d("CallMonitor", "CallMonitor stopped")
    }
}

