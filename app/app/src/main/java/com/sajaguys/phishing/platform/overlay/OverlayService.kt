package com.sajaguys.phishing.platform.overlay

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.sajaguys.phishing.MainActivity
import com.sajaguys.phishing.core.settings.SettingsManager
import kotlinx.coroutines.runBlocking

/**
 * 통화 중 화면 위에 오버레이를 표시하는 서비스
 * "실시간 통화 감지중입니다." 문구를 표시하고, 클릭 시 MainActivity로 이동
 */
class OverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private lateinit var settingsManager: SettingsManager

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        settingsManager = SettingsManager(this)
        showOverlay()
    }

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            android.util.Log.w("OverlayService", "Overlay permission not granted")
            stopSelf()
            return
        }

        // 설정 확인: 보이스 피싱 탐지가 비활성화되어 있으면 오버레이를 표시하지 않음
        runBlocking {
            val isEnabled = settingsManager.getVoicePhishingDetectionEnabled()
            if (!isEnabled) {
                android.util.Log.d("OverlayService", "Voice phishing detection is disabled, skipping overlay")
                stopSelf()
                return@runBlocking
            }
        }

        try {
            // 1. 오버레이 뷰 inflate
            overlayView = LayoutInflater.from(this)
                .inflate(com.sajaguys.phishing.R.layout.view_call_overlay, null)

            // "피싱피싱에서 실시간 통화 감지중입니다." 텍스트 설정
            overlayView?.findViewById<TextView>(com.sajaguys.phishing.R.id.tvStatus)?.text =
                "피싱피싱에서 실시간 통화 감지중입니다."

            // 2. 클릭 시 앱으로 이동
            overlayView?.setOnClickListener {
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    )
                }
                startActivity(intent)
            }

            // 3. 레이아웃 파라미터 (화면 오른쪽 위에 작은 바 느낌)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
                // 위치 조절: x는 중앙 기준 오프셋, y는 위에서의 거리
                x = 0    // 중앙 정렬
                y = 120  // 위에서 조금 내려온 위치 (작을수록 더 위)
            }

            windowManager.addView(overlayView, params)
            android.util.Log.d("OverlayService", "Overlay view added")
        } catch (e: Exception) {
            android.util.Log.e("OverlayService", "Failed to show overlay: ${e.message}", e)
            stopSelf()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        overlayView?.let { view ->
            try {
                windowManager.removeView(view)
                android.util.Log.d("OverlayService", "Overlay view removed")
            } catch (e: Exception) {
                android.util.Log.e("OverlayService", "Failed to remove overlay: ${e.message}", e)
            }
        }
        overlayView = null
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

