package com.sajaguys.phishing.platform.notification

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.telephony.TelephonyManager
import com.sajaguys.phishing.platform.call.CallStateObserver
import com.sajaguys.phishing.platform.call.CallStateObserverImpl

/**
 * 통화 중 고정(Ongoing) 알림을 포그라운드로 유지하는 서비스
 */
class OngoingNotificationService : Service() {
    private var callStateObserver: CallStateObserver? = null
    override fun onCreate() {
        super.onCreate()
        // 채널 보장
        NotificationChannelProvider(this).ensureChannels()
        android.util.Log.d("OngoingSvc", "onCreate")

        // Android 14+에서 FGS 시작 타임아웃을 피하기 위해 onCreate 즉시 startForeground 수행
        try {
            val notification = AppNotificationManager(this).buildOngoing()
            startForeground(NOTIFICATION_ID, notification)
            android.util.Log.d("OngoingSvc", "startForeground done in onCreate (id=$NOTIFICATION_ID)")
        } catch (e: SecurityException) {
            android.util.Log.e("OngoingSvc", "startForeground failed: ${e.message}")
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        android.util.Log.d("OngoingSvc", "onStartCommand: startId=$startId, intent=$intent")

        // 통화 종료(IDLE) 시 자동으로 서비스 중지
        if (callStateObserver == null) {
            callStateObserver = CallStateObserverImpl(this) { state, _ ->
                if (state == TelephonyManager.CALL_STATE_IDLE) {
                    android.util.Log.d("OngoingSvc", "CALL_STATE_IDLE detected -> stopSelf")
                    stopSelf()
                }
            }.also { it.start() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        // 서비스 종료 시 알림 제거 안전망
        try {
            callStateObserver?.stop()
        } catch (_: Exception) {}
        callStateObserver = null

        // 포그라운드 알림 제거
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(Service.STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            val ignore = true
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        AppNotificationManager(this).hideNotification()
        android.util.Log.d("OngoingSvc", "onDestroy")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, OngoingNotificationService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OngoingNotificationService::class.java))
        }
    }
}


