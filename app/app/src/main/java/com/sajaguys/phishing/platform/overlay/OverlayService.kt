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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.sajaguys.phishing.MainActivity
import com.sajaguys.phishing.core.settings.SettingsManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * 통화 중 화면 위에 오버레이를 표시하는 서비스
 * "실시간 통화 감지중입니다." 문구를 표시하고, 클릭 시 MainActivity로 이동
 */
@AndroidEntryPoint
class OverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private var checkVisibilityHandler: android.os.Handler? = null
    private val checkVisibilityRunnable = object : Runnable {
        override fun run() {
            checkAndUpdateOverlayVisibility()
            checkVisibilityHandler?.postDelayed(this, 500) // 0.5초마다 체크
        }
    }
    
    @Inject
    lateinit var settingsManager: SettingsManager

    override fun onCreate() {
        super.onCreate()
        try {
            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
            
            // SettingsManager 초기화 확인
            if (!::settingsManager.isInitialized) {
                android.util.Log.e("OverlayService", "SettingsManager가 초기화되지 않음")
                stopSelf()
                return
            }
            
            // MainActivity 가시성 체크를 위한 Handler 시작
            checkVisibilityHandler = android.os.Handler(android.os.Looper.getMainLooper())
            checkVisibilityHandler?.post(checkVisibilityRunnable)
            
            showOverlay()
        } catch (e: Exception) {
            android.util.Log.e("OverlayService", "onCreate 실패", e)
            stopSelf()
        }
    }

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            android.util.Log.w("OverlayService", "Overlay permission not granted")
            stopSelf()
            return
        }

        // MainActivity가 실제로 화면에 보이고 있는지 확인
        // ProcessLifecycleOwner는 너무 느슨함 (STARTED는 백그라운드에서도 true일 수 있음)
        val processState = ProcessLifecycleOwner.get().lifecycle.currentState
        val isMainActivityVisible = MainActivity.isActivityVisible
        
        android.util.Log.d("OverlayService", 
            "ProcessLifecycle state: $processState, MainActivity visible: $isMainActivityVisible")
        
        if (isMainActivityVisible) {
            android.util.Log.d("OverlayService", "MainActivity is visible, skipping overlay creation")
            // MainActivity가 보이면 오버레이를 생성하지 않음
            // 하지만 서비스는 계속 실행하여 MainActivity가 숨겨지면 오버레이를 다시 표시할 수 있도록 함
            return
        }

        // 설정 확인: 보이스 피싱 탐지가 비활성화되어 있으면 오버레이를 표시하지 않음
        try {
            runBlocking {
                if (::settingsManager.isInitialized) {
                    val isEnabled = settingsManager.getVoicePhishingDetectionEnabled()
                    if (!isEnabled) {
                        android.util.Log.d("OverlayService", "Voice phishing detection is disabled, skipping overlay")
                        stopSelf()
                        return@runBlocking
                    }
                } else {
                    android.util.Log.w("OverlayService", "SettingsManager가 초기화되지 않아 기본값(true) 사용")
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("OverlayService", "설정 확인 실패", e)
            // 설정 확인 실패해도 오버레이는 표시 (기본값: 활성화)
        }

        try {
            // 1. 오버레이 뷰 inflate
            overlayView = LayoutInflater.from(this)
                .inflate(com.sajaguys.phishing.R.layout.view_call_overlay, null)

            // "피싱피싱에서 실시간 통화 감지중입니다." 텍스트 설정
            overlayView?.findViewById<TextView>(com.sajaguys.phishing.R.id.tvStatus)?.text =
                "피싱피싱에서 실시간 통화 감지중입니다."

            // 2. 클릭 시 실시간 통화 분석 화면으로 이동
            overlayView?.setOnClickListener {
                android.util.Log.d("OverlayService", "Overlay clicked, starting MainActivity")
                // 오버레이 클릭 시 MainActivity로 이동하면 자동으로 오버레이가 숨겨짐
                // (MainActivity.isActivityVisible이 true가 되므로)
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    )
                    putExtra(MainActivity.EXTRA_NAVIGATE_TO, "realtime-call-analysis")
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

    /**
     * MainActivity의 가시성 상태를 체크하고 오버레이를 업데이트
     */
    private fun checkAndUpdateOverlayVisibility() {
        val isMainActivityVisible = MainActivity.isActivityVisible
        
        if (isMainActivityVisible && overlayView != null) {
            // MainActivity가 보이면 오버레이 숨기기
            android.util.Log.d("OverlayService", "MainActivity became visible, hiding overlay")
            hideOverlay()
        } else if (!isMainActivityVisible && overlayView == null) {
            // MainActivity가 보이지 않고 오버레이가 없으면 다시 표시
            android.util.Log.d("OverlayService", "MainActivity not visible, showing overlay")
            showOverlay()
        }
    }
    
    /**
     * 오버레이를 숨김
     */
    private fun hideOverlay() {
        overlayView?.let { view ->
            try {
                windowManager.removeView(view)
                android.util.Log.d("OverlayService", "Overlay hidden")
            } catch (e: Exception) {
                android.util.Log.e("OverlayService", "Failed to hide overlay: ${e.message}", e)
            }
            overlayView = null // null로 설정하여 다시 표시할 수 있도록 함
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        // Handler 정리
        checkVisibilityHandler?.removeCallbacks(checkVisibilityRunnable)
        checkVisibilityHandler = null
        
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

