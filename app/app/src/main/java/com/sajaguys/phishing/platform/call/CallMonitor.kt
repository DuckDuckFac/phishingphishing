package com.sajaguys.phishing.platform.call

import android.content.Context
import android.content.Intent
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import com.sajaguys.phishing.platform.overlay.OverlayService

/**
 * 통화 상태를 감지하여 OverlayService를 시작/종료하는 싱글톤 객체
 */
object CallMonitor {
    private var phoneStateListener: PhoneStateListener? = null
    private var telephonyManager: TelephonyManager? = null

    /**
     * 통화 상태 감지 시작
     */
    fun start(context: Context) {
        if (phoneStateListener != null) {
            // 이미 시작되어 있으면 중복 시작 방지
            return
        }

        telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

        phoneStateListener = object : PhoneStateListener() {
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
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
        }

        telephonyManager?.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
        android.util.Log.d("CallMonitor", "CallMonitor started")
    }

    /**
     * 통화 상태 감지 중지
     */
    fun stop(context: Context) {
        phoneStateListener?.let { listener ->
            telephonyManager?.listen(listener, PhoneStateListener.LISTEN_NONE)
        }
        phoneStateListener = null
        telephonyManager = null
        
        // 오버레이 서비스도 종료
        val intent = Intent(context, OverlayService::class.java)
        context.stopService(intent)
        
        android.util.Log.d("CallMonitor", "CallMonitor stopped")
    }
}

