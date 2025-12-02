package com.sajaguys.phishing.data

import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.sajaguys.phishing.shared.Paths
import com.sajaguys.phishing.ui.AlertActivity

/**
 * 폰에서 전송한 메시지를 수신하는 워치 리스너 서비스
 * 
 * - 보이스피싱 경고 수신 시: 진동 + AlertActivity 실행
 * - 심박 측정 시작/중지 명령 수신 시: HrController 호출
 */
class AlertListenerService : WearableListenerService() {
    
    companion object {
        private const val TAG = "AlertListenerService"
    }

    override fun onMessageReceived(event: MessageEvent) {
        super.onMessageReceived(event)
        
        Log.d(TAG, "Message received: path=${event.path}, sourceNodeId=${event.sourceNodeId}")
        
        when (event.path) {
            Paths.ALERT -> handleAlert(event)
            Paths.ALERT_DISMISS -> handleAlertDismiss()
            Paths.HR_START -> handleHrStart(event)
            Paths.HR_STOP -> handleHrStop()
        }
    }
    
    /**
     * 보이스피싱 경고 처리
     * - 강력한 진동 실행
     * - AlertActivity 실행 (경고 화면 표시)
     */
    private fun handleAlert(event: MessageEvent) {
        Log.i(TAG, "Alert received, vibrating and launching AlertActivity")
        
        vibrateStrong()
        
        val payload = event.data?.decodeToString().orEmpty()
        val intent = Intent(this, AlertActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("payload", payload)
        }
        
        startActivity(intent)
    }
    
    /**
     * 경고 화면 닫기 명령 처리
     */
    private fun handleAlertDismiss() {
        Log.i(TAG, "Alert dismiss received, closing AlertActivity if visible")
        val intent = Intent(this, AlertActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("dismiss", true)
        }
        startActivity(intent)
    }
    
    /**
     * 심박 측정 시작 명령 처리
     */
    private fun handleHrStart(event: MessageEvent) {
        Log.i(TAG, "HR start command received")
        HrController.start(this)
    }
    
    /**
     * 심박 측정 중지 명령 처리
     */
    private fun handleHrStop() {
        Log.i(TAG, "HR stop command received")
        HrController.stop(this)
    }
    
    /**
     * 강력한 진동 실행
     * - Android 10 이상: EFFECT_HEAVY_CLICK
     * - Android 9 이하: 600ms 진동
     */
    private fun vibrateStrong() {
        val vibrator = getSystemService(Vibrator::class.java) ?: return
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrator.vibrate(
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(600)
        }
    }
}





